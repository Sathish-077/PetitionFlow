# PetitionFlow

Also included: status history, reassignment requests, per-petition deadlines, corrected document details, reports, audit log.
Not included: Tailwind, backend and frontend tests.

## Quick start (Windows)
PostgreSQL with a `petitionflow` database, then double-click `start.bat`.
API docs: http://localhost:8080/swagger-ui.html

# PetitionFlow (phase 2)

Needs Java 21, Maven, Node 20+, Docker Desktop, Python 3.11+, Tesseract OCR (add to PATH).

## Run (Windows PowerShell, from the PetitionFlow folder)
1. `copy .env.example .env`, edit the password, then `docker compose up -d`
2. Backend:
       cd backend
       $env:DB_PASSWORD="<same password as .env>"
       $env:JWT_SECRET="<any random text, 32+ characters>"
       $env:DEMO_PASSWORD="<password for demo accounts, 8+ characters>"
       mvn spring-boot:run
3. Frontend (new terminal): `cd frontend; npm install; npm run dev`, open http://localhost:5173

Demo logins: admin@demo.test, officer1..3@demo.test, citizen@demo.test (password = DEMO_PASSWORD).
Demo tracking: PF-DEMO-1, phone 0000000000.

## AI service (new terminal, start before uploading)
    cd ai-service
    python -m venv .venv
    .venv\Scripts\activate
    pip install -r requirements.txt
    uvicorn main:app --port 8000

## Done
Login, submission, assignment, status workflow, history API, public tracking, document upload/download,
OCR (images) and text extraction (digital PDFs), category suggestion, summary, duplicate check, status chart.
The AI is lightweight TF-IDF and pattern matching, English only. Scanned PDFs are not OCRed.

Phase 3: in-app notifications, hourly overdue alerts, add officer, workload, Tamil for main screens.

## Not yet built
reassignment, configurable deadlines in the UI,
full analytics and reports, audit logs, editing extracted data, Tamil UI, Tailwind/multi-page design,
Swagger, automated tests, Dockerfiles for the services.

## Docker (optional)
Copy .env.example to .env, edit it, then `docker compose up --build` and open http://localhost:3000

## AI tests
`cd ai-service`, then `.venv\Scripts\python -m pip install pytest` and `.venv\Scripts\python -m pytest`
