#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
WORKSPACE_DIR="${HEADING_WORKSPACE:-$HOME/HeadingWorkspace}"

mkdir -p "$WORKSPACE_DIR"

if [ -x "$SCRIPT_DIR/HEADINGDesktopCompanion-bin" ]; then
    exec "$SCRIPT_DIR/HEADINGDesktopCompanion-bin" --desktop-app --workspace "$WORKSPACE_DIR" "$@"
fi

if ! command -v python3 >/dev/null 2>&1; then
    echo "[HEADING] python3 is required. Install with: sudo apt-get install -y python3 python3-tk" >&2
    exit 1
fi

if ! python3 -c "import tkinter" >/dev/null 2>&1; then
    echo "[HEADING] python3-tk not found; launching headless LAN agent."
    echo "[HEADING] For GUI window on Ubuntu/Debian run: sudo apt-get install -y python3-tk xdotool scrot"
    exec "$SCRIPT_DIR/HEADINGDesktopCompanion" --lan --workspace "$WORKSPACE_DIR" "$@"
fi

exec "$SCRIPT_DIR/HEADINGDesktopCompanion" --desktop-app --workspace "$WORKSPACE_DIR" "$@"
