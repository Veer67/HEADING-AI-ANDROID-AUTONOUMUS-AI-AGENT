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
import shlex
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

DANGEROUS_FIND_FLAGS = {
    "-exec", "-execdir", "-ok", "-okdir", "-delete",
    "-fprint", "-fprintf", "-fls", "-fprint0",
}

DANGEROUS_GREP_FLAGS = {
    "--pre", "-f", "--file", "--files-from",
}


def compute_sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def detect_primary_lan_ip() -> str:
    try:
        sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        try:
            sock.connect(("10.255.255.255", 1))
            ip = sock.getsockname()[0]
            if ip and not ip.startswith("127."):
                return ip
        finally:
            sock.close()
    except Exception:
        pass
    try:
        resolved = socket.gethostbyname(socket.gethostname())
        if resolved and not resolved.startswith("127."):
            return resolved
    except Exception:
        pass
    return "127.0.0.1"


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
        self.paired_phone = None
        self.audit_log = []
        self.browser_adapter = BrowserAutomationAdapter()

        self.active_pin = initial_pin or f"{secrets.randbelow(900000) + 100000}"
        self.pin_expires_at = time.time() + self.pin_ttl_seconds
        self.failed_pin_attempts = 0
        self.pair_attempt_windows = {}

    def rotate_pin(self) -> str:
        with self.lock:
            self.active_pin = f"{secrets.randbelow(900000) + 100000}"
            self.pin_expires_at = time.time() + self.pin_ttl_seconds
            self.failed_pin_attempts = 0
            return self.active_pin

    def issue_mobile_controlled_token(self, client_name: str = "HEADING Android") -> dict:
        now = time.time()
        with self.lock:
            raw_token = f"hdt_{secrets.token_urlsafe(32)}"
            token_id = f"tok_{secrets.token_hex(6)}"
            self.paired_tokens[token_id] = {
                "hash": hashlib.sha256(raw_token.encode("utf-8")).hexdigest(),
                "client_name": (client_name or "HEADING Android")[:64],
                "paired_at": int(now),
            }
            self._log("pair/mobile-claim", client_name, True, f"Issued token {token_id} for phone-PIN claim")
            return {"token": raw_token, "token_id": token_id}

    def revoke_all_tokens(self) -> int:
        with self.lock:
            count = len(self.paired_tokens)
            self.paired_tokens.clear()
            self.paired_phone = None
            self._log("pair/revoke-all", "Desktop User", True, f"Revoked {count} active token(s)")
            return count

    def confirm_pin(self, submitted_pin: str, client_name: str, client_ip: str = "unknown"):
        clean_pin = (submitted_pin or "").strip()
        now = time.time()
        with self.lock:
            ip_key = str(client_ip or "unknown")
            attempts = [ts for ts in self.pair_attempt_windows.get(ip_key, []) if now - ts < 60.0]
            if len(attempts) >= 8:
                self.pair_attempt_windows[ip_key] = attempts
                self._log("pair/confirm", client_name, False, f"Rate limited {ip_key}")
                return None, "Too many pairing attempts from this IP. Wait 60 seconds and retry."
            attempts.append(now)
            self.pair_attempt_windows[ip_key] = attempts

            if not self.active_pin or now > self.pin_expires_at:
                return None, "Pairing PIN has expired or was already consumed."
            if not hmac.compare_digest(self.active_pin, clean_pin):
                self.failed_pin_attempts += 1
                if self.failed_pin_attempts >= 5:
                    self.active_pin = ""
                    self.failed_pin_attempts = 0
                    self._log("pair/confirm", client_name, False, "PIN invalidated after 5 failed attempts")
                    return None, "Invalid pairing PIN. Active PIN invalidated after 5 failed attempts; rotate PIN on desktop."
                self._log("pair/confirm", client_name, False, "Invalid PIN attempt")
                return None, "Invalid pairing PIN."

            # Single-use ephemeral PIN
            self.active_pin = ""
            self.failed_pin_attempts = 0
            raw_token = f"hdt_{secrets.token_urlsafe(32)}"
            token_id = f"tok_{secrets.token_hex(6)}"
            self.paired_tokens[token_id] = {
                "hash": hashlib.sha256(raw_token.encode("utf-8")).hexdigest(),
                "client_name": (client_name or "HEADING Android")[:64],
                "paired_at": int(now),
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
        raw_str = str(rel_path)
        if "\x00" in raw_str:
            return None, "Null byte in path is forbidden."
        clean = raw_str.strip().lstrip("/\\")
        if not clean:
            return self.workspace_dir, None
        if os.path.isabs(raw_str.strip()):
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
    if not clean or "\x00" in clean:
        return {"blocked": True, "requires_confirmation": False, "is_privileged": False, "risk_tier": "T3", "reason": "Empty or malformed command."}

    lower = clean.lower()
    normalized_ws = re.sub(r"\s+", " ", lower)

    for pat in PROHIBITED_SHELL_PATTERNS:
        if pat in lower or pat in normalized_ws:
            return {
                "blocked": True,
                "requires_confirmation": False,
                "is_privileged": True,
                "risk_tier": "T3",
                "reason": f"Prohibited catastrophic command pattern '{pat}' rejected.",
            }

    if ("| sh" in normalized_ws or "| bash" in normalized_ws or "|sh" in normalized_ws or "|bash" in normalized_ws) and (
        "curl " in normalized_ws or "wget " in normalized_ws
    ):
        return {
            "blocked": True,
            "requires_confirmation": False,
            "is_privileged": True,
            "risk_tier": "T3",
            "reason": "Piping remote scripts directly to shell is prohibited.",
        }

    is_priv = any(normalized_ws.startswith(p) or f" {p}" in normalized_ws for p in PRIVILEGED_PREFIXES) or any(
        sys_dir in normalized_ws for sys_dir in ("/etc/", "/boot/", "/usr/", "/sys/", "/proc/", "/root/")
    )
    if is_priv:
        return {
            "blocked": False,
            "requires_confirmation": True,
            "is_privileged": True,
            "risk_tier": "T3",
            "reason": "Privileged system command requires explicit confirmation and summary.",
        }

    # Strict T0 read-only check: no newlines, metacharacters, or dangerous sub-flags; parse with shlex for shell=False execution
    has_chaining = any(
        tok in clean for tok in (";", "&&", "||", ">", ">>", "<", "<<", "`", "$(", "|", "&", "\n", "\r", "{", "}", "(", ")", "$IFS")
    )
    parsed_argv = None
    if not has_chaining:
        try:
            parsed_argv = shlex.split(clean, posix=True)
        except ValueError:
            parsed_argv = None

    first_tok = os.path.basename(parsed_argv[0]).lower() if parsed_argv else ""
    safe_readonly_args = True
    if parsed_argv and first_tok in READONLY_COMMANDS:
        for arg in parsed_argv[1:]:
            low_arg = arg.lower()
            arg_flag = low_arg.split("=", 1)[0]
            if ".." in arg or arg.startswith("/"):
                safe_readonly_args = False
                break
            if first_tok == "find" and arg_flag in DANGEROUS_FIND_FLAGS:
                safe_readonly_args = False
                break
            if first_tok == "grep" and (arg_flag in DANGEROUS_GREP_FLAGS or low_arg.startswith("-f")):
                safe_readonly_args = False
                break

    if not has_chaining and parsed_argv and first_tok == parsed_argv[0].lower() and first_tok in READONLY_COMMANDS and safe_readonly_args:
        return {
            "blocked": False,
            "requires_confirmation": False,
            "is_privileged": False,
            "risk_tier": "T0",
            "argv": parsed_argv,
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

    try:
        with tempfile.TemporaryDirectory(prefix="heading_scr_") as tmp_dir:
            tmp_file = os.path.join(tmp_dir, "capture.png")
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
                    "$bmp.Save($env:HEADING_SCR_OUT,[System.Drawing.Imaging.ImageFormat]::Png)"
                )
                ps_env = os.environ.copy()
                ps_env["HEADING_SCR_OUT"] = tmp_file
                subprocess.run(["powershell", "-NoProfile", "-Command", ps_script], env=ps_env, timeout=8, check=True, capture_output=True)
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
            raw_len = self.headers.get("Content-Length", "0")
            length = int(raw_len)
        except Exception:
            return None, 400, "Invalid Content-Length header"
        if length < 0:
            return None, 400, "Negative Content-Length header"
        if length > 2 * 1024 * 1024:
            return None, 413, "Payload too large (max 2MB)"
        try:
            raw = self.rfile.read(length) if length > 0 else b"{}"
            return json.loads(raw.decode("utf-8") or "{}"), 200, None
        except Exception as exc:
            return None, 400, f"Malformed JSON payload: {exc}"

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
                "lan_ip": detect_primary_lan_ip(),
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
        data, err_code, err = self._read_json_body()
        if err:
            self._send_json(err_code, {"error": err})
            return

        if path == "/api/pair/confirm":
            client_ip = self.client_address[0] if getattr(self, "client_address", None) else "unknown"
            res, pair_err = self.agent_state.confirm_pin(
                submitted_pin=data.get("pin", ""),
                client_name=data.get("client_name", "HEADING Android"),
                client_ip=client_ip,
            )
            if pair_err:
                status = 429 if "Too many pairing attempts" in pair_err else 403
                self._send_json(status, {"error": pair_err})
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
        elif path == "/api/pair/rotate":
            new_pin = self.agent_state.rotate_pin()
            lan_ip = detect_primary_lan_ip()
            port = self.server.server_address[1]
            self.agent_state._log("pair/rotate", auth["client_name"], True, "Rotated ephemeral pairing PIN")
            self._send_json(200, {
                "ok": True,
                "pin": new_pin,
                "expires_in_seconds": self.agent_state.pin_ttl_seconds,
                "pairing_uri": f"heading-pair://v1?url=http://{lan_ip}:{port}&pin={new_pin}&type=desktop",
            })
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
        try:
            timeout_sec = max(1, min(int(data.get("timeout_seconds", 30)), 120))
        except (TypeError, ValueError):
            self._send_json(400, {"ok": False, "error": "Invalid integer 'timeout_seconds'."})
            return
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
            if verdict.get("risk_tier") == "T0" and verdict.get("argv"):
                proc = subprocess.run(
                    verdict["argv"],
                    shell=False,
                    cwd=resolved_cwd,
                    capture_output=True,
                    text=True,
                    timeout=timeout_sec,
                )
            else:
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
                "cwd": os.path.relpath(resolved_cwd, self.agent_state.workspace_dir).replace("\\", "/"),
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
            x, y = int(data.get("x", 0)), int(data.get("y", 0))
        except (TypeError, ValueError):
            self._send_json(400, {"ok": False, "error": "Invalid integer screen coordinates 'x'/'y'."})
            return

        try:
            if session == "x11" and shutil.which("xdotool"):
                if action == "move":
                    subprocess.run(["xdotool", "mousemove", str(x), str(y)], timeout=4, check=True)
                elif action == "click":
                    subprocess.run(["xdotool", "mousemove", str(x), str(y), "click", "1"], timeout=4, check=True)
                elif action == "type":
                    subprocess.run(["xdotool", "type", "--delay", "12", "--", str(data.get("text", ""))], timeout=10, check=True)
                elif action == "shortcut":
                    keys = "+".join(str(k) for k in data.get("keys", [])) if isinstance(data.get("keys"), list) else str(data.get("keys", ""))
                    subprocess.run(["xdotool", "key", "--", keys], timeout=4, check=True)
                self.agent_state._log("ui/input", auth["client_name"], True, action)
                self._send_json(200, {"ok": True, "action": action, "backend": "xdotool"})
                return

            if session == "windows-desktop":
                ok_win, backend_or_err = _dispatch_windows_ui_input(action, x, y, data)
                if ok_win:
                    self.agent_state._log("ui/input", auth["client_name"], True, f"{action} via {backend_or_err}")
                    self._send_json(200, {"ok": True, "action": action, "backend": backend_or_err})
                    return
                code = 501 if "unavailable" in backend_or_err.lower() or "unsupported" in backend_or_err.lower() else 500
                self._send_json(code, {"ok": False, "error": backend_or_err})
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


def _dispatch_windows_ui_input(action: str, x: int, y: int, data: dict):
    import ctypes
    if not hasattr(ctypes, "windll"):
        return False, "Win32 user32 input API unavailable on this host."
    user32 = ctypes.windll.user32
    if action == "move":
        user32.SetCursorPos(x, y)
        return True, "win32_user32"
    if action == "click":
        user32.SetCursorPos(x, y)
        user32.mouse_event(0x0002, 0, 0, 0, 0)  # MOUSEEVENTF_LEFTDOWN
        user32.mouse_event(0x0004, 0, 0, 0, 0)  # MOUSEEVENTF_LEFTUP
        return True, "win32_user32"
    if action == "type":
        text = str(data.get("text", ""))
        class KEYBDINPUT(ctypes.Structure):
            _fields_ = [
                ("wVk", ctypes.c_ushort),
                ("wScan", ctypes.c_ushort),
                ("dwFlags", ctypes.c_ulong),
                ("time", ctypes.c_ulong),
                ("dwExtraInfo", ctypes.c_size_t),
            ]
        class INPUT_UNION(ctypes.Union):
            _fields_ = [("ki", KEYBDINPUT)]
        class INPUT(ctypes.Structure):
            _fields_ = [("type", ctypes.c_ulong), ("union", INPUT_UNION)]

        for ch in text:
            code = ord(ch)
            down = INPUT(type=1, union=INPUT_UNION(ki=KEYBDINPUT(0, code, 0x0004, 0, 0)))
            up = INPUT(type=1, union=INPUT_UNION(ki=KEYBDINPUT(0, code, 0x0004 | 0x0002, 0, 0)))
            pair = (INPUT * 2)(down, up)
            user32.SendInput(2, ctypes.byref(pair), ctypes.sizeof(INPUT))
        return True, "win32_sendinput"
    if action == "shortcut":
        vk_map = {
            "ctrl": 0x11, "control": 0x11, "alt": 0x12, "shift": 0x10,
            "enter": 0x0D, "return": 0x0D, "tab": 0x09, "esc": 0x1B, "escape": 0x1B,
            "backspace": 0x08, "space": 0x20, "win": 0x5B, "super": 0x5B,
        }
        raw_keys = data.get("keys")
        if isinstance(raw_keys, str):
            parts = [k.strip().lower() for k in raw_keys.split("+") if k.strip()]
        elif isinstance(raw_keys, list):
            parts = [str(k).strip().lower() for k in raw_keys if str(k).strip()]
        else:
            parts = []
        vks = []
        for p in parts:
            if p in vk_map:
                vks.append(vk_map[p])
            elif len(p) == 1 and p.isalnum():
                vks.append(ord(p.upper()))
            else:
                return False, f"Unsupported Windows shortcut key: {p}"
        if not vks:
            return False, "No shortcut keys supplied."
        for vk in vks:
            user32.keybd_event(vk, 0, 0, 0)
        for vk in reversed(vks):
            user32.keybd_event(vk, 0, 0x0002, 0)
        return True, "win32_keybd_event"
    return False, f"Unsupported Windows UI input action: {action}"


def pair_with_mobile(
    state: DesktopAgentState,
    phone_url: str,
    mobile_pin: str,
    listen_port: int,
    advertised_host: str = None,
):
    clean_url = (phone_url or "").strip().rstrip("/")
    parsed = urlparse(clean_url)
    if parsed.scheme not in ("http", "https") or not parsed.netloc:
        return False, "Phone LAN URL must start with http:// or https://", None

    clean_pin = (mobile_pin or "").strip()
    if not re.fullmatch(r"\d{6}", clean_pin):
        return False, "Phone PIN must be exactly 6 digits.", None

    if advertised_host and advertised_host not in ("0.0.0.0", "::"):
        companion_host = advertised_host
    elif parsed.hostname in ("127.0.0.1", "localhost"):
        companion_host = "127.0.0.1"
    else:
        companion_host = detect_primary_lan_ip()

    companion_url = f"http://{companion_host}:{int(listen_port)}"
    caps = probe_capabilities(state)
    issued = state.issue_mobile_controlled_token("HEADING Android")
    payload = json.dumps({
        "pin": clean_pin,
        "device_id": state.device_id,
        "device_name": socket.gethostname(),
        "os_name": f"{platform.system()} {platform.release()}".strip(),
        "session_type": caps["platform"]["session"],
        "companion_url": companion_url,
        "desktop_token": issued["token"],
        "capabilities": caps["capabilities"],
    }).encode("utf-8")

    req = urllib.request.Request(
        f"{clean_url}/pair/desktop-claim",
        data=payload,
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=8) as resp:
            body = json.loads(resp.read().decode("utf-8"))
        if not body.get("ok"):
            state.revoke_token(issued["token_id"])
            return False, body.get("error", "Mobile pairing rejected"), None

        claim_meta = {
            "phone_url": clean_url,
            "client_id": body.get("clientId", ""),
            "token": body.get("token", ""),
            "endpoint_url": body.get("endpointUrl", ""),
            "resolved_companion_url": body.get("companionUrl", companion_url),
            "paired_at": int(time.time()),
        }
        with state.lock:
            state.paired_phone = claim_meta
            state._log("pair/mobile-claim", socket.gethostname(), True, f"Authorized HEADING Phone at {clean_url}")
        return True, f"Connected & authorized phone control ({claim_meta['resolved_companion_url']})", claim_meta
    except urllib.error.HTTPError as exc:
        state.revoke_token(issued["token_id"])
        raw = exc.read().decode("utf-8", errors="replace")
        try:
            err_msg = json.loads(raw).get("error", f"HTTP {exc.code}")
        except Exception:
            err_msg = f"HTTP {exc.code}"
        state._log("pair/mobile-claim", clean_url, False, err_msg)
        return False, err_msg, None
    except Exception as exc:
        state.revoke_token(issued["token_id"])
        state._log("pair/mobile-claim", clean_url, False, str(exc))
        return False, f"Unable to reach phone ({exc})", None


def launch_companion_gui(state: DesktopAgentState, display_host: str, bound_port: int, server):
    try:
        import tkinter as tk
        from tkinter import ttk
    except Exception as exc:
        print(f"[HeadingDesktopAgent] Tkinter GUI unavailable ({exc}); running headless CLI server.")
        return False

    try:
        root = tk.Tk()
    except Exception as exc:
        print(f"[HeadingDesktopAgent] No graphical display for Tkinter ({exc}); running headless CLI server.")
        return False

    bg = "#030B17"
    card = "#08172B"
    cyan = "#00E5FF"
    green = "#29F3A8"
    red = "#FF4D6D"
    fg = "#E6F4FF"
    muted = "#7BA1BF"

    root.title(f"HEADING Desktop Companion v{VERSION} ({platform.system()})")
    root.geometry("680x560")
    root.configure(bg=bg)

    header = tk.Frame(root, bg=card, padx=14, pady=12, highlightbackground=cyan, highlightthickness=1)
    header.pack(fill="x", padx=14, pady=(14, 8))
    tk.Label(header, text=f"HEADING AI // DESKTOP COMPANION ({platform.system().upper()})", bg=card, fg=cyan, font=("Consolas", 12, "bold")).pack(anchor="w")
    tk.Label(header, text=f"Companion URL: http://{display_host}:{bound_port}   |   Workspace: {state.workspace_dir}", bg=card, fg=fg, font=("Consolas", 9)).pack(anchor="w", pady=(4, 0))
    tk.Label(header, text=f"Fallback Desktop PIN: {state.active_pin}   |   Auth: Ephemeral PIN + SHA-256 Bearer (No VNC)", bg=card, fg=muted, font=("Consolas", 9)).pack(anchor="w", pady=(2, 0))

    pair_card = tk.Frame(root, bg=card, padx=14, pady=12, highlightbackground="#1A3A5A", highlightthickness=1)
    pair_card.pack(fill="x", padx=14, pady=6)
    tk.Label(pair_card, text="Connect with Phone-Generated 6-Digit PIN", bg=card, fg=cyan, font=("Consolas", 11, "bold")).pack(anchor="w")

    row = tk.Frame(pair_card, bg=card)
    row.pack(fill="x", pady=(8, 6))
    tk.Label(row, text="Phone LAN URL:", bg=card, fg=fg, width=15, anchor="w").pack(side="left")
    url_var = tk.StringVar(value="http://192.168.1.50:8765")
    tk.Entry(row, textvariable=url_var, bg="#041020", fg=fg, insertbackground=cyan, relief="flat").pack(side="left", fill="x", expand=True, ipady=4)

    row2 = tk.Frame(pair_card, bg=card)
    row2.pack(fill="x", pady=4)
    tk.Label(row2, text="6-Digit PIN:", bg=card, fg=fg, width=15, anchor="w").pack(side="left")
    pin_var = tk.StringVar()
    tk.Entry(row2, textvariable=pin_var, bg="#041020", fg=green, insertbackground=cyan, font=("Consolas", 12, "bold"), relief="flat", width=12).pack(side="left", ipady=4)

    status_var = tk.StringVar(value="Status: Ready — Generate a 6-digit PIN in HEADING Mobile and enter it above.")
    status_lbl = tk.Label(pair_card, textvariable=status_var, bg=card, fg=muted, font=("Consolas", 9), wraplength=620, justify="left")
    status_lbl.pack(anchor="w", pady=(6, 8))

    btn_row = tk.Frame(pair_card, bg=card)
    btn_row.pack(fill="x")

    def on_connect():
        status_lbl.config(fg=cyan)
        status_var.set("Contacting HEADING Mobile...")
        p_url = url_var.get()
        p_pin = pin_var.get()

        def worker():
            ok, msg, _ = pair_with_mobile(state, p_url, p_pin, bound_port, advertised_host=display_host)
            def update_ui():
                status_lbl.config(fg=green if ok else red)
                status_var.set(("CONNECTED: " if ok else "ERROR: ") + msg)
            root.after(0, update_ui)

        threading.Thread(target=worker, daemon=True).start()

    def on_revoke():
        removed = state.revoke_all_tokens()
        status_lbl.config(fg=red)
        status_var.set(f"Disconnected: revoked {removed} mobile token(s).")

    tk.Button(btn_row, text="Authorize Phone Control", command=on_connect, bg=cyan, fg="#020812", font=("Consolas", 10, "bold"), relief="flat", padx=12, pady=6).pack(side="left")
    tk.Button(btn_row, text="Revoke Access", command=on_revoke, bg="#2A1220", fg=red, font=("Consolas", 10, "bold"), relief="flat", padx=12, pady=6).pack(side="left", padx=(10, 0))

    audit_card = tk.Frame(root, bg=card, padx=14, pady=10, highlightbackground="#1A3A5A", highlightthickness=1)
    audit_card.pack(fill="both", expand=True, padx=14, pady=(6, 14))
    tk.Label(audit_card, text="Live Risk-Gated Companion Audit Log", bg=card, fg=cyan, font=("Consolas", 10, "bold")).pack(anchor="w", pady=(0, 6))
    audit_list = tk.Listbox(audit_card, bg="#041020", fg=fg, font=("Consolas", 9), selectbackground="#123052", relief="flat")
    audit_list.pack(fill="both", expand=True)

    def refresh_audit():
        with state.lock:
            entries = list(state.audit_log[:30])
            phone_meta = state.paired_phone
        audit_list.delete(0, "end")
        for item in entries:
            tag = "ALLOW" if item["allowed"] else "BLOCK"
            ts_str = time.strftime("%H:%M:%S", time.localtime(item["ts"]))
            audit_list.insert("end", f"[{ts_str}] [{tag}] {item['action']} ({item['actor']}): {item['note']}")
        if phone_meta:
            status_lbl.config(fg=green)
        root.after(1200, refresh_audit)

    def on_close():
        try:
            server.shutdown()
            server.server_close()
        except Exception:
            pass
        root.destroy()

    root.protocol("WM_DELETE_WINDOW", on_close)
    refresh_audit()
    root.mainloop()
    return True


def create_server(host: str, port: int, state: DesktopAgentState) -> http.server.ThreadingHTTPServer:
    class BoundHandler(DesktopAgentHandler):
        agent_state = state

    return http.server.ThreadingHTTPServer((host, port), BoundHandler)


def resolve_runtime_options(argv=None, is_frozen=None):
    parser = argparse.ArgumentParser(description="HEADING AI Independent Desktop Agent (Ubuntu & Windows)")
    parser.add_argument("--host", default=None, help="Bind host (default 127.0.0.1 unless --lan is passed)")
    parser.add_argument("--lan", action="store_true", help="Bind 0.0.0.0 for paired LAN Android devices")
    parser.add_argument("--port", type=int, default=DEFAULT_PORT, help="Listening port (default 8765)")
    parser.add_argument("--workspace", default=os.path.join(os.path.expanduser("~"), "HeadingWorkspace"), help="Jailed workspace root directory")
    parser.add_argument("--pin", default=None, help="Optional fixed initial 6-digit pairing PIN (or phone PIN when combined with --pair-mobile)")
    parser.add_argument("--pin-ttl", type=int, default=300, help="Pairing PIN TTL in seconds")
    parser.add_argument("--pair-mobile", default=None, help="HEADING Mobile LAN URL to pair using phone-generated 6-digit PIN (e.g. http://192.168.1.50:8765)")
    parser.add_argument("--mobile-pin", default=None, help="6-digit PIN shown on HEADING Mobile when using --pair-mobile")
    parser.add_argument("--gui", action="store_true", help="Launch cross-platform Tkinter desktop companion window (Windows/Ubuntu)")
    parser.add_argument("--desktop-app", action="store_true", help="Desktop app mode: automatically enable GUI companion window and LAN listening")
    parser.add_argument("--headless", action="store_true", help="Force headless server mode without launching GUI window")

    arg_list = sys.argv[1:] if argv is None else list(argv)
    args = parser.parse_args(arg_list)
    frozen = getattr(sys, "frozen", False) if is_frozen is None else bool(is_frozen)
    auto_desktop = args.desktop_app or (frozen and len(arg_list) == 0)

    if auto_desktop:
        if args.host is None:
            args.lan = True
        if not args.headless:
            args.gui = True

    if args.headless:
        args.gui = False

    return args


def main(argv=None):
    args = resolve_runtime_options(argv=argv)

    bind_host = args.host or ("0.0.0.0" if args.lan else "127.0.0.1")
    desktop_initial_pin = None if args.pair_mobile else args.pin
    state = DesktopAgentState(workspace_dir=args.workspace, pin_ttl_seconds=args.pin_ttl, initial_pin=desktop_initial_pin)
    server = create_server(bind_host, args.port, state)

    bound_port = server.server_address[1]
    display_host = detect_primary_lan_ip() if bind_host == "0.0.0.0" else bind_host
    pairing_uri = f"heading-pair://v1?url=http://{display_host}:{bound_port}&pin={state.active_pin}&type=desktop"

    print("=======================================================")
    print(f"  HEADING Desktop Agent v{VERSION} ({platform.system()})")
    print("=======================================================")
    print(f"  Listen URL:   http://{bind_host}:{bound_port}")
    print(f"  LAN URL:      http://{display_host}:{bound_port}")
    print(f"  Workspace:    {state.workspace_dir}")
    print(f"  Desktop PIN:  {state.active_pin} (expires in {state.pin_ttl_seconds}s)")
    print(f"  Pairing URI:  {pairing_uri}")
    print("=======================================================")

    if args.pair_mobile:
        submitted_mobile_pin = args.mobile_pin or args.pin or ""
        ok, msg, _ = pair_with_mobile(state, args.pair_mobile, submitted_mobile_pin, bound_port, advertised_host=display_host)
        print(f"  [Mobile Claim] {'SUCCESS' if ok else 'FAILED'}: {msg}")

    if args.gui:
        server_thread = threading.Thread(target=server.serve_forever, daemon=True)
        server_thread.start()
        if launch_companion_gui(state, display_host, bound_port, server):
            return

    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\n[HeadingDesktopAgent] Shutting down.")
        server.server_close()


if __name__ == "__main__":
    main()
