# Deployment & Runbook Guide

## 1. Local Development & Verification Setup (Windows / Linux / macOS)

### Prerequisites
- Java 21+ (OpenJDK 21 or 25) and Apache Maven 3.9+
- Node.js 20+ (Express Gateway)
- Python 3.11+ (`pip install -r ml/requirements.txt`)
- MySQL 8.0+ (optional locally — Spring Boot uses H2 MySQL-compatibility mode for `dev` and `test` profiles automatically)

### Start Services Locally
1. **Train / Start Python ML Microservice (`:8000`)**:
   ```bash
   cd ml
   python train_models.py
   uvicorn app:app --host 127.0.0.1 --port 8000
   ```
2. **Start Spring Boot Backend (`:8080`)**:
   ```bash
   cd backend
   mvn spring-boot:run -Dspring-boot.run.profiles=dev
   ```
3. **Start Node Express Gateway & Static Frontend (`:3000`)**:
   ```bash
   npm install
   node server/server.js
   ```
4. Access the platform at `http://localhost:3000` (Login portal: `http://localhost:3000/login`).

## 2. Production Docker Compose Deployment

1. Copy environment variables template and configure cryptographic secrets & database passwords:
   ```bash
   cp .env.example .env
   ```
2. Build and launch all 4 containers (`mysql`, `ml`, `backend`, `gateway`):
   ```bash
   docker compose up --build -d
   ```
3. Verify health checks:
   - Gateway UI & API Proxy: `http://localhost:3000/api/health`
   - FastAPI ML Health: `http://localhost:8000/health`
   - Spring Boot Actuator: `http://localhost:8080/actuator/health`

## 3. Seeded Demo Accounts (H2 `dev`/`test` profiles)
- **ADMIN**: `admin@hospital.com` / `Admin@123456`
- **HOSPITAL_MANAGER**: `manager@hospital.com` / `Manager@123456`
- **HYGIENE_SUPERVISOR**: `supervisor@hospital.com` / `Supervisor@123456`
- **CLEANING_STAFF**: `cleaner@hospital.com` / `Cleaner@123456`
- **MAINTENANCE_STAFF**: `maintenance@hospital.com` / `Maint@123456`
- **STORE_MANAGER**: `store@hospital.com` / `Store@123456`
- **AUDITOR**: `auditor@hospital.com` / `Auditor@123456`
