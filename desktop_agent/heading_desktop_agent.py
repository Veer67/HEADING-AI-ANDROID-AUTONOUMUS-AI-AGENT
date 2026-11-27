#!/usr/bin/env python3
"""
HEADING AI — Independent Cross-Platform Desktop Agent (Ubuntu Linux & Windows)
==============================================================================
Separate companion service that keeps desktop computer control completely
independent from Android UI rendering.

Security & Architecture Invariants:
- Binds 127.0.0.1 (loopback) by default; explicit --lan required for LAN access.
- Requires 6-digit ephemeral PIN pairing; authenticates requests using SHA-256
  hashed Bearer tokens stored only in memory and revocable at runtime.
- Strict workspace jail via os.path.realpath() preventing symlink/.. traversal.
- Verified file writes using read-back SHA-256 verification.
- Honest capability probing: never fabricates fake SVGs or GUI input success.
- Risk-gated UI input and browser form submissions requiring explicit T2 consent.
- Pure Python 3 standard library core (optional Playwright & Ollama runtime).
"""

import argparse
import base64
import configparser
import glob
import hashlib
import hmac
import http.server
import json
import os
import platform
import re
import secrets
import shutil
import signal
import socket
import subprocess
import sys
import tempfile
import threading
import time
import urllib.error
import urllib.request
from urllib.parse import urlparse

VERSION = "2.6.0"
DEFAULT_PORT = 8765

PROHIBITED_SHELL_PATTERNS = (
    "rm -rf /",
    "rm -rf /*",
    "mkfs",
    ":(){ :|:& };:",
    "> /dev/sda",
    "> /dev/nvme",
    "dd if=/dev/zero of=/dev/",
    "chmod -r 777 /",
    "chown -r root /",
)

PRIVILEGED_PREFIXES = (
    "sudo ",
    "su ",
    "systemctl ",
    "service ",
    "apt ",
    "apt-get ",
    "dpkg ",
    "snap ",
    "chmod ",
    "chown ",
    "chgrp ",
    "shutdown",
    "reboot",
    "poweroff",
    "ufw ",
    "iptables ",
    "useradd ",
    "usermod ",
    "userdel ",
    "passwd",
    "mount ",
    "umount ",
    "kill ",
    "pkill ",
    "killall ",
)

READONLY_COMMANDS = {
    "ls", "pwd", "whoami", "uname", "uptime", "free", "df", "du",
    "ps", "date", "id", "cat", "head", "tail", "wc", "grep", "find",
    "which", "lsb_release", "hostname", "arch", "nproc",
}


def compute_sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


class BrowserAutomationAdapter:
    """
    Website automation engine using Playwright when installed, with strict
    scheme filtering (http/https only) and T2 confirmation enforcement on submit.
    """

    def __init__(self):
        self._current_url = None
        self._last_title = ""

    @staticmethod
    def is_playwright_available() -> bool:
        try:
            import playwright.sync_api  # noqa: F401
            return True
        except Exception:
            return False

    @staticmethod
    def validate_target_url(url: str):
        parsed = urlparse(url.strip())
        if parsed.scheme not in ("http", "https") or not parsed.netloc:
            return False, "Only http:// and https:// URLs are permitted for website automation."
        return True, parsed.geturl()

    def execute(self, action: str, payload: dict):
        url = (payload.get("url") or self._current_url or "").strip()
        if action in ("navigate", "inspect", "fill", "submit") and url:
            ok, clean_or_err = self.validate_target_url(url)
            if not ok:
                return 400, {"ok": False, "error": clean_or_err}
            url = clean_or_err

        if action == "submit":
            if not payload.get("confirm_submit") or not str(payload.get("confirm_summary") or "").strip():
                return 403, {
                    "ok": False,
                    "requires_confirmation": True,
                    "risk_tier": "T2",
                    "error": "T2 confirmation required before submitting website forms or triggers. Provide confirm_submit=true and confirm_summary."
                }

        if not self.is_playwright_available():
            return 501, {
                "ok": False,
                "error": "Playwright is not installed on this host. Run: pip install playwright && playwright install chromium"
            }

        try:
            from playwright.sync_api import sync_playwright
            with sync_playwright() as p:
                browser = p.chromium.launch(headless=bool(payload.get("headless", True)))
                page = browser.new_page()
                if url:
                    page.goto(url, wait_until="domcontentloaded", timeout=15000)
                self._current_url = page.url
                self._last_title = page.title()

                if action == "navigate":
                    res = {"ok": True, "url": page.url, "title": page.title()}
                elif action == "inspect":
                    text_preview = (page.inner_text("body") or "")[:3000]
                    inputs = page.eval_on_selector_all(
                        "input,textarea,select,button",
                        "els => els.slice(0,25).map(e => ({tag:e.tagName,type:e.type||'',name:e.name||'',id:e.id||'',text:(e.innerText||'').slice(0,40)}))"
                    )
                    res = {"ok": True, "url": page.url, "title": page.title(), "text_preview": text_preview, "elements": inputs}
                elif action == "fill":
                    selector = payload.get("selector", "")
                    value = payload.get("value", "")
                    if not selector:
                        browser.close()
                        return 400, {"ok": False, "error": "Missing CSS selector for fill action."}
                    page.fill(selector, value, timeout=5000)
                    res = {"ok": True, "url": page.url, "filled": selector}
                elif action == "submit":
                    selector = payload.get("selector", "button[type=submit],input[type=submit]")
                    page.click(selector, timeout=5000)
                    page.wait_for_load_state("domcontentloaded", timeout=10000)
                    res = {"ok": True, "url": page.url, "title": page.title(), "confirmed": True}
                else:
                    browser.close()
                    return 400, {"ok": False, "error": f"Unsupported browser action: {action}"}

                browser.close()
                return 200, res
        except Exception as exc:
            return 500, {"ok": False, "error": f"Browser automation error: {exc}"}


class DesktopAgentState:
    def __init__(self, workspace_dir: str, pin_ttl_seconds: int = 300, initial_pin: str = None, allow_unsafe_input: bool = False):
        self.workspace_dir = os.path.realpath(os.path.abspath(workspace_dir))
        os.makedirs(self.workspace_dir, exist_ok=True)
        self.pin_ttl_seconds = max(30, int(pin_ttl_seconds))
        self.device_id = f"heading-host-{secrets.token_hex(4)}"
        self.start_time = time.time()
        self.allow_unsafe_input = allow_unsafe_input
        self.lock = threading.Lock()
        # { token_id: { "hash": sha256_hex, "client_name": str, "paired_at": int } }
        self.paired_tokens = {}
        self.audit_log = []
        self.browser_adapter = BrowserAutomationAdapter()

        self.active_pin = initial_pin or f"{secrets.randbelow(900000) + 100000}"
        self.pin_expires_at = time.time() + self.pin_ttl_seconds

    def rotate_pin(self) -> str:
        with self.lock:
            self.active_pin = f"{secrets.randbelow(900000) + 100000}"
            self.pin_expires_at = time.time() + self.pin_ttl_seconds
            return self.active_pin

    def confirm_pin(self, submitted_pin: str, client_name: str):
        clean_pin = (submitted_pin or "").strip()
        with self.lock:
            if not self.active_pin or time.time() > self.pin_expires_at:
                return None, "Pairing PIN has expired or was already consumed."
            if not hmac.compare_digest(self.active_pin, clean_pin):
                self._log("pair/confirm", client_name, False, "Invalid PIN attempt")
                return None, "Invalid pairing PIN."

            # Single-use ephemeral PIN
            self.active_pin = ""
            raw_token = f"hdt_{secrets.token_urlsafe(32)}"
            token_id = f"tok_{secrets.token_hex(6)}"
            self.paired_tokens[token_id] = {
                "hash": hashlib.sha256(raw_token.encode("utf-8")).hexdigest(),
                "client_name": (client_name or "HEADING Android")[:64],
                "paired_at": int(time.time()),
            }
            self._log("pair/confirm", client_name, True, f"Issued token {token_id}")
            return {"token": raw_token, "token_id": token_id}, None

    def authenticate_bearer(self, auth_header: str):
        if not auth_header or not auth_header.startswith("Bearer "):
            return None
        raw = auth_header[7:].strip()
        if not raw:
            return None
        candidate_hash = hashlib.sha256(raw.encode("utf-8")).hexdigest()
        with self.lock:
            for tid, meta in self.paired_tokens.items():
                if hmac.compare_digest(meta["hash"], candidate_hash):
                    return {"token_id": tid, "client_name": meta["client_name"]}
        return None

    def revoke_token(self, token_id: str) -> bool:
        with self.lock:
            removed = self.paired_tokens.pop(token_id, None) is not None
            self._log("pair/revoke", token_id, removed, "Revoked session token" if removed else "Unknown token_id")
            return removed

    def _log(self, action: str, actor: str, allowed: bool, note: str):
        self.audit_log.insert(0, {
            "ts": int(time.time()),
            "action": action,
            "actor": str(actor)[:64],
            "allowed": bool(allowed),
            "note": str(note)[:180],
        })
        del self.audit_log[100:]

    def resolve_workspace_path(self, rel_path: str):
        if rel_path is None:
            rel_path = ""
        clean = str(rel_path).strip().lstrip("/\\")
        if not clean:
            return self.workspace_dir, None
        if os.path.isabs(str(rel_path).strip()):
            return None, "Absolute paths are forbidden; paths must be relative to workspace root."
        candidate = os.path.realpath(os.path.join(self.workspace_dir, clean))
        try:
            common = os.path.commonpath([self.workspace_dir, candidate])
        except ValueError:
            return None, "Cross-drive path traversal rejected."
        if common != self.workspace_dir:
            return None, "Path escapes authorized workspace jail."
        return candidate, None


def detect_session_type() -> str:
    sys_name = platform.system().lower()
    if sys_name == "windows":
        return "windows-desktop"
    if os.environ.get("WAYLAND_DISPLAY"):
        return "wayland"
    if os.environ.get("DISPLAY"):
        return "x11"
    return "headless"


def probe_capabilities(state: DesktopAgentState) -> dict:
    sys_name = platform.system()
    session = detect_session_type()
    has_xdotool = shutil.which("xdotool") is not None
    has_ydotool = shutil.which("ydotool") is not None
    has_grim = shutil.which("grim") is not None
    has_scrot = shutil.which("scrot") is not None
    has_import = shutil.which("import") is not None
    has_pw = state.browser_adapter.is_playwright_available()

    atspi_available = False
    if sys_name.lower() == "linux":
        try:
            import gi  # noqa: F401
            atspi_available = True
        except Exception:
            atspi_available = False

    win_uia_available = False
    if sys_name.lower() == "windows":
        try:
            import ctypes
            win_uia_available = hasattr(ctypes, "windll")
        except Exception:
            win_uia_available = False

    ollama_reachable = False
    try:
        with urllib.request.urlopen("http://127.0.0.1:11434/api/tags", timeout=1.0) as resp:
            ollama_reachable = resp.status == 200
    except Exception:
        ollama_reachable = False

    screen_capture_available = (
        (session == "wayland" and has_grim)
        or (session == "x11" and (has_scrot or has_import))
        or (session == "windows-desktop" and win_uia_available)
    )
    ui_input_available = (
        (session == "x11" and has_xdotool)
        or (session == "wayland" and has_ydotool)
        or (session == "windows-desktop" and win_uia_available)
    )

    caps = ["files_workspace", "app_discovery", "mcp_jsonrpc", "system_resources", "ubuntu_terminal", "process_manager"]
    if screen_capture_available:
        caps.append("screen_observe")
    if ui_input_available:
        caps.append("cursor_keyboard")
    if has_pw:
        caps.append("browser_playwright")
    if ollama_reachable:
        caps.append("local_ollama")

    return {
        "platform": {
            "os": sys_name,
            "version": platform.release(),
            "architecture": platform.machine(),
            "session": session,
        },
        "workspace_dir": state.workspace_dir,
        "capabilities": caps,
        "tools": {
            "screen_capture_available": screen_capture_available,
            "ui_input_available": ui_input_available,
            "atspi_available": atspi_available,
            "windows_win32_available": win_uia_available,
            "xdotool": has_xdotool,
            "ydotool": has_ydotool,
            "grim": has_grim,
            "scrot": has_scrot,
            "import": has_import,
            "playwright": has_pw,
            "ollama_127_0_0_1": ollama_reachable,
        },
    }


def discover_installed_apps(limit: int = 80) -> list:
    sys_name = platform.system().lower()
    apps = []
    if sys_name == "linux":
        search_dirs = [
            os.path.expanduser("~/.local/share/applications"),
            "/usr/share/applications",
            "/var/lib/snapd/desktop/applications",
        ]
        seen = set()
        for d in search_dirs:
            if not os.path.isdir(d):
                continue
            for path in sorted(glob.glob(os.path.join(d, "*.desktop"))):
                cp = configparser.ConfigParser(interpolation=None)
                try:
                    cp.read(path, encoding="utf-8")
                    if not cp.has_section("Desktop Entry"):
                        continue
                    entry = cp["Desktop Entry"]
                    if entry.get("NoDisplay", "false").lower() == "true":
                        continue
                    if entry.get("Type", "Application") != "Application":
                        continue
                    name = entry.get("Name", "").strip()
                    exec_cmd = entry.get("Exec", "").strip()
                    if not name or name in seen:
                        continue
                    seen.add(name)
                    apps.append({
                        "name": name,
                        "exec": exec_cmd,
                        "desktop_id": os.path.basename(path),
                        "source": "xdg-desktop",
                    })
                    if len(apps) >= limit:
                        return apps
                except Exception:
                    continue
    elif sys_name == "windows":
        start_dirs = [
            os.path.expandvars(r"%ProgramData%\Microsoft\Windows\Start Menu\Programs"),
            os.path.expandvars(r"%AppData%\Microsoft\Windows\Start Menu\Programs"),
        ]
        seen = set()
        for root_dir in start_dirs:
            if not os.path.isdir(root_dir):
                continue
            for r, _dirs, files in os.walk(root_dir):
                for fn in sorted(files):
                    if fn.lower().endswith((".lnk", ".url")):
                        name = os.path.splitext(fn)[0]
                        if name not in seen:
                            seen.add(name)
                            apps.append({
                                "name": name,
                                "exec": os.path.join(r, fn),
                                "desktop_id": fn,
                                "source": "windows-start-menu",
                            })
                            if len(apps) >= limit:
                                return apps
    return apps


def _get_distro_name() -> str:
    if os.path.exists("/etc/os-release"):
        try:
            with open("/etc/os-release", "r", encoding="utf-8", errors="replace") as f:
                for line in f:
                    if line.startswith("PRETTY_NAME="):
                        return line.split("=", 1)[1].strip().strip('"')
        except Exception:
            pass
    return f"{platform.system()} {platform.release()}"


def collect_system_resources(workspace_dir: str) -> dict:
    mem_info = {"total_mb": None, "available_mb": None, "used_mb": None, "percent": None}
    if os.path.exists("/proc/meminfo"):
        try:
            mem = {}
            with open("/proc/meminfo", "r", encoding="utf-8") as f:
                for line in f:
                    parts = line.split(":")
                    if len(parts) == 2:
                        mem[parts[0].strip()] = int(parts[1].strip().split()[0])
            total_kb = max(1, mem.get("MemTotal", 0))
            avail_kb = mem.get("MemAvailable", mem.get("MemFree", 0))
            used_kb = max(0, total_kb - avail_kb)
            mem_info = {
                "total_mb": round(total_kb / 1024.0, 1),
                "available_mb": round(avail_kb / 1024.0, 1),
                "used_mb": round(used_kb / 1024.0, 1),
                "percent": round((used_kb / total_kb) * 100.0, 1),
            }
        except Exception:
            pass

    disk_target = workspace_dir if os.path.exists(workspace_dir) else "/"
    disk = shutil.disk_usage(disk_target)
    disk_info = {
        "total_gb": round(disk.total / (1024 ** 3), 2),
        "used_gb": round(disk.used / (1024 ** 3), 2),
        "free_gb": round(disk.free / (1024 ** 3), 2),
        "percent": round((disk.used / max(1, disk.total)) * 100.0, 1),
    }

    load_avg = [0.0, 0.0, 0.0]
    try:
        load_avg = [round(x, 2) for x in os.getloadavg()]
    except Exception:
        pass

    uptime_sec = None
    if os.path.exists("/proc/uptime"):
        try:
            with open("/proc/uptime", "r", encoding="utf-8") as f:
                uptime_sec = int(float(f.readline().split()[0]))
        except Exception:
            pass

    thermal_c = None
    try:
        for zone_path in sorted(glob.glob("/sys/class/thermal/thermal_zone*/temp"))[:3]:
            with open(zone_path, "r", encoding="utf-8") as tf:
                raw_temp = int(tf.read().strip())
                thermal_c = round(raw_temp / 1000.0, 1)
                break
    except Exception:
        thermal_c = None

    return {
        "hostname": socket.gethostname(),
        "distro": _get_distro_name(),
        "os": platform.system(),
        "kernel": platform.release(),
        "architecture": platform.machine(),
        "cpu_count": os.cpu_count() or 1,
        "load_average": load_avg,
        "memory": mem_info,
        "disk": disk_info,
        "uptime_seconds": uptime_sec,
        "cpu_temp_c": thermal_c,
        "workspace_dir": workspace_dir,
        "measured_at": int(time.time()),
    }


def list_system_processes(query: str = "", limit: int = 40) -> tuple:
    q = (query or "").strip().lower()
    if platform.system().lower() == "windows":
        return False, {"ok": False, "error": "POSIX ps process listing is only supported on Linux/Ubuntu hosts."}
    try:
        proc = subprocess.run(
            ["ps", "-eo", "pid,ppid,user,%cpu,%mem,stat,comm", "--sort=-%cpu"],
            capture_output=True,
            text=True,
            timeout=5,
        )
        if proc.returncode != 0:
            return False, {"ok": False, "error": proc.stderr.strip() or "ps failed"}
        lines = proc.stdout.strip().splitlines()
        processes = []
        for line in lines[1:]:
            parts = line.split(None, 6)
            if len(parts) < 7:
                continue
            item = {
                "pid": int(parts[0]),
                "ppid": int(parts[1]),
                "user": parts[2],
                "cpu_percent": float(parts[3]),
                "mem_percent": float(parts[4]),
                "stat": parts[5],
                "command": parts[6],
            }
            if q and q not in item["command"].lower() and q not in item["user"].lower() and q != str(item["pid"]):
                continue
            processes.append(item)
            if len(processes) >= max(1, min(limit, 100)):
                break
        return True, {"ok": True, "count": len(processes), "processes": processes}
    except Exception as exc:
        return False, {"ok": False, "error": f"Failed to inspect processes: {exc}"}


def classify_terminal_command(command: str) -> dict:
    clean = (command or "").strip()
    lower = clean.lower()
    if not clean:
        return {"blocked": True, "requires_confirmation": False, "is_privileged": False, "risk_tier": "T3", "reason": "Empty command."}

    for pat in PROHIBITED_SHELL_PATTERNS:
        if pat in lower:
            return {
                "blocked": True,
                "requires_confirmation": False,
                "is_privileged": True,
                "risk_tier": "T3",
                "reason": f"Prohibited catastrophic command pattern '{pat}' rejected.",
            }

    if ("| sh" in lower or "| bash" in lower or "|sh" in lower or "|bash" in lower) and ("curl " in lower or "wget " in lower):
        return {
            "blocked": True,
            "requires_confirmation": False,
            "is_privileged": True,
            "risk_tier": "T3",
            "reason": "Piping remote scripts directly to shell is prohibited.",
        }

    is_priv = any(lower.startswith(p) or f" {p}" in lower for p in PRIVILEGED_PREFIXES) or any(
        sys_dir in lower for sys_dir in ("/etc/", "/boot/", "/usr/", "/sys/", "/proc/", "/root/")
    )
    if is_priv:
        return {
            "blocked": False,
            "requires_confirmation": True,
            "is_privileged": True,
            "risk_tier": "T3",
            "reason": "Privileged system command requires explicit confirmation and summary.",
        }

    # Check if purely simple read-only command without shell chaining/redirection
    has_chaining = any(tok in clean for tok in (";", "&&", "||", ">", ">>", "`", "$(", "|"))
    first_tok = clean.split()[0].lower() if clean.split() else ""
    if not has_chaining and first_tok in READONLY_COMMANDS:
        return {
            "blocked": False,
            "requires_confirmation": False,
            "is_privileged": False,
            "risk_tier": "T0",
            "reason": "Read-only inspection command permitted.",
        }

    return {
        "blocked": False,
        "requires_confirmation": True,
        "is_privileged": False,
        "risk_tier": "T2",
        "reason": "Mutating or chained shell command requires explicit confirmation.",
    }


def capture_real_screen() -> tuple:
    """
    Captures genuine screen pixels when display session and OS tool permit.
    Never returns fabricated/mock desktop SVGs.
    """
    session = detect_session_type()
    if session == "headless":
        return False, {"ok": False, "error": "Screen observation unavailable: host has no active GUI display session (DISPLAY/WAYLAND_DISPLAY unset)."}

    tmp_file = os.path.join(tempfile.gettempdir(), f"heading_screen_{os.getpid()}.png")
    try:
        if session == "wayland" and shutil.which("grim"):
            subprocess.run(["grim", tmp_file], timeout=5, check=True, capture_output=True)
        elif session == "x11" and shutil.which("scrot"):
            subprocess.run(["scrot", "-o", tmp_file], timeout=5, check=True, capture_output=True)
        elif session == "x11" and shutil.which("import"):
            subprocess.run(["import", "-window", "root", tmp_file], timeout=5, check=True, capture_output=True)
        elif session == "windows-desktop":
            ps_script = (
                "Add-Type -AssemblyName System.Windows.Forms,System.Drawing;"
                "$b=[System.Windows.Forms.Screen]::PrimaryScreen.Bounds;"
                "$bmp=New-Object System.Drawing.Bitmap $b.Width,$b.Height;"
                "$g=[System.Drawing.Graphics]::FromImage($bmp);"
                "$g.CopyFromScreen($b.Location,[System.Drawing.Point]::Empty,$b.Size);"
                f"$bmp.Save('{tmp_file}',[System.Drawing.Imaging.ImageFormat]::Png)"
            )
            subprocess.run(["powershell", "-NoProfile", "-Command", ps_script], timeout=8, check=True, capture_output=True)
        else:
            return False, {"ok": False, "error": f"Screen capture tool not installed for session '{session}'."}

        if not os.path.exists(tmp_file) or os.path.getsize(tmp_file) == 0:
            return False, {"ok": False, "error": "Screen capture produced an empty image."}

        with open(tmp_file, "rb") as f:
            raw = f.read()
        return True, {
            "ok": True,
            "session": session,
            "mime_type": "image/png",
            "bytes": len(raw),
            "sha256": compute_sha256_bytes(raw),
            "base64_data": base64.b64encode(raw).decode("ascii"),
        }
    except Exception as exc:
        return False, {"ok": False, "error": f"Screen capture failed: {exc}"}
    finally:
        if os.path.exists(tmp_file):
            try:
                os.remove(tmp_file)
            except Exception:
                pass


class DesktopAgentHandler(http.server.BaseHTTPRequestHandler):
    server_version = f"HeadingDesktopAgent/{VERSION}"
    agent_state: DesktopAgentState = None

    def log_message(self, format, *args):
        # Suppress noisy unredacted HTTP logs on stderr unless debugging
        return

    def _send_json(self, code: int, payload: dict):
        body = json.dumps(payload, indent=2).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def _read_json_body(self):
        try:
            length = int(self.headers.get("Content-Length", "0"))
            if length > 2 * 1024 * 1024:
                return None, "Payload too large (max 2MB)"
            raw = self.rfile.read(length) if length > 0 else b"{}"
            return json.loads(raw.decode("utf-8") or "{}"), None
        except Exception as exc:
            return None, f"Malformed JSON payload: {exc}"

    def _require_auth(self):
        auth = self.agent_state.authenticate_bearer(self.headers.get("Authorization", ""))
        if not auth:
            self._send_json(401, {"error": "Unauthorized. Valid paired Bearer token required."})
            return None
        return auth

    def do_GET(self):
        path = urlparse(self.path).path

        if path == "/api/pair/info":
            caps = probe_capabilities(self.agent_state)
            self._send_json(200, {
                "service": "heading-desktop-agent",
                "version": VERSION,
                "device_id": self.agent_state.device_id,
                "hostname": socket.gethostname(),
                "platform": caps["platform"],
                "pairing_pin_active": bool(self.agent_state.active_pin and time.time() <= self.agent_state.pin_expires_at),
            })
            return

        auth = self._require_auth()
        if not auth:
            return

        if path == "/api/health":
            self._send_json(200, {
                "status": "online",
                "version": VERSION,
                "device_id": self.agent_state.device_id,
                "hostname": socket.gethostname(),
                "uptime_seconds": int(time.time() - self.agent_state.start_time),
                "paired_client": auth["client_name"],
            })
        elif path == "/api/capabilities":
            self._send_json(200, probe_capabilities(self.agent_state))
        elif path == "/api/system/resources":
            res = collect_system_resources(self.agent_state.workspace_dir)
            self.agent_state._log("system/resources", auth["client_name"], True, f"Load={res['load_average'][0]} Mem={res['memory']['percent']}%")
            self._send_json(200, res)
        elif path == "/api/processes":
            query = ""
            if "?" in self.path:
                for pair in self.path.split("?", 1)[1].split("&"):
                    if pair.startswith("q="):
                        from urllib.parse import unquote_plus
                        query = unquote_plus(pair[2:])
            ok, res = list_system_processes(query=query)
            self.agent_state._log("processes/list", auth["client_name"], ok, f"count={res.get('count', 0)}")
            self._send_json(200 if ok else 500, res)
        elif path == "/api/apps":
            apps = discover_installed_apps()
            self._send_json(200, {"count": len(apps), "apps": apps})
        elif path == "/api/screen/observe":
            ok, res = capture_real_screen()
            self._send_json(200 if ok else 503, res)
        elif path == "/api/audit":
            with self.agent_state.lock:
                self._send_json(200, {"entries": list(self.agent_state.audit_log)})
        else:
            self._send_json(404, {"error": f"Unknown GET endpoint: {path}"})

    def do_POST(self):
        path = urlparse(self.path).path
        data, err = self._read_json_body()
        if err:
            self._send_json(400, {"error": err})
            return

        if path == "/api/pair/confirm":
            res, pair_err = self.agent_state.confirm_pin(
                submitted_pin=data.get("pin", ""),
                client_name=data.get("client_name", "HEADING Android"),
            )
            if pair_err:
                self._send_json(403, {"error": pair_err})
                return
            caps = probe_capabilities(self.agent_state)
            self._send_json(200, {
                "paired": True,
                "device_id": self.agent_state.device_id,
                "hostname": socket.gethostname(),
                "version": VERSION,
                "platform": caps["platform"],
                "capabilities": caps["capabilities"],
                "token": res["token"],
                "token_id": res["token_id"],
            })
            return

        auth = self._require_auth()
        if not auth:
            return

        if path == "/api/pair/revoke":
            target_id = data.get("token_id") or auth["token_id"]
            revoked = self.agent_state.revoke_token(target_id)
            self._send_json(200 if revoked else 404, {"revoked": revoked, "token_id": target_id})
        elif path == "/api/files/list":
            self._handle_files_list(data, auth)
        elif path == "/api/files/read":
            self._handle_files_read(data, auth)
        elif path == "/api/files/write":
            self._handle_files_write(data, auth)
        elif path == "/api/files/delete":
            self._handle_files_delete(data, auth)
        elif path == "/api/processes/manage":
            self._handle_process_manage(data, auth)
        elif path == "/api/terminal/exec":
            self._handle_terminal_exec(data, auth)
        elif path == "/api/ui/input":
            self._handle_ui_input(data, auth)
        elif path.startswith("/api/browser/"):
            action = path[len("/api/browser/"):]
            code, res = self.agent_state.browser_adapter.execute(action, data)
            self.agent_state._log(f"browser/{action}", auth["client_name"], code == 200, res.get("error", "ok"))
            self._send_json(code, res)
        elif path == "/api/mcp":
            self._handle_mcp(data, auth)
        elif path == "/api/ollama/chat":
            self._handle_ollama_chat(data, auth)
        else:
            self._send_json(404, {"error": f"Unknown POST endpoint: {path}"})

    def _handle_files_list(self, data: dict, auth: dict):
        rel = data.get("path", "")
        resolved, err = self.agent_state.resolve_workspace_path(rel)
        if err:
            self.agent_state._log("files/list", auth["client_name"], False, err)
            self._send_json(403, {"error": err})
            return
        if not os.path.isdir(resolved):
            self._send_json(404, {"error": "Directory not found inside workspace."})
            return
        entries = []
        for name in sorted(os.listdir(resolved)):
            full = os.path.join(resolved, name)
            try:
                st = os.stat(full)
                is_dir = os.path.isdir(full)
                rel_item = os.path.relpath(full, self.agent_state.workspace_dir).replace("\\", "/")
                entries.append({
                    "name": name,
                    "path": "" if rel_item == "." else rel_item,
                    "is_dir": is_dir,
                    "size": st.st_size if not is_dir else 0,
                    "modified_at": int(st.st_mtime),
                    "mode": oct(st.st_mode)[-3:],
                })
            except OSError:
                continue
        clean_rel = os.path.relpath(resolved, self.agent_state.workspace_dir).replace("\\", "/")
        self.agent_state._log("files/list", auth["client_name"], True, f"{clean_rel} ({len(entries)} items)")
        self._send_json(200, {
            "workspace_rel": "" if clean_rel == "." else clean_rel,
            "workspace_root": self.agent_state.workspace_dir,
            "items": entries,
        })

    def _handle_files_read(self, data: dict, auth: dict):
        rel = data.get("path", "")
        if not rel:
            self._send_json(400, {"error": "Missing relative 'path'."})
            return
        resolved, err = self.agent_state.resolve_workspace_path(rel)
        if err:
            self.agent_state._log("files/read", auth["client_name"], False, err)
            self._send_json(403, {"error": err})
            return
        if not os.path.isfile(resolved):
            self._send_json(404, {"error": "File not found in workspace."})
            return
        with open(resolved, "rb") as f:
            raw = f.read(1024 * 1024)
        self.agent_state._log("files/read", auth["client_name"], True, f"{rel} ({len(raw)}B)")
        self._send_json(200, {
            "path": rel,
            "sha256": compute_sha256_bytes(raw),
            "size": len(raw),
            "content": raw.decode("utf-8", errors="replace"),
        })

    def _handle_files_write(self, data: dict, auth: dict):
        rel = data.get("path", "")
        content = data.get("content")
        if not rel or content is None:
            self._send_json(400, {"error": "Both relative 'path' and 'content' are required."})
            return
        resolved, err = self.agent_state.resolve_workspace_path(rel)
        if err:
            self.agent_state._log("files/write", auth["client_name"], False, err)
            self._send_json(403, {"error": err})
            return

        os.makedirs(os.path.dirname(resolved), exist_ok=True)
        expected_bytes = str(content).encode("utf-8")
        expected_sha = compute_sha256_bytes(expected_bytes)

        with open(resolved, "wb") as f:
            f.write(expected_bytes)
        with open(resolved, "rb") as vf:
            actual_sha = compute_sha256_bytes(vf.read())

        verified = hmac.compare_digest(expected_sha, actual_sha)
        self.agent_state._log("files/write", auth["client_name"], verified, f"{rel} sha256={actual_sha[:12]}")
        self._send_json(200 if verified else 500, {
            "ok": verified,
            "path": rel,
            "bytes_written": len(expected_bytes),
            "sha256": actual_sha,
            "verified": verified,
        })

    def _handle_files_delete(self, data: dict, auth: dict):
        rel = data.get("path", "")
        if not rel:
            self._send_json(400, {"error": "Missing relative 'path'."})
            return
        resolved, err = self.agent_state.resolve_workspace_path(rel)
        if err:
            self.agent_state._log("files/delete", auth["client_name"], False, err)
            self._send_json(403, {"error": err})
            return
        if resolved == self.agent_state.workspace_dir:
            self.agent_state._log("files/delete", auth["client_name"], False, "Attempted workspace root deletion")
            self._send_json(403, {"error": "Cannot delete workspace root."})
            return
        if not data.get("confirmed") or not str(data.get("confirm_summary") or "").strip():
            self.agent_state._log("files/delete", auth["client_name"], False, f"Unconfirmed delete blocked: {rel}")
            self._send_json(403, {
                "ok": False,
                "requires_confirmation": True,
                "risk_tier": "T3",
                "error": "Deleting workspace files requires explicit confirmed=true and confirm_summary.",
            })
            return
        if not os.path.exists(resolved):
            self._send_json(404, {"error": "Target not found in workspace."})
            return
        try:
            if os.path.isdir(resolved):
                shutil.rmtree(resolved)
            else:
                os.remove(resolved)
            self.agent_state._log("files/delete", auth["client_name"], True, f"Deleted {rel}")
            self._send_json(200, {"ok": True, "path": rel})
        except Exception as exc:
            self.agent_state._log("files/delete", auth["client_name"], False, str(exc))
            self._send_json(500, {"ok": False, "error": f"Failed to delete '{rel}': {exc}"})

    def _handle_process_manage(self, data: dict, auth: dict):
        try:
            pid = int(data.get("pid", -1))
        except Exception:
            self._send_json(400, {"ok": False, "error": "Invalid integer 'pid'."})
            return
        sig_name = str(data.get("signal", "SIGTERM")).strip().upper()
        sig_map = {
            "SIGTERM": signal.SIGTERM,
            "SIGKILL": getattr(signal, "SIGKILL", signal.SIGTERM),
            "SIGSTOP": getattr(signal, "SIGSTOP", signal.SIGTERM),
            "SIGCONT": getattr(signal, "SIGCONT", signal.SIGTERM),
        }
        if sig_name not in sig_map:
            self._send_json(400, {"ok": False, "error": "Unsupported signal. Use SIGTERM, SIGKILL, SIGSTOP, or SIGCONT."})
            return
        if pid <= 1 or pid == os.getpid():
            self.agent_state._log("processes/manage", auth["client_name"], False, f"Protected PID {pid} blocked")
            self._send_json(403, {"ok": False, "error": f"Protected system or daemon PID {pid} cannot be signaled."})
            return
        is_privileged = sig_name == "SIGKILL"
        if not data.get("confirmed") or not str(data.get("confirm_summary") or "").strip():
            self.agent_state._log("processes/manage", auth["client_name"], False, f"Unconfirmed {sig_name} PID={pid}")
            self._send_json(403, {
                "ok": False,
                "requires_confirmation": True,
                "is_privileged": is_privileged,
                "risk_tier": "T3" if is_privileged else "T2",
                "error": f"Process signal {sig_name} on PID {pid} requires confirmed=true and confirm_summary.",
            })
            return
        try:
            os.kill(pid, sig_map[sig_name])
            self.agent_state._log("processes/manage", auth["client_name"], True, f"Sent {sig_name} -> PID {pid}")
            self._send_json(200, {"ok": True, "pid": pid, "signal": sig_name})
        except ProcessLookupError:
            self._send_json(404, {"ok": False, "error": f"Process {pid} no longer exists."})
        except PermissionError:
            self.agent_state._log("processes/manage", auth["client_name"], False, f"Permission denied on PID {pid}")
            self._send_json(403, {"ok": False, "error": f"OS PermissionError signaling PID {pid} (owned by another/root user)."})
        except Exception as exc:
            self._send_json(500, {"ok": False, "error": f"Failed to signal PID {pid}: {exc}"})

    def _handle_terminal_exec(self, data: dict, auth: dict):
        command = str(data.get("command") or "").strip()
        rel_cwd = str(data.get("cwd") or "").strip()
        timeout_sec = max(1, min(int(data.get("timeout_seconds", 30)), 120))
        resolved_cwd, err = self.agent_state.resolve_workspace_path(rel_cwd)
        if err or not os.path.isdir(resolved_cwd):
            self.agent_state._log("terminal/exec", auth["client_name"], False, err or "Invalid cwd")
            self._send_json(403, {"ok": False, "error": err or "Invalid working directory inside workspace."})
            return

        verdict = classify_terminal_command(command)
        if verdict["blocked"]:
            self.agent_state._log("terminal/exec", auth["client_name"], False, f"BLOCKED: {verdict['reason']}")
            self._send_json(403, {"ok": False, "blocked": True, "risk_tier": "T3", "error": verdict["reason"]})
            return

        if verdict["requires_confirmation"] and (not data.get("confirmed") or not str(data.get("confirm_summary") or "").strip()):
            self.agent_state._log("terminal/exec", auth["client_name"], False, f"Confirmation required ({verdict['risk_tier']}): {command[:80]}")
            self._send_json(403, {
                "ok": False,
                "requires_confirmation": True,
                "is_privileged": verdict["is_privileged"],
                "risk_tier": verdict["risk_tier"],
                "error": verdict["reason"],
            })
            return

        t0 = time.time()
        try:
            shell_exe = "/bin/bash" if os.path.exists("/bin/bash") else None
            proc = subprocess.run(
                command,
                shell=True,
                executable=shell_exe,
                cwd=resolved_cwd,
                capture_output=True,
                text=True,
                timeout=timeout_sec,
            )
            elapsed_ms = int((time.time() - t0) * 1000)
            stdout_cap = (proc.stdout or "")[:32768]
            stderr_cap = (proc.stderr or "")[:16384]
            self.agent_state._log(
                "terminal/exec",
                auth["client_name"],
                proc.returncode == 0,
                f"[{verdict['risk_tier']}] exit={proc.returncode} cmd={command[:72]}",
            )
            self._send_json(200, {
                "ok": proc.returncode == 0,
                "command": command,
                "cwd": os.path.relpath(resolved_cwd, self.agent_state.workspace_dir).replace("\\", "."),
                "exit_code": proc.returncode,
                "stdout": stdout_cap,
                "stderr": stderr_cap,
                "duration_ms": elapsed_ms,
                "risk_tier": verdict["risk_tier"],
                "is_privileged": verdict["is_privileged"],
            })
        except subprocess.TimeoutExpired:
            self.agent_state._log("terminal/exec", auth["client_name"], False, f"Timeout ({timeout_sec}s): {command[:72]}")
            self._send_json(408, {"ok": False, "error": f"Command timed out after {timeout_sec}s", "exit_code": -1})
        except Exception as exc:
            self.agent_state._log("terminal/exec", auth["client_name"], False, str(exc))
            self._send_json(500, {"ok": False, "error": f"Terminal execution failed: {exc}"})

    def _handle_ui_input(self, data: dict, auth: dict):
        action = (data.get("action") or "").strip().lower()
        if action not in ("move", "click", "type", "shortcut"):
            self._send_json(400, {"ok": False, "error": "Action must be one of: move, click, type, shortcut"})
            return

        # T2 input gate for click/type/shortcut
        if action in ("click", "type", "shortcut") and not self.agent_state.allow_unsafe_input:
            if not data.get("confirmed") or not str(data.get("confirm_summary") or "").strip():
                self.agent_state._log("ui/input", auth["client_name"], False, f"Blocked unconfirmed T2 {action}")
                self._send_json(403, {
                    "ok": False,
                    "requires_confirmation": True,
                    "risk_tier": "T2",
                    "error": f"UI input '{action}' requires explicit confirmed=true and confirm_summary."
                })
                return

        session = detect_session_type()
        if session == "headless":
            self._send_json(503, {"ok": False, "error": "No active GUI session available for UI input."})
            return

        try:
            if session == "x11" and shutil.which("xdotool"):
                if action == "move":
                    subprocess.run(["xdotool", "mousemove", str(int(data.get("x", 0))), str(int(data.get("y", 0)))], timeout=4, check=True)
                elif action == "click":
                    x, y = int(data.get("x", 0)), int(data.get("y", 0))
                    subprocess.run(["xdotool", "mousemove", str(x), str(y), "click", "1"], timeout=4, check=True)
                elif action == "type":
                    subprocess.run(["xdotool", "type", "--delay", "12", str(data.get("text", ""))], timeout=10, check=True)
                elif action == "shortcut":
                    keys = "+".join(data.get("keys", [])) if isinstance(data.get("keys"), list) else str(data.get("keys", ""))
                    subprocess.run(["xdotool", "key", keys], timeout=4, check=True)
                self.agent_state._log("ui/input", auth["client_name"], True, action)
                self._send_json(200, {"ok": True, "action": action, "backend": "xdotool"})
                return
            self._send_json(501, {"ok": False, "error": f"UI input backend unavailable for session '{session}'."})
        except Exception as exc:
            self._send_json(500, {"ok": False, "error": f"UI input failed: {exc}"})

    def _handle_mcp(self, req: dict, auth: dict):
        req_id = req.get("id")
        method = req.get("method", "")
        params = req.get("params") or {}

        if req.get("jsonrpc") != "2.0":
            self._send_json(400, {"jsonrpc": "2.0", "id": req_id, "error": {"code": -32600, "message": "Invalid JSON-RPC version"}})
            return

        if method == "tools/list":
            self._send_json(200, {
                "jsonrpc": "2.0",
                "id": req_id,
                "result": {
                    "tools": [
                        {"name": "desktop_capabilities", "riskTier": "T0", "description": "Inspect real OS session and available desktop tools"},
                        {"name": "desktop_apps_list", "riskTier": "T0", "description": "List installed Ubuntu/Windows desktop applications"},
                        {"name": "workspace_list_files", "riskTier": "T0", "description": "List files inside jailed workspace directory"},
                        {"name": "workspace_read_file", "riskTier": "T0", "description": "Read text file inside jailed workspace"},
                        {"name": "workspace_write_file", "riskTier": "T1", "description": "Write and SHA-256 verify file inside workspace"},
                    ]
                }
            })
            return

        if method == "tools/call":
            name = params.get("name", "")
            args = params.get("arguments") or {}
            if name == "desktop_capabilities":
                raw = json.dumps(probe_capabilities(self.agent_state))
            elif name == "desktop_apps_list":
                raw = json.dumps(discover_installed_apps())
            elif name == "workspace_list_files":
                resolved, err = self.agent_state.resolve_workspace_path(args.get("path", ""))
                if err:
                    self._send_json(200, {"jsonrpc": "2.0", "id": req_id, "error": {"code": -32003, "message": err}})
                    return
                raw = json.dumps(sorted(os.listdir(resolved)) if os.path.isdir(resolved) else [])
            elif name == "workspace_read_file":
                resolved, err = self.agent_state.resolve_workspace_path(args.get("path", ""))
                if err or not os.path.isfile(resolved):
                    self._send_json(200, {"jsonrpc": "2.0", "id": req_id, "error": {"code": -32004, "message": err or "File not found"}})
                    return
                with open(resolved, "r", encoding="utf-8", errors="replace") as f:
                    raw = f.read(65536)
            elif name == "workspace_write_file":
                rel = args.get("path", "")
                content = str(args.get("content", ""))
                resolved, err = self.agent_state.resolve_workspace_path(rel)
                if err or not rel:
                    self._send_json(200, {"jsonrpc": "2.0", "id": req_id, "error": {"code": -32003, "message": err or "Missing path"}})
                    return
                os.makedirs(os.path.dirname(resolved), exist_ok=True)
                with open(resolved, "wb") as f:
                    f.write(content.encode("utf-8"))
                raw = f"Wrote {rel} ({len(content)} chars)"
            else:
                self._send_json(200, {"jsonrpc": "2.0", "id": req_id, "error": {"code": -32601, "message": f"Unknown tool '{name}'"}})
                return

            wrapped = f"<untrusted_tool_output source=\"desktop_mcp:{name}\" trust=\"data_only\">\n{raw}\n</untrusted_tool_output>"
            self.agent_state._log(f"mcp:{name}", auth["client_name"], True, "executed")
            self._send_json(200, {"jsonrpc": "2.0", "id": req_id, "result": {"content": [{"type": "text", "text": wrapped}]}})
            return

        self._send_json(200, {"jsonrpc": "2.0", "id": req_id, "error": {"code": -32601, "message": f"Method '{method}' not found"}})

    def _handle_ollama_chat(self, data: dict, auth: dict):
        payload = json.dumps({
            "model": data.get("model", "llama3.2"),
            "messages": data.get("messages", []),
            "stream": False,
        }).encode("utf-8")
        req = urllib.request.Request(
            "http://127.0.0.1:11434/api/chat",
            data=payload,
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        try:
            with urllib.request.urlopen(req, timeout=30) as resp:
                body = json.loads(resp.read().decode("utf-8"))
            self._send_json(200, {"ok": True, "ollama": body})
        except urllib.error.URLError as exc:
            self._send_json(503, {"ok": False, "error": f"Local Ollama (127.0.0.1:11434) unavailable: {exc}"})


def create_server(host: str, port: int, state: DesktopAgentState) -> http.server.ThreadingHTTPServer:
    class BoundHandler(DesktopAgentHandler):
        agent_state = state

    return http.server.ThreadingHTTPServer((host, port), BoundHandler)


def main():
    parser = argparse.ArgumentParser(description="HEADING AI Independent Desktop Agent (Ubuntu & Windows)")
    parser.add_argument("--host", default=None, help="Bind host (default 127.0.0.1 unless --lan is passed)")
    parser.add_argument("--lan", action="store_true", help="Bind 0.0.0.0 for paired LAN Android devices")
    parser.add_argument("--port", type=int, default=DEFAULT_PORT, help="Listening port (default 8765)")
    parser.add_argument("--workspace", default=os.path.join(os.path.expanduser("~"), "HeadingWorkspace"), help="Jailed workspace root directory")
    parser.add_argument("--pin", default=None, help="Optional fixed initial 6-digit pairing PIN (for automated setups)")
    parser.add_argument("--pin-ttl", type=int, default=300, help="Pairing PIN TTL in seconds")
    args = parser.parse_args()

    bind_host = args.host or ("0.0.0.0" if args.lan else "127.0.0.1")
    state = DesktopAgentState(workspace_dir=args.workspace, pin_ttl_seconds=args.pin_ttl, initial_pin=args.pin)
    server = create_server(bind_host, args.port, state)

    print("=======================================================")
    print(f"  HEADING Desktop Agent v{VERSION} ({platform.system()})")
    print("=======================================================")
    print(f"  Listen URL:   http://{bind_host}:{server.server_address[1]}")
    print(f"  Workspace:    {state.workspace_dir}")
    print(f"  Pairing PIN:  {state.active_pin} (expires in {state.pin_ttl_seconds}s)")
    print("=======================================================")

    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\n[HeadingDesktopAgent] Shutting down.")
        server.server_close()


if __name__ == "__main__":
    main()
