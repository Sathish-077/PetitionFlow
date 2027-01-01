@echo off
cd /d "%~dp0"
set /p DB_PASSWORD=PostgreSQL password type pannunga: 
set "JWT_SECRET=local-dev-%RANDOM%%RANDOM%%RANDOM%-petitionflow-secret-key"
set "DEMO_PASSWORD=demo12345"
if not exist ai-service\.venv python -m venv ai-service\.venv
start "AI service" cmd /k "cd ai-service && .venv\Scripts\python -m pip install -q -r requirements.txt && .venv\Scripts\python -m uvicorn main:app --port 8000"
start "Backend" cmd /k "cd backend && mvn spring-boot:run"
start "Frontend" cmd /k "cd frontend && npm install && npm run dev"
echo Backend ready aana apram (Started App) browser refresh pannunga.
timeout /t 30
start http://localhost:5173
