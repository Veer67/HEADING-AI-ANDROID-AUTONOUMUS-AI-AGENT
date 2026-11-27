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
import http.server
import json
import os
import platform
import shutil
import socket
import subprocess
import sys
import time
from urllib.parse import parse_qs, urlparse

VERSION = "2.2.0"
DEFAULT_PORT = 8765
DEFAULT_HOST = "0.0.0.0"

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

    def _send_cors_headers(self):
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "Content-Type, Authorization, X-Requested-With")

    def do_OPTIONS(self):
        self.send_response(200)
        self._send_cors_headers()
        self.end_headers()

    def _verify_auth(self):
        if not state.auth_token:
            return True
        auth_header = self.headers.get("Authorization", "")
        if auth_header.startswith("Bearer "):
            token = auth_header[7:].strip()
            return token == state.auth_token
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
        elif path == "/api/vnc/status":
            self._handle_vnc_status()
        elif path == "/api/vnc/frame":
            self._handle_vnc_frame()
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
        elif path == "/api/vnc/mouse":
            self._handle_vnc_mouse(data)
        elif path == "/api/vnc/key":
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
        cwd = data.get("cwd") or state.allowed_dir
        timeout = min(int(data.get("timeout", 30)), 300)
        confirm_danger = data.get("confirm_danger", False)

        if not command:
            self._send_json(400, {"error": "Missing 'command' parameter"})
            return

        # Security check for destructive patterns
        if state.safe_mode and not confirm_danger:
            for pattern in BLOCKED_PATTERNS:
                if pattern in command:
                    self._send_json(403, {
                        "error": f"Command blocked by Safe Mode: contains hazardous pattern '{pattern}'. Set 'confirm_danger': true to bypass.",
                        "requires_confirmation": True
                    })
                    return

        # Ensure cwd exists
        if not os.path.isdir(cwd):
            cwd = state.allowed_dir

        t_start = time.time()
        try:
            proc = subprocess.run(
                command,
                shell=True,
                cwd=cwd,
                capture_output=True,
                text=True,
                timeout=timeout,
                executable="/bin/bash"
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
        target_path = data.get("path") or state.allowed_dir
        target_path = os.path.abspath(os.path.expanduser(target_path))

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
                "parent": os.path.dirname(target_path) if target_path != "/" else None,
                "items": entries
            })
        except Exception as e:
            self._send_json(500, {"error": f"Failed to list directory: {str(e)}"})

    def _handle_files_read(self, data):
        target_path = data.get("path")
        if not target_path:
            self._send_json(400, {"error": "Missing 'path' parameter"})
            return

        target_path = os.path.abspath(os.path.expanduser(target_path))
        if not os.path.isfile(target_path):
            self._send_json(404, {"error": f"File not found: {target_path}"})
            return

        max_bytes = int(data.get("max_bytes", 2 * 1024 * 1024))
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
        target_path = data.get("path")
        content = data.get("content", "")
        create_dirs = data.get("create_dirs", True)

        if not target_path:
            self._send_json(400, {"error": "Missing 'path' parameter"})
            return

        target_path = os.path.abspath(os.path.expanduser(target_path))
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
        target_path = data.get("path")
        if not target_path:
            self._send_json(400, {"error": "Missing 'path' parameter"})
            return

        target_path = os.path.abspath(os.path.expanduser(target_path))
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
                # xdotool type --delay 12 "text"
                subprocess.run(["xdotool", "type", "--delay", "12", text], timeout=10)
            elif action == "key":
                key_name = data.get("key", "Return")
                subprocess.run(["xdotool", "key", key_name], timeout=5)
            elif action == "shortcut":
                shortcut = "+".join(keys) if isinstance(keys, list) else str(keys)
                subprocess.run(["xdotool", "key", shortcut], timeout=5)

            self._send_json(200, {
                "success": True,
                "action": action,
                "xdotool_available": True,
                "message": f"Simulated keyboard action: {action}"
            })
        except Exception as e:
            self._send_json(500, {"error": f"Keyboard automation error: {str(e)}"})

    # --- RVNC / VNC Remote Desktop API ---
    def _handle_vnc_status(self):
        """Returns VNC server state, display information, and available screen tools."""
        display = os.environ.get("DISPLAY", ":0")
        has_scrot = shutil.which("scrot") is not None
        has_import = shutil.which("import") is not None
        has_xdotool = shutil.which("xdotool") is not None
        has_x11vnc = shutil.which("x11vnc") is not None

        # Check if port 5900 or any VNC process is running
        vnc_running = False
        try:
            p = subprocess.run(["pgrep", "-f", "vnc|x11vnc|vino"], capture_output=True, text=True)
            if p.returncode == 0 and p.stdout.strip():
                vnc_running = True
        except Exception:
            pass

        # Try to detect screen resolution
        width, height = 1920, 1080
        try:
            xd = subprocess.run(["xdpyinfo"], capture_output=True, text=True, timeout=3)
            for line in xd.stdout.splitlines():
                if "dimensions:" in line:
                    parts = line.split()[1].split("x")
                    width, height = int(parts[0]), int(parts[1])
                    break
        except Exception:
            pass

        self._send_json(200, {
            "status": "online",
            "vnc_running": vnc_running,
            "rfb_port": 5900,
            "display": display,
            "resolution": {"width": width, "height": height},
            "tools": {
                "scrot": has_scrot,
                "import": has_import,
                "xdotool": has_xdotool,
                "x11vnc": has_x11vnc
            },
            "setup_command": "sudo apt-get install -y x11vnc xdotool scrot && x11vnc -display :0 -forever -nopw -rfbport 5900 &"
        })

    def _handle_vnc_frame(self):
        """Captures and serves the current desktop frame as a JPEG image."""
        tmp_frame = "/tmp/heading_vnc_frame.jpg"
        display = os.environ.get("DISPLAY", ":0")
        env = os.environ.copy()
        env["DISPLAY"] = display

        captured = False
        if shutil.which("scrot"):
            try:
                subprocess.run(["scrot", "-o", "-q", "55", tmp_frame], env=env, timeout=4, capture_output=True)
                if os.path.exists(tmp_frame) and os.path.getsize(tmp_frame) > 0:
                    captured = True
            except Exception:
                pass

        if not captured and shutil.which("import"):
            try:
                subprocess.run(["import", "-window", "root", "-quality", "55", tmp_frame], env=env, timeout=4, capture_output=True)
                if os.path.exists(tmp_frame) and os.path.getsize(tmp_frame) > 0:
                    captured = True
            except Exception:
                pass

        if captured and os.path.exists(tmp_frame):
            try:
                with open(tmp_frame, "rb") as f:
                    data = f.read()
                self.send_response(200)
                self.send_header("Content-Type", "image/jpeg")
                self.send_header("Content-Length", str(len(data)))
                self.send_header("Cache-Control", "no-cache, no-store, must-revalidate")
                self.send_header("Access-Control-Allow-Origin", "*")
                self.end_headers()
                self.wfile.write(data)
                return
            except Exception as e:
                pass

        # Fallback dynamic SVG frame showing live system desktop telemetry
        svg = self._generate_virtual_desktop_svg()
        svg_bytes = svg.encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "image/svg+xml")
        self.send_header("Content-Length", str(len(svg_bytes)))
        self.send_header("Cache-Control", "no-cache, no-store, must-revalidate")
        self.send_header("Access-Control-Allow-Origin", "*")
        self.end_headers()
        self.wfile.write(svg_bytes)

    def _generate_virtual_desktop_svg(self):
        hostname = socket.gethostname()
        distro = self._get_distro_name()
        uptime_sec = int(time.time() - state.start_time)
        t_str = time.strftime("%H:%M:%S UTC")
        return f"""<svg xmlns="http://www.w3.org/2000/svg" width="1280" height="720" viewBox="0 0 1280 720">
  <defs>
    <linearGradient id="bg" x1="0%" y1="0%" x2="100%" y2="100%">
      <stop offset="0%" stop-color="#020914"/>
      <stop offset="50%" stop-color="#04182b"/>
      <stop offset="100%" stop-color="#01060e"/>
    </linearGradient>
    <linearGradient id="cyanGrad" x1="0%" y1="0%" x2="100%" y2="0%">
      <stop offset="0%" stop-color="#00B8FF"/>
      <stop offset="100%" stop-color="#33CFFF"/>
    </linearGradient>
  </defs>
  <rect width="1280" height="720" fill="url(#bg)"/>
  <!-- Top GNOME / Ubuntu Panel -->
  <rect width="1280" height="36" fill="#03101c" opacity="0.95"/>
  <text x="24" y="24" fill="#00B8FF" font-family="monospace" font-size="14" font-weight="bold">HEADING AI // UBUNTU DESKTOP (VNC RFB:5900)</text>
  <text x="640" y="24" fill="#ffffff" font-family="sans-serif" font-size="14" text-anchor="middle">{t_str}</text>
  <text x="1256" y="24" fill="#00FF9D" font-family="monospace" font-size="13" text-anchor="end">● CONNECTED</text>

  <!-- Left Ubuntu Dock -->
  <rect y="36" width="60" height="684" fill="#020a14" opacity="0.9"/>
  <circle cx="30" cy="70" r="16" fill="#00B8FF" opacity="0.8"/>
  <circle cx="30" cy="120" r="16" fill="#2F6BFF" opacity="0.8"/>
  <circle cx="30" cy="170" r="16" fill="#33CFFF" opacity="0.8"/>

  <!-- Terminal Window -->
  <rect x="120" y="90" width="1040" height="560" rx="12" fill="#020813" stroke="#00B8FF" stroke-width="1.5" opacity="0.98"/>
  <rect x="120" y="90" width="1040" height="38" rx="12" fill="#05172b"/>
  <circle cx="145" cy="109" r="6" fill="#FF3B69"/>
  <circle cx="165" cy="109" r="6" fill="#FFB800"/>
  <circle cx="185" cy="109" r="6" fill="#00FF9D"/>
  <text x="640" y="114" fill="#8AA4B8" font-family="monospace" font-size="13" text-anchor="middle">veer@{hostname}: ~ (bash)</text>

  <!-- Terminal Content -->
  <text x="150" y="170" fill="#00B8FF" font-family="monospace" font-size="16">veer@{hostname}:~$ heading-agent --status</text>
  <text x="150" y="205" fill="#00FF9D" font-family="monospace" font-size="14">[✓] Ubuntu Daemon Active: v{VERSION}</text>
  <text x="150" y="235" fill="#A2C4D8" font-family="monospace" font-size="14">OS: {distro} | Host: {hostname} | Safe Mode: {'ACTIVE' if state.safe_mode else 'DISABLED'}</text>
  <text x="150" y="265" fill="#A2C4D8" font-family="monospace" font-size="14">Uptime: {uptime_sec}s | Commands Executed: {len(state.command_history)}</text>
  <text x="150" y="305" fill="#00B8FF" font-family="monospace" font-size="16">veer@{hostname}:~$ rvnc --listen 5900</text>
  <text x="150" y="340" fill="#FFE082" font-family="monospace" font-size="14">[INFO] RFB VNC API Server Ready. Touch screen to interact with mouse &amp; keyboard.</text>
  <text x="150" y="380" fill="#33CFFF" font-family="monospace" font-size="16">veer@{hostname}:~$ _</text>
</svg>"""

    def _handle_vnc_mouse(self, data):
        """Simulates mouse movements, clicks, and drags on Ubuntu GUI."""
        action = data.get("action", "click")  # "click", "move", "mousedown", "mouseup", "doubleclick"
        x = int(data.get("x", 0))
        y = int(data.get("y", 0))
        button = int(data.get("button", 1))

        if not shutil.which("xdotool"):
            self._send_json(200, {
                "success": False,
                "message": "Mouse automation requires 'xdotool'. Run 'sudo apt-get install -y xdotool'.",
                "xdotool_available": False
            })
            return

        display = os.environ.get("DISPLAY", ":0")
        env = os.environ.copy()
        env["DISPLAY"] = display

        try:
            if action == "move":
                subprocess.run(["xdotool", "mousemove", str(x), str(y)], env=env, timeout=3)
            elif action == "click":
                subprocess.run(["xdotool", "mousemove", str(x), str(y), "click", str(button)], env=env, timeout=3)
            elif action == "mousedown":
                subprocess.run(["xdotool", "mousemove", str(x), str(y), "mousedown", str(button)], env=env, timeout=3)
            elif action == "mouseup":
                subprocess.run(["xdotool", "mousemove", str(x), str(y), "mouseup", str(button)], env=env, timeout=3)
            elif action == "doubleclick":
                subprocess.run(["xdotool", "mousemove", str(x), str(y), "click", "--repeat", "2", "--delay", "100", str(button)], env=env, timeout=3)

            self._send_json(200, {
                "success": True,
                "action": action,
                "x": x,
                "y": y,
                "button": button
            })
        except Exception as e:
            self._send_json(500, {"error": f"VNC mouse error: {str(e)}"})

def main():
    global state
    parser = argparse.ArgumentParser(description="HEADING AI Ubuntu System Control Daemon")
    parser.add_argument("--port", type=int, default=DEFAULT_PORT, help="Port to listen on (default 8765)")
    parser.add_argument("--host", default=DEFAULT_HOST, help="Host to bind to (default 0.0.0.0)")
    parser.add_argument("--token", default="heading-secret-2026", help="Bearer auth token required for requests")
    parser.add_argument("--dir", default=None, help="Allowed working directory (default: user home)")
    parser.add_argument("--unsafe", action="store_true", help="Disable Safe Mode protection")

    args = parser.parse_args()

    state = HeadingAgentState(
        auth_token=args.token,
        safe_mode=not args.unsafe,
        allowed_dir=args.dir
    )

    server_address = (args.host, args.port)
    httpd = http.server.ThreadingHTTPServer(server_address, HeadingRequestHandler)

    print(f"==================================================")
    print(f"  HEADING AI — Ubuntu System Control Daemon v{VERSION}")
    print(f"==================================================")
    print(f"  Bound to:      http://{args.host}:{args.port}")
    print(f"  Auth Token:    {args.token}")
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
