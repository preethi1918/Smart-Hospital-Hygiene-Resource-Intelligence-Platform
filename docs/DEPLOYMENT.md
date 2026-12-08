# Production Deployment & Cloud Architecture Guide

## 1. Production Architecture Overview

The platform runs as a 4-tier Dockerized distributed system:

```text
Browser Client (HTTPS / WSS)
  │
  ▼
Express Gateway + Static Frontend (`server/server.js`, Port: `$PORT` / `3000`)
  ├── GET `/health`, `/gateway-health`     -> Container liveness probe
  ├── WS  `/`                              -> Real-time Hospital Telemetry WebSocket stream
  └── Proxy `/api/*` (`BACKEND_URL`) ──────┐
                                           ▼
Spring Boot 3.3.5 Core API (`backend/`, Java 21, Port: `$PORT` / `8080`)
  ├── Profile: `prod` (`application-prod.properties`)
  ├── JPA Hibernate (`DDL_AUTO=update` or `validate`)
  ├── Health: `/api/health`, `/actuator/health`
  ├── Connects to MySQL 8.0+ (`DB_URL` / `SPRING_DATASOURCE_URL`)
  └── Calls FastAPI ML Engine (`ML_SERVICE_URL`) ──┐
                                                   ▼
Python FastAPI ML Service (`ml/`, Port: `$PORT` / `8000`)
  └── 6 pre-trained Scikit-learn `.joblib` models (`ml/models/`)
      + `/health`, `/metrics`, `/retrain`, `/predict/comprehensive`
```

---

## 2. Environment Variables Reference

| Variable | Component | Description | Safe Production Value |
| :--- | :--- | :--- | :--- |
| `SPRING_PROFILES_ACTIVE` | Backend | Spring runtime profile | `prod` |
| `PORT` | Gateway / Backend / ML | Dynamic HTTP port injected by PaaS | `3000` / `8080` / `8000` |
| `DB_URL` / `SPRING_DATASOURCE_URL` | Backend | JDBC MySQL 8 connection string | `jdbc:mysql://<host>:<port>/<db>?useSSL=true&serverTimezone=UTC` |
| `DB_USER` / `SPRING_DATASOURCE_USERNAME` | Backend | MySQL username | Set in provider secrets |
| `DB_PASSWORD` / `SPRING_DATASOURCE_PASSWORD` | Backend | MySQL password | Set in provider secrets |
| `DDL_AUTO` | Backend (`prod`) | Hibernate DDL mode (`update` initial boot, then `validate`) | `update` |
| `DB_POOL_MAX` / `DB_POOL_MIN` | Backend (`prod`) | HikariCP pool bounds (safe for constrained free-tier DBs) | `10` / `2` |
| `JWT_SECRET` | Backend | >= 64-byte cryptographic signing key | Generate random 64+ hex chars |
| `JWT_EXPIRATION_MS` | Backend | JWT access token expiry | `86400000` |
| `CORS_ALLOWED_ORIGINS` | Backend (`prod`) | Allowed frontend gateway origin(s) | `https://<gateway-domain>` (defaults to `*`) |
| `ML_SERVICE_URL` | Backend | Base URL of deployed FastAPI ML service | `https://<ml-domain>` or `http://ml:8000` |
| `BACKEND_URL` | Gateway | Base URL of deployed Spring Boot API | `https://<backend-domain>` or `http://backend:8080` |
| `CORS_ORIGINS` | ML | Allowed CORS origins on FastAPI | `*` or backend origin |

> Never commit `.env` files, database passwords, or JWT secrets to Git. Copy `.env.example` locally only.

---

## 3. Cloud Provider Evaluation (Free Tier vs. Paid)

### Option A: Hybrid Free Tier (Zero-Cost Proof of Concept)
- **Database**: **TiDB Cloud Starter** (MySQL 8.0 wire-compatible, 5 GiB free storage, 50M RUs/month, no credit card; note distributed MySQL semantics for FK enforcement/procs, so Hibernate `DDL_AUTO=update` initializes cleanly) OR **Filess.io** (10 MB / 5 connections — suitable only for micro demos, set `DB_POOL_MAX=3`).
  *(Note: Aiven retired its free MySQL tier in late 2026; Render has no free MySQL tier.)*
- **Compute Services (Gateway + Spring Boot + FastAPI ML)**:
  - **Render Free Web Services** (Docker runtime for all 3 containers): 512 MB RAM / 0.1 CPU each, 750 free hours/month total workspace compute, **sleeps after 15 minutes of inactivity** (30–60s cold start). *Note:* Spring Boot requires `-XX:MaxRAMPercentage=75.0` (configured in `backend/Dockerfile`) to fit within 512 MB RAM reliably.
  - **Vercel Hobby** (already connected via Workspace MCP): Supports Node Gateway + Python ML as serverless/container functions with Services, and has **no free MySQL** (Marketplace MySQL is AWS Aurora, paid) plus **scale-to-zero after 5m** (which interrupts the persistent in-memory WebSocket simulation tick state and introduces JVM cold starts on Spring Boot). Best used if hosting only the frontend gateway + serverless APIs backed by an always-on external backend/DB.

### Option B: Recommended Production Deployment (~$5–$20/month)
- **Railway (Hobby $5/mo base credit + metered usage)**: Supports `Dockerfile` builds for Express Gateway, Spring Boot Backend (with >=1 GB RAM), FastAPI ML Service, and native managed **MySQL 8.0** with persistent volumes and internal private networking without sleeping. *(Trial includes $5 one-time credit up to 30 days, up to 1 GB RAM per service).*
- **Oracle Cloud Always Free** (if eligible / credit card verification): Always Free VM + MySQL HeatWave (50 GB) for full always-on Docker Compose without sleeping.

---

## 4. Database Initialization & MySQL 8.0 Migrations

1. On a **fresh database**, `schema.sql` already includes all 28 base & enterprise tables cleanly, or Hibernate with `DDL_AUTO=update` + `DataInitializer` bootstraps schema & seeded roles/accounts automatically (`admin@hospital.com` / `Admin@123456` for initial staging verification — rotate credentials before clinical rollout!).
2. On an **existing V1 MySQL database**, apply migrations cleanly in order:
   - `database/migrations/V2__enterprise_modules_expansion.sql`
   - `database/migrations/V3__production_mysql8_alignment.sql`

---

## 5. Production Docker Compose (Single-Host / VM)

1. Configure secrets from template:
   ```bash
   cp .env.example .env
   ```
   Set strong values for `DB_PASSWORD`, `MYSQL_ROOT_PASSWORD`, and a 64+ character `JWT_SECRET`.
2. Build and launch all 4 services:
   ```bash
   docker compose up --build -d
   ```
3. Verify live service health checks:
   - Gateway Liveness: `GET /health` -> `{"status":"UP"}`
   - FastAPI ML: `GET http://localhost:8000/health` -> `6` Scikit-learn models loaded
   - Spring Boot Actuator: `GET http://localhost:8080/actuator/health` -> `{"status":"UP"}`
   - End-to-End Proxy Health: `GET http://localhost:3000/api/health` -> `{"status":"UP"}`

---

## 6. Local Development & Full Verification

1. Train/start FastAPI ML on `:8000`:
   ```bash
   cd ml && python train_models.py && uvicorn app:app --host 127.0.0.1 --port 8000
   ```
2. Start Spring Boot (`dev` profile with persistent H2 MySQL-mode DB) on `:8080`:
   ```bash
   mvn -f backend/pom.xml spring-boot:run -Dspring-boot.run.profiles=dev
   ```
3. Start Express Gateway & Static Frontend on `:3000`:
   ```bash
   npm start
   ```
4. Seeded verification roles (`DataInitializer`): `ADMIN` (`admin@hospital.com`), `HOSPITAL_MANAGER` (`manager@hospital.com`), `HYGIENE_SUPERVISOR` (`supervisor@hospital.com`), `CLEANING_STAFF` (`cleaner@hospital.com`), `MAINTENANCE_STAFF` (`maintenance@hospital.com`), `STORE_MANAGER` (`store@hospital.com`), `AUDITOR` (`auditor@hospital.com`).
