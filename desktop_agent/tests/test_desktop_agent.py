import json
import os
import sys
import tempfile
import threading
import time
import unittest
import urllib.error
import urllib.request

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))
import heading_desktop_agent as agent  # noqa: E402


class DesktopAgentIntegrationTests(unittest.TestCase):
    def setUp(self):
        self.tmp_dir = tempfile.TemporaryDirectory()
        self.workspace = os.path.join(self.tmp_dir.name, "workspace")
        self.state = agent.DesktopAgentState(
            workspace_dir=self.workspace,
            pin_ttl_seconds=120,
            initial_pin="654321",
        )
        self.server = agent.create_server("127.0.0.1", 0, self.state)
        self.port = self.server.server_address[1]
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()
        self.tmp_dir.cleanup()

    def _request(self, method, path, body=None, token=None):
        url = f"http://127.0.0.1:{self.port}{path}"
        headers = {"Content-Type": "application/json"}
        if token:
            headers["Authorization"] = f"Bearer {token}"
        raw_body = json.dumps(body).encode("utf-8") if body is not None else None
        req = urllib.request.Request(url, data=raw_body, headers=headers, method=method)
        try:
            with urllib.request.urlopen(req, timeout=5) as resp:
                return resp.status, json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as err:
            return err.code, json.loads(err.read().decode("utf-8"))

    def _pair(self, pin="654321"):
        code, payload = self._request("POST", "/api/pair/confirm", {"pin": pin, "client_name": "UnitTestAndroid"})
        self.assertEqual(200, code)
        return payload["token"], payload["token_id"]

    def test_unauthenticated_blocked_and_single_use_pin_pairing_works(self):
        code, _ = self._request("GET", "/api/capabilities")
        self.assertEqual(401, code)

        # Wrong PIN rejected
        bad_code, _ = self._request("POST", "/api/pair/confirm", {"pin": "000000"})
        self.assertEqual(403, bad_code)

        # Valid PIN succeeds and consumes PIN
        token, token_id = self._pair("654321")
        self.assertTrue(token.startswith("hdt_"))

        # Replaying consumed PIN fails
        replay_code, _ = self._request("POST", "/api/pair/confirm", {"pin": "654321"})
        self.assertEqual(403, replay_code)

        # Token grants access
        ok_code, caps = self._request("GET", "/api/capabilities", token=token)
        self.assertEqual(200, ok_code)
        self.assertIn("files_workspace", caps["capabilities"])

        # Revocation invalidates token immediately
        rev_code, rev_res = self._request("POST", "/api/pair/revoke", {"token_id": token_id}, token=token)
        self.assertEqual(200, rev_code)
        self.assertTrue(rev_res["revoked"])

        after_code, _ = self._request("GET", "/api/capabilities", token=token)
        self.assertEqual(401, after_code)

    def test_workspace_jail_blocks_traversal_and_verifies_sha256_writes(self):
        token, _ = self._pair()

        # Traversal attempts rejected
        for bad_path in ("../etc/passwd", "../../outside.txt", "/etc/passwd"):
            code, _ = self._request("POST", "/api/files/read", {"path": bad_path}, token=token)
            self.assertEqual(403, code, f"Traversal path must be blocked: {bad_path}")

        # Verified write & read
        write_code, write_res = self._request(
            "POST",
            "/api/files/write",
            {"path": "notes/test.txt", "content": "HEADING Verified Desktop Write"},
            token=token,
        )
        self.assertEqual(200, write_code)
        self.assertTrue(write_res["verified"])
        self.assertEqual(64, len(write_res["sha256"]))

        read_code, read_res = self._request("POST", "/api/files/read", {"path": "notes/test.txt"}, token=token)
        self.assertEqual(200, read_code)
        self.assertEqual(write_res["sha256"], read_res["sha256"])
        self.assertEqual("HEADING Verified Desktop Write", read_res["content"])

    def test_browser_automation_blocks_bad_schemes_and_requires_t2_submit_consent(self):
        token, _ = self._pair()

        # Reject file:// URL
        bad_scheme_code, _ = self._request(
            "POST", "/api/browser/navigate", {"url": "file:///etc/passwd"}, token=token
        )
        self.assertEqual(400, bad_scheme_code)

        # T2 submit blocked without confirm_submit & confirm_summary
        unconfirmed_code, unconfirmed_body = self._request(
            "POST",
            "/api/browser/submit",
            {"url": "https://example.com", "selector": "#go"},
            token=token,
        )
        self.assertEqual(403, unconfirmed_code)
        self.assertTrue(unconfirmed_body["requires_confirmation"])

    def test_ui_input_enforces_t2_confirmation_and_mcp_wraps_untrusted_output(self):
        token, _ = self._pair()

        # UI type blocked without confirmed=true
        ui_code, ui_body = self._request(
            "POST",
            "/api/ui/input",
            {"action": "type", "text": "hello"},
            token=token,
        )
        self.assertEqual(403, ui_code)
        self.assertTrue(ui_body["requires_confirmation"])

        # MCP write & list tools
        list_code, list_res = self._request(
            "POST",
            "/api/mcp",
            {"jsonrpc": "2.0", "id": 1, "method": "tools/list"},
            token=token,
        )
        self.assertEqual(200, list_code)
        tool_names = [t["name"] for t in list_res["result"]["tools"]]
        self.assertIn("workspace_write_file", tool_names)

        call_code, call_res = self._request(
            "POST",
            "/api/mcp",
            {
                "jsonrpc": "2.0",
                "id": 2,
                "method": "tools/call",
                "params": {"name": "desktop_capabilities", "arguments": {}},
            },
            token=token,
        )
        self.assertEqual(200, call_code)
        text = call_res["result"]["content"][0]["text"]
        self.assertIn('<untrusted_tool_output source="desktop_mcp:desktop_capabilities"', text)

    def test_ubuntu_system_resources_processes_terminal_and_delete_security_gates(self):
        token, _ = self._pair()

        # 1. System resources endpoint returns genuine OS telemetry
        res_code, res_body = self._request("GET", "/api/system/resources", token=token)
        self.assertEqual(200, res_code)
        self.assertIn("cpu_count", res_body)
        self.assertIn("disk", res_body)
        self.assertIn("memory", res_body)
        self.assertGreaterEqual(res_body["cpu_count"], 1)

        # 2. Process list returns running processes cleanly on Linux/POSIX
        proc_code, proc_body = self._request("GET", "/api/processes?q=", token=token)
        self.assertEqual(200, proc_code)
        self.assertTrue(proc_body["ok"])
        self.assertGreater(proc_body["count"], 0)

        # Protected PID 1 blocked even with confirmation
        kill_init_code, _ = self._request(
            "POST",
            "/api/processes/manage",
            {"pid": 1, "signal": "SIGKILL", "confirmed": True, "confirm_summary": "test"},
            token=token,
        )
        self.assertEqual(403, kill_init_code)

        # Unconfirmed process signal rejected cleanly
        kill_unconf_code, kill_unconf = self._request(
            "POST",
            "/api/processes/manage",
            {"pid": 999999, "signal": "SIGKILL"},
            token=token,
        )
        self.assertEqual(403, kill_unconf_code)
        self.assertTrue(kill_unconf["requires_confirmation"])
        self.assertTrue(kill_unconf["is_privileged"])

        # 3. Terminal execution security policy checks
        # Read-only command executes directly
        ls_code, ls_res = self._request(
            "POST",
            "/api/terminal/exec",
            {"command": "pwd"},
            token=token,
        )
        self.assertEqual(200, ls_code)
        self.assertEqual(0, ls_res["exit_code"])
        self.assertEqual("T0", ls_res["risk_tier"])

        # Prohibited catastrophic pattern always blocked
        rm_code, rm_res = self._request(
            "POST",
            "/api/terminal/exec",
            {"command": "rm -rf /", "confirmed": True, "confirm_summary": "force"},
            token=token,
        )
        self.assertEqual(403, rm_code)
        self.assertTrue(rm_res["blocked"])

        # Privileged command requires confirmation
        priv_code, priv_res = self._request(
            "POST",
            "/api/terminal/exec",
            {"command": "sudo systemctl status ssh"},
            token=token,
        )
        self.assertEqual(403, priv_code)
        self.assertTrue(priv_res["requires_confirmation"])
        self.assertTrue(priv_res["is_privileged"])
        self.assertEqual("T3", priv_res["risk_tier"])

        # 4. File delete enforces confirmation gate & workspace jail
        self._request("POST", "/api/files/write", {"path": "temp_del.txt", "content": "bye"}, token=token)
        del_unconf_code, del_unconf = self._request(
            "POST",
            "/api/files/delete",
            {"path": "temp_del.txt"},
            token=token,
        )
        self.assertEqual(403, del_unconf_code)
        self.assertTrue(del_unconf["requires_confirmation"])

        del_conf_code, del_conf = self._request(
            "POST",
            "/api/files/delete",
            {"path": "temp_del.txt", "confirmed": True, "confirm_summary": "User approved deleting temp_del.txt"},
            token=token,
        )
        self.assertEqual(200, del_conf_code)
        self.assertTrue(del_conf["ok"])

    def test_pair_info_exposes_discovery_metadata_and_rotate_mints_new_pin(self):
        info_code, info_body = self._request("GET", "/api/pair/info")
        self.assertEqual(200, info_code)
        self.assertEqual("heading-desktop-agent", info_body["service"])
        self.assertIn("lan_ip", info_body)
        self.assertTrue(info_body["pairing_pin_active"])

        token, _ = self._pair("654321")
        rot_code, rot_body = self._request("POST", "/api/pair/rotate", {}, token=token)
        self.assertEqual(200, rot_code)
        self.assertTrue(rot_body["ok"])
        self.assertEqual(6, len(rot_body["pin"]))
        self.assertTrue(rot_body["pairing_uri"].startswith("heading-pair://v1?"))

        second_token, _ = self._pair(rot_body["pin"])
        self.assertTrue(second_token.startswith("hdt_"))

    def test_terminal_t0_rejects_newline_amp_and_dangerous_find_grep_flags(self):
        token, _ = self._pair()

        for payload in (
            "ls\nid",
            "ls & id",
            "find . -exec id \\;",
            "grep -f /etc/passwd foo",
            "cat ../secret.txt",
        ):
            code, res = self._request("POST", "/api/terminal/exec", {"command": payload}, token=token)
            self.assertEqual(403, code, f"T0 auto-exec must be denied for {payload!r}")
            self.assertTrue(
                res.get("requires_confirmation") or res.get("blocked"),
                f"Expected confirmation gate or block for {payload!r}, got {res}",
            )

        # Malformed timeout_seconds returns HTTP 400 cleanly
        bad_to_code, _ = self._request(
            "POST",
            "/api/terminal/exec",
            {"command": "pwd", "timeout_seconds": "notanint"},
            token=token,
        )
        self.assertEqual(400, bad_to_code)

        # Null byte in workspace file path rejected
        null_code, _ = self._request("POST", "/api/files/read", {"path": "note\x00.txt"}, token=token)
        self.assertEqual(403, null_code)

    def test_pin_lockout_ip_throttling_and_content_length_bounds(self):
        import socket

        # 5 wrong PIN guesses invalidate the active PIN
        for i in range(4):
            c, _ = self._request("POST", "/api/pair/confirm", {"pin": f"00000{i}"})
            self.assertEqual(403, c)
        c5, body5 = self._request("POST", "/api/pair/confirm", {"pin": "999999"})
        self.assertEqual(403, c5)
        self.assertIn("invalidated", body5["error"].lower())

        # Replaying the previously valid PIN must now fail
        replay_c, _ = self._request("POST", "/api/pair/confirm", {"pin": "654321"})
        self.assertEqual(403, replay_c)

        # Exceeding 8 attempts from same IP triggers HTTP 429 throttle
        for _ in range(3):
            self._request("POST", "/api/pair/confirm", {"pin": "111111"})
        c_throttled, _ = self._request("POST", "/api/pair/confirm", {"pin": "111111"})
        self.assertEqual(429, c_throttled)

        # Raw HTTP malformed and oversized Content-Length bounds
        def send_raw(raw_req: bytes) -> str:
            with socket.create_connection(("127.0.0.1", self.port), timeout=3) as s:
                s.sendall(raw_req)
                chunks = []
                while True:
                    chunk = s.recv(1024)
                    if not chunk:
                        break
                    chunks.append(chunk)
                return b"".join(chunks).decode("utf-8", errors="replace")

        neg_resp = send_raw(
            b"POST /api/pair/confirm HTTP/1.1\r\nHost: 127.0.0.1\r\nContent-Length: -5\r\nConnection: close\r\n\r\n"
        )
        self.assertIn(" 400 ", neg_resp.splitlines()[0])
        oversized_resp = send_raw(
            b"POST /api/pair/confirm HTTP/1.1\r\nHost: 127.0.0.1\r\nContent-Length: 5000000\r\nConnection: close\r\n\r\n"
        )
        self.assertIn(" 413 ", oversized_resp.splitlines()[0])

    def test_pair_with_mobile_claims_phone_pin_and_revokes_on_rejection(self):
        import http.server

        received_claims = []

        class MockPhoneHandler(http.server.BaseHTTPRequestHandler):
            def log_message(self, format, *args):
                return

            def do_POST(self):
                if self.path != "/pair/desktop-claim":
                    self.send_response(404)
                    self.end_headers()
                    return
                length = int(self.headers.get("Content-Length", "0"))
                body = json.loads(self.rfile.read(length).decode("utf-8"))
                received_claims.append(body)
                if body.get("pin") != "741852":
                    err = json.dumps({"ok": False, "error": "Invalid phone PIN"}).encode("utf-8")
                    self.send_response(403)
                    self.send_header("Content-Type", "application/json")
                    self.send_header("Content-Length", str(len(err)))
                    self.end_headers()
                    self.wfile.write(err)
                    return

                ok_body = json.dumps({
                    "ok": True,
                    "clientId": "mcp-win11",
                    "token": "mobtok_123456",
                    "companionUrl": body["companion_url"],
                    "endpointUrl": f"http://127.0.0.1:{phone_server.server_address[1]}/mcp",
                }).encode("utf-8")
                self.send_response(200)
                self.send_header("Content-Type", "application/json")
                self.send_header("Content-Length", str(len(ok_body)))
                self.end_headers()
                self.wfile.write(ok_body)

        phone_server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), MockPhoneHandler)
        phone_thread = threading.Thread(target=phone_server.serve_forever, daemon=True)
        phone_thread.start()
        try:
            phone_url = f"http://127.0.0.1:{phone_server.server_address[1]}"

            # Invalid PIN must fail cleanly and revoke the temporary desktop token
            ok_bad, msg_bad, _ = agent.pair_with_mobile(self.state, phone_url, "000000", self.port)
            self.assertFalse(ok_bad)
            self.assertIn("Invalid phone PIN", msg_bad)
            self.assertEqual(0, len(self.state.paired_tokens))
            self.assertIsNone(self.state.paired_phone)

            # Valid 6-digit phone PIN mints desktop token, sends companion_url, and authenticates phone->desktop
            ok_good, _, meta = agent.pair_with_mobile(self.state, phone_url, "741852", self.port)
            self.assertTrue(ok_good)
            self.assertEqual("mcp-win11", meta["client_id"])
            self.assertIsNotNone(self.state.paired_phone)
            self.assertEqual(1, len(self.state.paired_tokens))

            claimed_desktop_token = received_claims[-1]["desktop_token"]
            self.assertTrue(claimed_desktop_token.startswith("hdt_"))
            self.assertEqual(f"http://127.0.0.1:{self.port}", received_claims[-1]["companion_url"])

            # Phone can now immediately call desktop APIs using the claimed desktop bearer token
            health_code, health_body = self._request("GET", "/api/health", token=claimed_desktop_token)
            self.assertEqual(200, health_code)
            self.assertEqual("HEADING Android", health_body["paired_client"])

            # Desktop revoke_all_tokens cleanly terminates access
            self.state.revoke_all_tokens()
            after_code, _ = self._request("GET", "/api/health", token=claimed_desktop_token)
            self.assertEqual(401, after_code)
        finally:
            phone_server.shutdown()
            phone_server.server_close()

    def test_runtime_options_for_packaged_desktop_app_and_cli_defaults(self):
        # Raw CLI defaults preserve loopback security and no GUI unless requested
        cli_opts = agent.resolve_runtime_options([], is_frozen=False)
        self.assertFalse(cli_opts.lan)
        self.assertFalse(cli_opts.gui)

        # --desktop-app enables both LAN and GUI automatically
        desktop_opts = agent.resolve_runtime_options(["--desktop-app"], is_frozen=False)
        self.assertTrue(desktop_opts.lan)
        self.assertTrue(desktop_opts.gui)

        # Packaged .exe / Linux binary double-click (frozen with no args) auto-enables GUI + LAN
        frozen_opts = agent.resolve_runtime_options([], is_frozen=True)
        self.assertTrue(frozen_opts.lan)
        self.assertTrue(frozen_opts.gui)

        # Explicit --headless overrides GUI even in desktop-app / frozen mode
        headless_opts = agent.resolve_runtime_options(["--desktop-app", "--headless"], is_frozen=True)
        self.assertTrue(headless_opts.lan)
        self.assertFalse(headless_opts.gui)


if __name__ == "__main__":
    unittest.main()
