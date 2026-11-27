# HEADING AI — Independent Desktop Agent (Ubuntu & Windows)

`heading_desktop_agent.py` runs natively on **Ubuntu Linux** and **Windows** using only the Python 3 standard library for its core daemon, workspace jail, PIN pairing, app discovery, and MCP server.

Android UI rendering remains strictly inside the Android app (`WebViewAssetLoader`). This agent is an external paired companion over loopback (`127.0.0.1`) or your local LAN (`--lan`).

## Quick Start

### Ubuntu / Debian Linux
```bash
python3 desktop_agent/heading_desktop_agent.py --lan --workspace ~/HeadingWorkspace
```
Optional GUI / Browser tooling:
```bash
sudo apt-get install -y xdotool scrot # or grim for Wayland
pip install playwright && playwright install chromium
```

### Windows 10 / 11 (PowerShell)
```powershell
python desktop_agent\heading_desktop_agent.py --lan --workspace "$env:USERPROFILE\HeadingWorkspace"
```
Optional browser automation:
```powershell
pip install playwright
playwright install chromium
```

## Pairing Flow with HEADING Android
1. Start the agent with `--lan` — it prints an ephemeral **6-digit PIN** (valid 5 minutes by default).
2. Open HEADING Android -> **Control Hub -> MCP & Desktops**.
3. Enter `http://<your-pc-lan-ip>:8765` and the 6-digit PIN, then tap **PAIR DESKTOP COMPANION**.
4. The agent consumes the single-use PIN, issues a cryptographic Bearer token, and stores only its **SHA-256 hash** in memory.

## Security Boundaries
- **Loopback default**: Binds `127.0.0.1` unless `--lan` or `--host` is explicitly supplied.
- **No path traversal**: All `/api/files/*` and MCP file operations are jailed inside `--workspace` using `os.path.realpath` checks.
- **Verified writes**: `/api/files/write` computes SHA-256 before writing and reads back from disk to verify integrity.
- **Honest capabilities**: Never returns fake SVGs or simulated success on headless hosts.
- **T2 Confirmation Gates**: `/api/ui/input` (`click`/`type`/`shortcut`) and `/api/browser/submit` reject execution unless explicit user confirmation flags are provided.

## Running Unit Tests
```bash
python3 -m unittest discover -s desktop_agent/tests -v
```
