@echo off
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\demo.ps1" start
set "demo_exit=%errorlevel%"
if not "%demo_exit%"=="0" echo Demo command failed. See the .run logs.
pause
exit /b %demo_exit%
