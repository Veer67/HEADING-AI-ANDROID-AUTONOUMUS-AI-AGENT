@echo off
setlocal
title HEADING Desktop Companion (Windows)
cd /d "%~dp0"

if not exist "%USERPROFILE%\HeadingWorkspace" (
    mkdir "%USERPROFILE%\HeadingWorkspace"
)

if exist "%~dp0HEADINGDesktopCompanion.exe" (
    echo Launching HEADINGDesktopCompanion.exe...
    start "" "%~dp0HEADINGDesktopCompanion.exe"
    exit /b 0
)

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
    echo [HEADING] HEADINGDesktopCompanion.exe is not built yet and Python 3 was not found in PATH.
    echo Install Python 3.10+ from https://www.python.org/downloads/ (check "Add Python to PATH"),
    echo then double-click Build_HEADING_EXE.bat to create HEADINGDesktopCompanion.exe.
    pause
    exit /b 1
)

echo Launching HEADING Desktop Companion (Windows LAN + GUI mode)...
if exist "%~dp0HEADINGDesktopCompanion.pyz" (
    %PY_CMD% "%~dp0HEADINGDesktopCompanion.pyz" --desktop-app --workspace "%USERPROFILE%\HeadingWorkspace"
) else (
    %PY_CMD% "%~dp0heading_desktop_agent.py" --desktop-app --workspace "%USERPROFILE%\HeadingWorkspace"
)

if %ERRORLEVEL% NEQ 0 (
    echo.
    echo [HEADING] Companion exited with error code %ERRORLEVEL%.
    pause
)
endlocal
