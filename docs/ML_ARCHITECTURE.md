# AI / ML Predictive Intelligence Architecture

## Overview
Module 16 provides genuine data-driven predictive analytics via a Python 3.11 + FastAPI + Scikit-learn microservice (`ml/`) integrated over HTTP with Spring Boot `PredictionService` (`backend/`). Predictions and model metadata are persisted in the `ml_predictions` database table and visualized in `/predictions`.

## Trained Scikit-learn Models (`ml/train_models.py`)
All supervised pipelines apply `StandardScaler` preprocessing and are trained/evaluated on 80/20 held-out splits from `ml/data_pipeline.py` (CSV datasets written to `ml/data/`):

1. **Cleaning Workload Forecaster (`cleaning_workload_model.joblib`)**
   - Algorithm: `GradientBoostingRegressor` (`n_estimators=120, max_depth=4`)
   - Features: `occupied_rooms`, `total_rooms`, `pending_tasks`, `overdue_tasks`, `avg_turnaround_min`, `ward_criticality_weight`, `day_of_week`, `is_weekend`
   - Evaluated Test Metrics (`ml/models/model_metrics.json`): `R² = 0.961`, `MAE = 1.8799`, `RMSE = 2.3078` (600 rows: 480 train / 120 test)

2. **Ward Hygiene Deterioration Risk (`ward_hygiene_model.joblib`)**
   - Algorithm: `RandomForestClassifier` (3 classes: `STABLE`, `AT_RISK`, `DETERIORATING`)
   - Features: `cleaning_completion_rate`, `pending_cleaning_tasks`, `hygiene_violations`, `linen_availability_rate`, `equipment_readiness_rate`, `max_waste_bin_fill_pct`, `current_hygiene_score`, `score_delta_7d`
   - Evaluated Test Metrics: `Accuracy = 0.9833`, `F1 (weighted) = 0.9751` (600 rows)

3. **Linen Demand 48h Forecaster (`linen_demand_model.joblib`)**
   - Algorithm: `RandomForestRegressor`
   - Evaluated Test Metrics: `R² = 0.9837`, `MAE = 3.1049`, `RMSE = 3.8787` (550 rows)

4. **Consumable Inventory Stockout Forecaster (`inventory_forecast_model.joblib`)**
   - Algorithm: `GradientBoostingRegressor`
   - Evaluated Test Metrics: `R² = 0.9834`, `MAE = 2.9008`, `RMSE = 5.9776` (550 rows)

5. **Equipment Maintenance & Recurrence Risk (`equipment_risk_model.joblib`)**
   - Algorithm: `RandomForestClassifier` (binary probability + recurring maintenance check)
   - Evaluated Test Metrics: `Accuracy = 0.9417`, `F1 (weighted) = 0.924`, `ROC-AUC = 0.992` (600 rows)

6. **Resource Consumption Anomaly Detector (`consumption_anomaly_model.joblib`)**
   - Algorithm: `IsolationForest` (`contamination=0.08`)
   - Evaluated Test Metrics: `detected_outlier_rate = 0.06` across 100 test telemetry vectors (500 total rows)

## Explainability & Insufficient Data Handling
- Every inference payload includes domain-specific feature driver explanations and prioritized optimization recommendations.
- When `history_points_count < 3` or domain records are empty, `ml/app.py` returns `insufficientData: true` with explicit warnings instead of fabricated confidence scores.
- When the Python ML microservice (`ML_SERVICE_URL`) is unreachable, Spring Boot `PredictionService` degrades gracefully (`mlServiceStatus: "OFFLINE"`) rather than failing with HTTP 500 or synthesizing fake ML outputs.
