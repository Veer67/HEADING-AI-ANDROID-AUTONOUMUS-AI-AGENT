@echo off
setlocal
title Build HEADINGDesktopCompanion.exe (Windows)
cd /d "%~dp0"

set "PY_CMD="
where py >nul 2>&1
if %ERRORLEVEL%==0 (
    set "PY_CMD=py -3"
) else (
    where python >nul 2>&1
    if %ERRORLEVEL%==0 (
        set "PY_CMD=python"
    )
)

if "%PY_CMD%"=="" (
    echo [HEADING] Python 3.10+ is required on Windows to build HEADINGDesktopCompanion.exe.
    echo Download Python from https://www.python.org/downloads/ and check "Add Python to PATH".
    pause
    exit /b 1
)

echo [1/3] Checking PyInstaller...
%PY_CMD% -m PyInstaller --version >nul 2>&1
if %ERRORLEVEL% NEQ 0 (
    echo Installing PyInstaller...
    %PY_CMD% -m pip install --upgrade pyinstaller
    if %ERRORLEVEL% NEQ 0 (
        echo [ERROR] Failed to install PyInstaller.
        pause
        exit /b 1
    )
)

echo [2/3] Compiling standalone HEADINGDesktopCompanion.exe...
%PY_CMD% -m PyInstaller ^
    --noconfirm ^
    --clean ^
    --onefile ^
    --windowed ^
    --name HEADINGDesktopCompanion ^
    --distpath "%~dp0" ^
    --workpath "%TEMP%\heading_pyi_work" ^
    --specpath "%TEMP%\heading_pyi_spec" ^
    "%~dp0heading_desktop_agent.py"

if %ERRORLEVEL% NEQ 0 (
    echo [ERROR] Build failed.
    pause
    exit /b 1
)

echo [3/3] Success! Standalone Windows executable ready at:
echo       %~dp0HEADINGDesktopCompanion.exe
echo.
echo Double-click HEADINGDesktopCompanion.exe to start the HEADING Windows Companion.
pause
endlocal
