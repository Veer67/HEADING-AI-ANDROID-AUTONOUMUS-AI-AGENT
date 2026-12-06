#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DIST_BIN="$SCRIPT_DIR/HEADINGDesktopCompanion-bin"
APPS_DIR="$HOME/.local/share/applications"

if ! command -v python3 >/dev/null 2>&1; then
    echo "[HEADING] python3 is required." >&2
    exit 1
fi

echo "[1/3] Checking Python Tkinter & optional GUI tools..."
if ! python3 -c "import tkinter" >/dev/null 2>&1; then
    echo "[WARNING] python3-tk is not installed. Install for GUI window:"
    echo "          sudo apt-get update && sudo apt-get install -y python3-tk xdotool scrot"
fi

echo "[2/3] Building standalone Linux ELF binary via PyInstaller..."
BUILD_VENV="$SCRIPT_DIR/.venv-build"
if ! python3 -m PyInstaller --version >/dev/null 2>&1; then
    if [ ! -x "$BUILD_VENV/bin/python" ]; then
        python3 -m venv "$BUILD_VENV"
    fi
    "$BUILD_VENV/bin/pip" install --upgrade pip pyinstaller
    PYI_PYTHON="$BUILD_VENV/bin/python"
else
    PYI_PYTHON="python3"
fi

"$PYI_PYTHON" -m PyInstaller \
    --noconfirm \
    --clean \
    --onefile \
    --name HEADINGDesktopCompanion-bin \
    --distpath "$SCRIPT_DIR" \
    --workpath "/tmp/heading_pyi_linux_work" \
    --specpath "/tmp/heading_pyi_linux_spec" \
    "$SCRIPT_DIR/heading_desktop_agent.py"

chmod +x "$DIST_BIN" "$SCRIPT_DIR/launch_heading_linux.sh"

echo "[3/3] Installing Ubuntu desktop entry..."
mkdir -p "$APPS_DIR"
sed "s|__EXEC_PATH__|$DIST_BIN|g" "$SCRIPT_DIR/HEADING-Desktop.desktop" > "$APPS_DIR/heading-desktop.desktop"
chmod +x "$APPS_DIR/heading-desktop.desktop"

echo ""
echo "Built standalone Linux binary: $DIST_BIN"
echo "Desktop launcher installed:    $APPS_DIR/heading-desktop.desktop"
