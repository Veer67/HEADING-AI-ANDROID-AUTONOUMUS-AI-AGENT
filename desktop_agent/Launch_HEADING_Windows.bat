@echo off
setlocal
title HEADING Desktop Companion (Windows)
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
    echo [HEADING] Python 3 was not found in PATH.
    echo Install Python 3.10+ from https://www.python.org/downloads/ (check "Add Python to PATH").
    pause
    exit /b 1
)

if not exist "%USERPROFILE%\HeadingWorkspace" (
    mkdir "%USERPROFILE%\HeadingWorkspace"
)

echo Launching HEADING Desktop Companion (Windows LAN + GUI mode)...
%PY_CMD% "%~dp0heading_desktop_agent.py" --desktop-app --workspace "%USERPROFILE%\HeadingWorkspace"
if %ERRORLEVEL% NEQ 0 (
    echo.
    echo [HEADING] Companion exited with error code %ERRORLEVEL%.
    pause
)
endlocal
