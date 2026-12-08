# REST API Documentation — Smart Hospital Hygiene & Resource Intelligence Platform

All API endpoints wrap payloads inside `ApiResponse<T>`:
```json
{
  "timestamp": "2026-12-08T12:00:00",
  "status": 200,
  "success": true,
  "message": "...",
  "data": { ... }
}
```
Authentication uses JWT Bearer tokens (`Authorization: Bearer <token>`) issued via `POST /api/auth/login`.
Default Express gateway (`http://127.0.0.1:3000`) proxies `/api/*` calls seamlessly to Spring Boot (`http://127.0.0.1:8080`).

## Authentication & RBAC
- `POST /api/auth/login` — Email + password authentication (returns `data.token` & `data.roleCode`)
- `POST /api/auth/register` — Register user with role (`ADMIN`, `HOSPITAL_MANAGER`, `HYGIENE_SUPERVISOR`, `CLEANING_STAFF`, `MAINTENANCE_STAFF`, `STORE_MANAGER`, `AUDITOR`)
- `GET /api/health` — Public system health & DB verification

## Module 1: Hospital Structure (`/api/hospitals`, `/api/buildings`, `/api/floors`, `/api/wards`, `/api/rooms`, `/api/beds`)
- Full CRUD across the 6-tier spatial hierarchy (`Hospital -> Building -> Floor -> Ward -> Room -> Bed`)
- `GET /api/hospitals/hierarchy` — Nested facility hierarchy tree
- `PATCH /api/rooms/{id}/status` — Update room readiness status (enforces Room Readiness blockers for `READY_FOR_USE`)
- `PATCH /api/beds/{id}/status` — Update bed occupancy & cleaning state

## Module 2: Linen Lifecycle (`/api/linen`)
- `GET /api/linen`, `POST /api/linen`, `PUT /api/linen/{id}`
- `PATCH /api/linen/{id}/status`, `POST /api/linen/{id}/wash`, `POST /api/linen/{id}/assign-bed`, `POST /api/linen/{id}/damage`
- `GET /api/linen/{id}/history`, `GET /api/linen/stats`

## Module 3: Cleaning & Hygiene (`/api/cleaning`)
- `GET /api/cleaning/tasks`, `POST /api/cleaning/tasks`, `POST /api/cleaning/tasks/{id}/start`, `POST /api/cleaning/tasks/{id}/complete`, `POST /api/cleaning/tasks/{id}/verify`
- `POST /api/cleaning/tasks/complete-qr` — Complete via QR code verification
- `GET /api/cleaning/checklists`, `POST /api/cleaning/checklists`, `POST /api/cleaning/checklists/{id}/verify`
- `GET /api/cleaning/schedules`, `POST /api/cleaning/schedules`, `POST /api/cleaning/schedules/{id}/execute`
- `GET /api/cleaning/missed` — Detect overdue tasks & overdue recurring schedules

## Module 4: QR Resource Identification (`/api/qr`)
- `GET /api/qr/resources?type=ALL|ROOM|BED|LINEN|EQUIPMENT|WASTE_BIN`
- `GET /api/qr/lookup/{code}` — Resolves asset & records persistent `QrScanLog`
- `POST /api/qr/generate`, `PUT /api/qr/regenerate`
- `POST /api/qr/action` — Executes asset actions (`COMPLETE_ROOM_CLEANING`, `CLEAN_BED`, `SEND_TO_LAUNDRY`, `MARK_STERILE`, `EMPTY_BIN`, etc.) and writes `QrScanLog` + `AuditLog`
- `GET /api/qr/history/{code}` — Chronological DB history from `CleaningLog`, `LinenHistory`, `EquipmentHistory`, `WasteLog`, `QrScanLog`, and `AuditLog`
- `GET /api/qr/scans` — Recent persisted QR scan log stream

## Module 5: Medical Equipment (`/api/equipment`)
- `GET /api/equipment`, `POST /api/equipment`, `PUT /api/equipment/{id}`
- `POST /api/equipment/{id}/assign`, `POST /api/equipment/{id}/maintenance`, `GET /api/equipment/{id}/history`, `GET /api/equipment/stats`

## Module 6: Maintenance Management (`/api/maintenance`)
- `GET /api/maintenance`, `GET /api/maintenance/{id}`, `GET /api/maintenance/stats`
- `POST /api/maintenance/requests`, `POST /api/maintenance/fault`
- `PATCH /api/maintenance/{id}/assign`, `PATCH /api/maintenance/{id}/start`, `PATCH /api/maintenance/{id}/complete`
- `GET /api/maintenance/preventive`, `GET /api/maintenance/downtime`

## Module 7: Consumable Inventory (`/api/inventory`)
- `GET /api/inventory`, `GET /api/inventory/{id}`, `POST /api/inventory`, `PUT /api/inventory/{id}`
- `POST /api/inventory/{id}/stock-in`, `POST /api/inventory/{id}/stock-out`, `PATCH /api/inventory/{id}/reorder`
- `GET /api/inventory/alerts/low-stock`, `GET /api/inventory/alerts/expiring?days=30`, `GET /api/inventory/transactions`, `GET /api/inventory/stats`

## Module 8: Biomedical Waste Management (`/api/waste`)
- `GET /api/waste/categories`, `POST /api/waste/categories`, `PUT /api/waste/categories/{id}`
- `GET /api/waste/bins`, `POST /api/waste/bins`, `PUT /api/waste/bins/{id}`
- `GET /api/waste/logs`, `POST /api/waste/logs`, `GET /api/waste/stats`
- `PATCH /api/waste/logs/{id}/segregate`, `PATCH /api/waste/logs/{id}/collect`, `PATCH /api/waste/logs/{id}/dispose`

## Module 9: Staff & Tasks (`/api/staff`, `/api/tasks`)
- `GET /api/staff`, `GET /api/staff/{id}`, `POST /api/staff`, `PATCH /api/staff/{id}/status`, `PATCH /api/staff/{id}/role`
- `GET /api/tasks`, `POST /api/tasks`, `PATCH /api/tasks/{id}/assign`, `PATCH /api/tasks/{id}/status`, `GET /api/tasks/workload`

## Module 10 & 11: Intelligence (`/api/readiness`, `/api/ward-hygiene`)
- `GET /api/readiness`, `GET /api/readiness/rooms/{roomId}`, `POST /api/readiness/rooms/{roomId}/mark-ready`, `GET /api/readiness/history`
- `GET /api/ward-hygiene`, `GET /api/ward-hygiene/{wardId}`, `POST /api/ward-hygiene/snapshot`

## Module 12, 13, 14, 15: Dashboard, Alerts, Audit, Analytics
- `GET /api/dashboard/summary?wardId=&startDate=&endDate=`
- `GET /api/system-alerts`, `GET /api/system-alerts/stats`, `POST /api/system-alerts/evaluate`, `PATCH /api/system-alerts/{id}/acknowledge`, `PATCH /api/system-alerts/{id}/resolve`
- `GET /api/audit`, `GET /api/audit/stats`, `GET /api/audit/entity/{entityType}/{entityId}` (Immutable read-only)
- `GET /api/analytics/overview?wardId=&startDate=&endDate=`

## Module 16: Predictive ML & Settings (`/api/predictions`, `/api/settings`)
- `POST /api/predictions/generate`, `GET /api/predictions/history`, `GET /api/predictions/metrics`, `POST /api/predictions/retrain`
- `GET /api/settings`, `PUT /api/settings`
