@echo off
setlocal
cd /d "%~dp0"

set "PYTHON_CMD=python"
if exist "venv\Scripts\python.exe" set "PYTHON_CMD=venv\Scripts\python.exe"
if exist ".venv\Scripts\python.exe" set "PYTHON_CMD=.venv\Scripts\python.exe"

echo Iniciando apenas Flask em http://127.0.0.1:5000 ...
"%PYTHON_CMD%" app.py

if errorlevel 1 (
    echo.
    echo Falha ao iniciar app.py. Verifique Python/venv e dependencias.
    pause
)
