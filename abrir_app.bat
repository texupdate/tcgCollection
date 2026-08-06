@echo off
setlocal
cd /d "%~dp0"

set "PYTHON_CMD=python"
if exist "venv\Scripts\python.exe" set "PYTHON_CMD=venv\Scripts\python.exe"
if exist ".venv\Scripts\python.exe" set "PYTHON_CMD=.venv\Scripts\python.exe"

set "FLASK_HOST=127.0.0.1"
set "FLASK_PORT=5000"
set "APP_URL=http://%FLASK_HOST%:%FLASK_PORT%"

echo Iniciando TCG Collection em %APP_URL% ...
start "" %APP_URL%
"%PYTHON_CMD%" app.py

if errorlevel 1 (
	echo.
	echo Falha ao iniciar app.py. Verifique Python/venv e dependencias.
	pause
)
