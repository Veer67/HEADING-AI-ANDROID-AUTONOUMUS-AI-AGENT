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


if __name__ == "__main__":
    unittest.main()
