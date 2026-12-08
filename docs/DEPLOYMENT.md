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
| `BACKEND_TIMEOUT_MS` | Gateway | Proxy timeout allowing Render Free cold starts | `65000` |
| `CORS_ORIGINS` | ML | Allowed CORS origins on FastAPI | `*` or backend origin |

> Never commit `.env` files, database passwords, or JWT secrets to Git. Copy `.env.example` locally only.

---

## 3. Cloud Provider Evaluation & Option 1 (Render + TiDB Cloud) Guide

### Option 1 (Recommended Free Tier): Render Free Web Services + TiDB Cloud Starter
A pre-configured [`render.yaml`](../render.yaml) Blueprint deploys all three Docker services automatically on `plan: free` and wires public `RENDER_EXTERNAL_URL` endpoints cleanly (Render Free web services cannot receive inbound private network traffic).

1. **Provision Database — TiDB Cloud Starter (MySQL 8.0 wire-compatible, 5 GiB free, no credit card)**:
   - Create a free **Starter** cluster in [TiDB Cloud](https://tidbcloud.com/).
   - Retrieve your cluster host, port (`4000`), username (`<prefix>.root`), and password.
   - Format your JDBC `DB_URL`:
     ```text
     jdbc:mysql://<tidb-host>:4000/smart_hospital_db?createDatabaseIfNotExist=true&useSSL=true&requireSSL=true&sslMode=VERIFY_IDENTITY&serverTimezone=UTC
     ```
2. **Deploy Containers — Render Blueprint (`render.yaml`)**:
   - In Render Dashboard, choose **New -> Blueprint** and select `preethi1918/Smart-Hospital-Hygiene-Resource-Intelligence-Platform` (`main` branch).
   - Render detects `smart-hospital-ml`, `smart-hospital-backend`, and `smart-hospital-gateway`, auto-generates `JWT_SECRET`, and prompts for `DB_URL`, `DB_USER`, and `DB_PASSWORD` (`sync: false`).
   - Once all 3 services are green, optionally lock `CORS_ALLOWED_ORIGINS` on `smart-hospital-backend` to `https://<your-gateway>.onrender.com`.
   - *Free-tier constraints*: Render Free services sleep after **15 minutes** of inactivity (~30–60s cold start wake-up) and provide **512 MB RAM** (`backend/Dockerfile` sets `MaxRAMPercentage=60.0` and `MaxMetaspaceSize=128m`; `server/server.js` sets `BACKEND_TIMEOUT_MS=65000` and `PredictionService` allows 55s for sleeping ML wake-ups).

*(Note: Aiven retired its free MySQL tier in late 2026; Render has no native free MySQL tier. **Filess.io** provides a 10 MB / 5 connection MySQL free alternative if `DB_POOL_MAX=3` is set.)*

### Option 2 & 3 Alternatives
- **Vercel Hobby Services (`$0/mo` + External Free MySQL)**: Uses `vercel.json` container Functions, scales to zero after 5m idle (interrupts persistent in-memory WebSocket simulation ticks + adds JVM cold starts), and has no free Marketplace MySQL.
- **Railway Hobby (`$5/mo` + usage, `$5` 30-day trial) / Oracle Cloud Always Free**: Native always-on containers + persistent MySQL volumes without sleeping.

---

## 4. Database Initialization & MySQL 8.0 Migrations

1. On a **fresh database**, Hibernate (`DDL_AUTO=update`) + `DataInitializer` automatically initializes schema, roles, facility hierarchy, and verification accounts (`admin@hospital.com` / `Admin@123456` — rotate credentials before clinical rollout!).
2. On an **existing V1 MySQL database** (or native MySQL DBA setup), run `database/schema.sql`, or apply migrations cleanly in order:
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
