# HEADING AI — Desktop Companion (Windows & Ubuntu Linux)

`heading_desktop_agent.py` runs natively on **Windows 10/11** and **Ubuntu / Debian Linux** using only the Python 3 standard library for its core daemon, workspace jail, mobile-PIN claim handshake, app discovery, and risk-gated desktop input/MCP server.

---

## 1. Android APK (Phone App)

- Built via Gradle: `gradle :app:assembleDebug` -> `app/build/outputs/apk/debug/app-debug.apk`
- In Google AI Studio, use **Settings -> Generate APK / Export Project ZIP** to download the installable APK and companion `desktop_agent/` folder to your PC.

---

## 2. Windows 10 / 11 (`.exe` & Instant Launcher)

### Option A — Instant Launch (No Build Needed)
1. Install Python 3.10+ on Windows (enable **"Add Python to PATH"**).
2. Double-click **`desktop_agent\Launch_HEADING_Windows.bat`**.
   It creates `%USERPROFILE%\HeadingWorkspace` and opens the **HEADING Desktop Companion** GUI listening on your Wi-Fi LAN.

### Option B — Build Standalone `HEADINGDesktopCompanion.exe`
> **Note:** PyInstaller builds `.exe` executables natively on Windows (a Linux build container cannot compile native Windows PE `.exe` binaries without Windows/Wine).

Double-click **`desktop_agent\build_windows_exe.bat`** on your Windows PC. It installs PyInstaller if needed and outputs a standalone GUI executable at:
- `desktop_agent\dist\HEADINGDesktopCompanion.exe`

---

## 3. Ubuntu / Debian Linux (`HEADING Desktop App`)

### Option A — Instant Launch
```bash
sudo apt-get update && sudo apt-get install -y python3-tk xdotool scrot
bash desktop_agent/launch_heading_linux.sh
```

### Option B — Build Standalone Linux App & Desktop Menu Entry
```bash
bash desktop_agent/build_linux_app.sh
```
This outputs a standalone executable at `desktop_agent/dist/HEADINGDesktopCompanion` and installs an application launcher at `~/.local/share/applications/heading-desktop.desktop`.

---

## 4. Pairing with HEADING Mobile (6-Digit Phone PIN)

1. Connect your Android phone and Windows/Ubuntu PC to the **same Wi-Fi network**.
2. On your Android phone, open **HEADING -> Control Hub -> Desktop Pair** (or **MCP & Desktops**).
3. Tap **Generate 6-Digit Phone PIN & Listen** — note the **Phone LAN URL** (e.g. `http://192.168.1.50:8765`) and **6-digit PIN**.
4. In the **HEADING Desktop Companion** window on Windows or Ubuntu:
   - Enter the **Phone LAN URL** and **6-Digit PIN**.
   - Click **Authorize Phone Control**.
5. Or pair from terminal:
   ```bash
   python3 desktop_agent/heading_desktop_agent.py --lan --pair-mobile http://192.168.1.50:8765 --mobile-pin 123456
   ```

---

## Security Boundaries
- **Loopback CLI default**: Raw CLI binds `127.0.0.1` unless `--lan`, `--host`, `--desktop-app`, or a double-clicked packaged binary is used.
- **No VNC / No Remote Desktop streaming**: Zero frame streaming; all actions go through audited tool APIs.
- **Workspace jail**: All `/api/files/*` and MCP file tools are confined inside `--workspace` via `os.path.realpath` checks.
- **Verified writes**: `/api/files/write` computes SHA-256 before writing and reads back from disk to verify integrity.
- **T2 Confirmation Gates**: `/api/ui/input` (`click`/`type`/`shortcut`), privileged terminal commands, and `/api/browser/submit` reject execution without explicit confirmation flags.

## Running Unit Tests
```bash
python3 -m unittest discover -s desktop_agent/tests -v
```
