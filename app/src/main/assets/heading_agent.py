#!/usr/bin/env python3
"""
[LEGACY ASSET — SUPERSEDED BY desktop_agent/heading_desktop_agent.py]
HEADING AI — Legacy Ubuntu & Linux System Control Daemon (v2.2.0)
Retained temporarily for reference only. Do NOT run in production; use
desktop_agent/heading_desktop_agent.py (v2.5.0+) with loopback-default binding,
single-use PIN pairing, SHA-256 Bearer tokens, and workspace-jail enforcement.
=======================================================================
"""

import argparse
import hmac
import http.server
import json
import os
import platform
import secrets
import shlex
import shutil
import socket
import subprocess
import sys
import time
from urllib.parse import parse_qs, urlparse

VERSION = "2.2.0"
DEFAULT_PORT = 8765
DEFAULT_HOST = "127.0.0.1"
SAFE_LEGACY_BINARIES = {"pwd", "ls", "free", "df", "uname", "whoami", "date", "uptime"}

# Disallowed destructive commands in safe mode unless explicitly confirmed
BLOCKED_PATTERNS = [
    "rm -rf /",
    "rm -rf /*",
    "mkfs",
    ":(){ :|:& };:",
    "> /dev/sda",
    "> /dev/nvme",
    "dd if=/dev/zero of=/dev/",
    "chmod -R 777 /",
    "chown -R root /"
]

class HeadingAgentState:
    def __init__(self, auth_token, safe_mode=True, allowed_dir=None):
        self.auth_token = auth_token
        self.safe_mode = safe_mode
        self.allowed_dir = os.path.abspath(allowed_dir) if allowed_dir else os.path.expanduser("~")
        self.start_time = time.time()
        self.command_history = []

state = None

class HeadingRequestHandler(http.server.BaseHTTPRequestHandler):
    server_version = f"HeadingAgent/{VERSION}"

    def _resolve_safe_path(self, raw_path):
        if raw_path is not None and "\x00" in str(raw_path):
            raise PermissionError("Null byte in path is forbidden")
        root = os.path.realpath(state.allowed_dir)
        candidate = os.path.realpath(os.path.expanduser(raw_path or root))
        if os.path.commonpath([root, candidate]) != root:
            raise PermissionError("Path escapes allowed workspace directory")
        return candidate

    def _send_cors_headers(self):
        self.send_header("Cache-Control", "no-store")

    def do_OPTIONS(self):
        self.send_response(405)
        self.end_headers()

    def _verify_auth(self):
        if not state.auth_token:
            return False
        auth_header = self.headers.get("Authorization", "")
        if auth_header.startswith("Bearer "):
            token = auth_header[7:].strip()
            return hmac.compare_digest(token, state.auth_token)
        return False

    def _send_json(self, status_code, data):
        body = json.dumps(data, indent=2).encode("utf-8")
        self.send_response(status_code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self._send_cors_headers()
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        parsed = urlparse(self.path)
        path = parsed.path

        if path == "/api/status" or path == "/":
            # Public or authenticated health check
            uptime_sec = int(time.time() - state.start_time)
            self._send_json(200, {
                "status": "online",
                "service": "heading-ubuntu-agent",
                "version": VERSION,
                "hostname": socket.gethostname(),
                "os": f"{platform.system()} {platform.release()}",
                "authenticated": self._verify_auth(),
                "uptime_seconds": uptime_sec,
                "timestamp": int(time.time())
            })
            return

        if not self._verify_auth():
            self._send_json(401, {"error": "Unauthorized. Invalid or missing Bearer token."})
            return

        if path == "/api/sysinfo":
            self._handle_sysinfo()
        elif path == "/api/processes":
            self._handle_processes()
        else:
            self._send_json(404, {"error": f"Endpoint {path} not found"})

    def do_POST(self):
        if not self._verify_auth():
            self._send_json(401, {"error": "Unauthorized. Invalid or missing Bearer token."})
            return

        parsed = urlparse(self.path)
        path = parsed.path

        try:
            length = int(self.headers.get("Content-Length", 0))
        except Exception:
            self._send_json(400, {"error": "Invalid Content-Length header"})
            return
        if length < 0:
            self._send_json(400, {"error": "Negative Content-Length header"})
            return
        if length > 2 * 1024 * 1024:
            self._send_json(413, {"error": "Payload too large (max 2MB)"})
            return
        try:
            body_bytes = self.rfile.read(length) if length > 0 else b"{}"
            data = json.loads(body_bytes.decode("utf-8")) if body_bytes else {}
        except Exception as e:
            self._send_json(400, {"error": f"Malformed JSON request: {str(e)}"})
            return

        if path == "/api/terminal/exec":
            self._handle_terminal_exec(data)
        elif path == "/api/files/list":
            self._handle_files_list(data)
        elif path == "/api/files/read":
            self._handle_files_read(data)
        elif path == "/api/files/write":
            self._handle_files_write(data)
        elif path == "/api/files/delete":
            self._handle_files_delete(data)
        elif path == "/api/keyboard/input":
            self._handle_keyboard_input(data)
        else:
            self._send_json(404, {"error": f"Endpoint {path} not found"})

    # --- System Info ---
    def _handle_sysinfo(self):
        try:
            # Memory via /proc/meminfo or free
            mem_info = {"total_mb": 0, "available_mb": 0, "used_mb": 0, "percent": 0.0}
            if os.path.exists("/proc/meminfo"):
                mem = {}
                with open("/proc/meminfo", "r") as f:
                    for line in f:
                        parts = line.split(":")
                        if len(parts) == 2:
                            k = parts[0].strip()
                            v = parts[1].strip().split()[0]
                            mem[k] = int(v)
                total_kb = mem.get("MemTotal", 1)
                avail_kb = mem.get("MemAvailable", mem.get("MemFree", 0))
                used_kb = total_kb - avail_kb
                mem_info = {
                    "total_mb": round(total_kb / 1024, 1),
                    "available_mb": round(avail_kb / 1024, 1),
                    "used_mb": round(used_kb / 1024, 1),
                    "percent": round((used_kb / total_kb) * 100, 1)
                }

            # Disk usage of root partition
            disk = shutil.disk_usage("/")
            disk_info = {
                "total_gb": round(disk.total / (1024**3), 2),
                "used_gb": round(disk.used / (1024**3), 2),
                "free_gb": round(disk.free / (1024**3), 2),
                "percent": round((disk.used / disk.total) * 100, 1)
            }

            # CPU load
            load_avg = [0.0, 0.0, 0.0]
            try:
                load_avg = list(os.getloadavg())
            except Exception:
                pass

            cpu_count = os.cpu_count() or 1

            # System Uptime
            uptime_sec = 0
            if os.path.exists("/proc/uptime"):
                with open("/proc/uptime", "r") as f:
                    uptime_sec = float(f.readline().split()[0])

            self._send_json(200, {
                "hostname": socket.gethostname(),
                "os": platform.platform(),
                "distribution": self._get_distro_name(),
                "kernel": platform.release(),
                "architecture": platform.machine(),
                "cpu_count": cpu_count,
                "load_average": load_avg,
                "memory": mem_info,
                "disk": disk_info,
                "uptime_seconds": int(uptime_sec),
                "allowed_directory": state.allowed_dir,
                "safe_mode": state.safe_mode
            })
        except Exception as e:
            self._send_json(500, {"error": f"Failed to retrieve sysinfo: {str(e)}"})

    def _get_distro_name(self):
        if os.path.exists("/etc/os-release"):
            with open("/etc/os-release", "r") as f:
                for line in f:
                    if line.startswith("PRETTY_NAME="):
                        return line.split("=", 1)[1].strip().strip('"')
        return platform.system()

    # --- Processes ---
    def _handle_processes(self):
        try:
            # Run ps to get top processes by CPU and MEM
            cmd = ["ps", "-eo", "pid,user,%cpu,%mem,comm", "--sort=-%cpu"]
            proc = subprocess.run(cmd, capture_output=True, text=True, timeout=5)
            lines = proc.stdout.strip().split("\n")
            processes = []
            if len(lines) > 1:
                for line in lines[1:31]:  # top 30
                    parts = line.split(None, 4)
                    if len(parts) >= 5:
                        processes.append({
                            "pid": parts[0],
                            "user": parts[1],
                            "cpu": parts[2],
                            "mem": parts[3],
                            "command": parts[4]
                        })
            self._send_json(200, {"processes": processes, "count": len(processes)})
        except Exception as e:
            self._send_json(500, {"error": f"Failed to list processes: {str(e)}"})

    # --- Terminal Execution ---
    def _handle_terminal_exec(self, data):
        command = data.get("command", "").strip()
        try:
            cwd = self._resolve_safe_path(data.get("cwd") or state.allowed_dir)
        except PermissionError as e:
            self._send_json(403, {"error": str(e)})
            return
        timeout = min(int(data.get("timeout", 30)), 60)

        if not command:
            self._send_json(400, {"error": "Missing 'command' parameter"})
            return

        try:
            argv = shlex.split(command)
        except ValueError as e:
            self._send_json(400, {"error": f"Invalid command syntax: {str(e)}"})
            return

        if not argv or os.path.basename(argv[0]) not in SAFE_LEGACY_BINARIES:
            self._send_json(403, {
                "error": "Legacy agent permits read-only allowlisted commands only; use heading_desktop_agent.py."
            })
            return

        if not os.path.isdir(cwd):
            cwd = state.allowed_dir

        t_start = time.time()
        try:
            proc = subprocess.run(
                argv,
                shell=False,
                cwd=cwd,
                capture_output=True,
                text=True,
                timeout=timeout
            )
            elapsed_ms = int((time.time() - t_start) * 1000)

            result = {
                "command": command,
                "exit_code": proc.returncode,
                "stdout": proc.stdout,
                "stderr": proc.stderr,
                "execution_time_ms": elapsed_ms,
                "cwd": cwd
            }
            state.command_history.append({"command": command, "exit_code": proc.returncode, "time": int(time.time())})
            self._send_json(200, result)
        except subprocess.TimeoutExpired:
            self._send_json(408, {
                "error": f"Command execution timed out after {timeout} seconds",
                "command": command,
                "exit_code": -1
            })
        except Exception as e:
            self._send_json(500, {"error": f"Command execution error: {str(e)}", "command": command})

    # --- File Management ---
    def _handle_files_list(self, data):
        try:
            target_path = self._resolve_safe_path(data.get("path") or state.allowed_dir)
        except PermissionError as e:
            self._send_json(403, {"error": str(e)})
            return

        if not os.path.exists(target_path):
            self._send_json(404, {"error": f"Path not found: {target_path}"})
            return

        if not os.path.isdir(target_path):
            self._send_json(400, {"error": f"Path is not a directory: {target_path}"})
            return

        try:
            entries = []
            for item in sorted(os.listdir(target_path)):
                full_path = os.path.join(target_path, item)
                try:
                    st = os.stat(full_path)
                    is_dir = os.path.isdir(full_path)
                    entries.append({
                        "name": item,
                        "path": full_path,
                        "is_dir": is_dir,
                        "size": st.st_size if not is_dir else 0,
                        "modified": int(st.st_mtime),
                        "mode": oct(st.st_mode)[-3:]
                    })
                except OSError:
                    continue

            self._send_json(200, {
                "path": target_path,
                "parent": os.path.dirname(target_path) if os.path.realpath(target_path) != os.path.realpath(state.allowed_dir) else None,
                "items": entries
            })
        except Exception as e:
            self._send_json(500, {"error": f"Failed to list directory: {str(e)}"})

    def _handle_files_read(self, data):
        raw_path = data.get("path")
        if not raw_path:
            self._send_json(400, {"error": "Missing 'path' parameter"})
            return

        try:
            target_path = self._resolve_safe_path(raw_path)
        except PermissionError as e:
            self._send_json(403, {"error": str(e)})
            return
        if not os.path.isfile(target_path):
            self._send_json(404, {"error": f"File not found: {target_path}"})
            return

        max_bytes = min(max(int(data.get("max_bytes", 2 * 1024 * 1024)), 1), 4 * 1024 * 1024)
        try:
            with open(target_path, "r", encoding="utf-8", errors="replace") as f:
                content = f.read(max_bytes)
            self._send_json(200, {
                "path": target_path,
                "size": os.path.getsize(target_path),
                "content": content
            })
        except Exception as e:
            self._send_json(500, {"error": f"Failed to read file: {str(e)}"})

    def _handle_files_write(self, data):
        raw_path = data.get("path")
        content = data.get("content", "")
        create_dirs = data.get("create_dirs", True)

        if not raw_path:
            self._send_json(400, {"error": "Missing 'path' parameter"})
            return

        try:
            target_path = self._resolve_safe_path(raw_path)
        except PermissionError as e:
            self._send_json(403, {"error": str(e)})
            return
        parent = os.path.dirname(target_path)

        try:
            if create_dirs and not os.path.exists(parent):
                os.makedirs(parent, exist_ok=True)

            with open(target_path, "w", encoding="utf-8") as f:
                f.write(content)

            self._send_json(200, {
                "success": True,
                "path": target_path,
                "bytes_written": len(content.encode("utf-8"))
            })
        except Exception as e:
            self._send_json(500, {"error": f"Failed to write file: {str(e)}"})

    def _handle_files_delete(self, data):
        raw_path = data.get("path")
        if not raw_path:
            self._send_json(400, {"error": "Missing 'path' parameter"})
            return

        try:
            target_path = self._resolve_safe_path(raw_path)
        except PermissionError as e:
            self._send_json(403, {"error": str(e)})
            return
        if os.path.realpath(target_path) == os.path.realpath(state.allowed_dir):
            self._send_json(403, {"error": "Cannot delete workspace root directory"})
            return
        if not os.path.exists(target_path):
            self._send_json(404, {"error": f"File not found: {target_path}"})
            return

        try:
            if os.path.isdir(target_path):
                shutil.rmtree(target_path)
            else:
                os.remove(target_path)
            self._send_json(200, {"success": True, "path": target_path})
        except Exception as e:
            self._send_json(500, {"error": f"Failed to delete file: {str(e)}"})

    # --- Keyboard / Desktop Automation ---
    def _handle_keyboard_input(self, data):
        """
        Automates keyboard input on Ubuntu using xdotool if present,
        or simulates keystrokes in supported GUI sessions.
        """
        action = data.get("action", "type")  # "type", "key", "shortcut"
        text = data.get("text", "")
        keys = data.get("keys", [])  # e.g., ["ctrl", "c"] or "Return"

        has_xdotool = shutil.which("xdotool") is not None

        if not has_xdotool:
            # Check if xdotool can be installed or report requirement
            self._send_json(200, {
                "success": False,
                "action": action,
                "message": "Desktop automation requires 'xdotool'. Run 'sudo apt-get install -y xdotool' on Ubuntu to enable native typing.",
                "xdotool_available": False
            })
            return

        try:
            if action == "type":
                # xdotool type --delay 12 -- "text"
                subprocess.run(["xdotool", "type", "--delay", "12", "--", str(text)], timeout=10)
            elif action == "key":
                key_name = str(data.get("key", "Return"))
                subprocess.run(["xdotool", "key", "--", key_name], timeout=5)
            elif action == "shortcut":
                shortcut = "+".join(str(k) for k in keys) if isinstance(keys, list) else str(keys)
                subprocess.run(["xdotool", "key", "--", shortcut], timeout=5)

            self._send_json(200, {
                "success": True,
                "action": action,
                "xdotool_available": True,
                "message": f"Simulated keyboard action: {action}"
            })
        except Exception as e:
            self._send_json(500, {"error": f"Keyboard automation error: {str(e)}"})

def main():
    global state
    parser = argparse.ArgumentParser(description="HEADING AI Ubuntu System Control Daemon")
    parser.add_argument("--port", type=int, default=DEFAULT_PORT, help="Port to listen on (default 8765)")
    parser.add_argument("--host", default=DEFAULT_HOST, help="Host to bind to (default 127.0.0.1)")
    parser.add_argument("--token", default=None, help="Bearer auth token required for requests (auto-generated if omitted)")
    parser.add_argument("--dir", default=None, help="Allowed working directory (default: user home)")
    parser.add_argument("--unsafe", action="store_true", help="Disable Safe Mode protection")

    args = parser.parse_args()
    resolved_token = args.token or secrets.token_urlsafe(24)

    state = HeadingAgentState(
        auth_token=resolved_token,
        safe_mode=not args.unsafe,
        allowed_dir=args.dir
    )

    server_address = (args.host, args.port)
    httpd = http.server.ThreadingHTTPServer(server_address, HeadingRequestHandler)

    print(f"==================================================")
    print(f"  HEADING AI — Ubuntu System Control Daemon v{VERSION}")
    print(f"==================================================")
    print(f"  Bound to:      http://{args.host}:{args.port}")
    print(f"  Auth Token:    {resolved_token}")
    print(f"  Allowed Dir:   {state.allowed_dir}")
    print(f"  Safe Mode:     {'ACTIVE (Hazardous commands blocked)' if state.safe_mode else 'DISABLED'}")
    print(f"--------------------------------------------------")
    print(f"  Ready for connections from HEADING AI mobile app.")
    print(f"  Press Ctrl+C to terminate.")
    print(f"==================================================")

    try:
        httpd.serve_forever()
    except KeyboardInterrupt:
        print("\n[HeadingAgent] Shutting down gracefully...")
        httpd.server_close()
        sys.exit(0)

if __name__ == "__main__":
    main()
