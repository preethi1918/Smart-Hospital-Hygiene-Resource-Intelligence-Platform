"""Train and evaluate Scikit-learn predictive models for Smart Hospital Hygiene & Resource Intelligence."""
from __future__ import annotations

import json
from datetime import datetime, timezone
from pathlib import Path
from typing import Dict, Any

import joblib
import numpy as np
import pandas as pd
from sklearn.ensemble import (
    GradientBoostingRegressor,
    IsolationForest,
    RandomForestClassifier,
    RandomForestRegressor,
)
from sklearn.metrics import (
    accuracy_score,
    f1_score,
    mean_absolute_error,
    r2_score,
    roc_auc_score,
    root_mean_squared_error,
)
from sklearn.model_selection import train_test_split
from sklearn.pipeline import Pipeline
from sklearn.preprocessing import StandardScaler

from data_pipeline import prepare_training_datasets

BASE_DIR = Path(__file__).resolve().parent
DATA_DIR = BASE_DIR / "data"
MODELS_DIR = BASE_DIR / "models"


def _top_features(feature_names: list[str], importances: np.ndarray, top_k: int = 4) -> list[dict[str, Any]]:
    pairs = sorted(zip(feature_names, importances.tolist()), key=lambda x: x[1], reverse=True)
    return [{"feature": k, "importance": round(float(v), 4)} for k, v in pairs[:top_k]]


def train_all_models() -> Dict[str, Any]:
    MODELS_DIR.mkdir(parents=True, exist_ok=True)
    datasets = prepare_training_datasets(DATA_DIR)
    metrics_report: Dict[str, Any] = {
        "trained_at": datetime.now(timezone.utc).isoformat(),
        "model_version": "1.0.0",
        "models": {},
    }

    # 1. Cleaning Workload Forecaster (GradientBoostingRegressor)
    df_cw = datasets["cleaning_workload"]
    cw_features = [c for c in df_cw.columns if c != "tasks_next_24h"]
    X_train, X_test, y_train, y_test = train_test_split(
        df_cw[cw_features], df_cw["tasks_next_24h"], test_size=0.2, random_state=42
    )
    cw_pipe = Pipeline([
        ("scaler", StandardScaler()),
        ("model", GradientBoostingRegressor(n_estimators=120, max_depth=4, learning_rate=0.08, random_state=42)),
    ])
    cw_pipe.fit(X_train, y_train)
    cw_pred = cw_pipe.predict(X_test)
    joblib.dump({"pipeline": cw_pipe, "features": cw_features}, MODELS_DIR / "cleaning_workload_model.joblib")
    metrics_report["models"]["cleaning_workload"] = {
        "algorithm": "GradientBoostingRegressor",
        "task_type": "regression",
        "dataset_rows": int(len(df_cw)),
        "train_rows": int(len(X_train)),
        "test_rows": int(len(X_test)),
        "mae": round(float(mean_absolute_error(y_test, cw_pred)), 4),
        "rmse": round(float(root_mean_squared_error(y_test, cw_pred)), 4),
        "r2": round(float(r2_score(y_test, cw_pred)), 4),
        "top_features": _top_features(cw_features, cw_pipe.named_steps["model"].feature_importances_),
    }

    # 2. Ward Hygiene Deterioration Classifier (RandomForestClassifier)
    df_wh = datasets["ward_hygiene"]
    wh_features = [c for c in df_wh.columns if c != "deterioration_class"]
    X_train, X_test, y_train, y_test = train_test_split(
        df_wh[wh_features], df_wh["deterioration_class"], test_size=0.2, random_state=42, stratify=df_wh["deterioration_class"]
    )
    wh_pipe = Pipeline([
        ("scaler", StandardScaler()),
        ("model", RandomForestClassifier(n_estimators=140, max_depth=8, random_state=42)),
    ])
    wh_pipe.fit(X_train, y_train)
    wh_pred = wh_pipe.predict(X_test)
    joblib.dump({"pipeline": wh_pipe, "features": wh_features}, MODELS_DIR / "ward_hygiene_model.joblib")
    metrics_report["models"]["ward_hygiene_deterioration"] = {
        "algorithm": "RandomForestClassifier",
        "task_type": "multiclass_classification",
        "classes": {"0": "STABLE", "1": "AT_RISK", "2": "DETERIORATING"},
        "dataset_rows": int(len(df_wh)),
        "train_rows": int(len(X_train)),
        "test_rows": int(len(X_test)),
        "accuracy": round(float(accuracy_score(y_test, wh_pred)), 4),
        "f1_weighted": round(float(f1_score(y_test, wh_pred, average="weighted")), 4),
        "top_features": _top_features(wh_features, wh_pipe.named_steps["model"].feature_importances_),
    }

    # 3. Linen Demand Forecaster (RandomForestRegressor)
    df_ld = datasets["linen_demand"]
    ld_features = [c for c in df_ld.columns if c != "linen_demand_48h"]
    X_train, X_test, y_train, y_test = train_test_split(
        df_ld[ld_features], df_ld["linen_demand_48h"], test_size=0.2, random_state=42
    )
    ld_pipe = Pipeline([
        ("scaler", StandardScaler()),
        ("model", RandomForestRegressor(n_estimators=120, max_depth=10, random_state=42)),
    ])
    ld_pipe.fit(X_train, y_train)
    ld_pred = ld_pipe.predict(X_test)
    joblib.dump({"pipeline": ld_pipe, "features": ld_features}, MODELS_DIR / "linen_demand_model.joblib")
    metrics_report["models"]["linen_demand"] = {
        "algorithm": "RandomForestRegressor",
        "task_type": "regression",
        "dataset_rows": int(len(df_ld)),
        "train_rows": int(len(X_train)),
        "test_rows": int(len(X_test)),
        "mae": round(float(mean_absolute_error(y_test, ld_pred)), 4),
        "rmse": round(float(root_mean_squared_error(y_test, ld_pred)), 4),
        "r2": round(float(r2_score(y_test, ld_pred)), 4),
        "top_features": _top_features(ld_features, ld_pipe.named_steps["model"].feature_importances_),
    }

    # 4. Consumable Inventory Depletion Forecaster (GradientBoostingRegressor)
    df_inv = datasets["inventory_forecast"]
    inv_features = [c for c in df_inv.columns if c != "days_until_stockout"]
    X_train, X_test, y_train, y_test = train_test_split(
        df_inv[inv_features], df_inv["days_until_stockout"], test_size=0.2, random_state=42
    )
    inv_pipe = Pipeline([
        ("scaler", StandardScaler()),
        ("model", GradientBoostingRegressor(n_estimators=130, max_depth=4, learning_rate=0.07, random_state=42)),
    ])
    inv_pipe.fit(X_train, y_train)
    inv_pred = inv_pipe.predict(X_test)
    joblib.dump({"pipeline": inv_pipe, "features": inv_features}, MODELS_DIR / "inventory_forecast_model.joblib")
    metrics_report["models"]["inventory_forecast"] = {
        "algorithm": "GradientBoostingRegressor",
        "task_type": "regression",
        "dataset_rows": int(len(df_inv)),
        "train_rows": int(len(X_train)),
        "test_rows": int(len(X_test)),
        "mae": round(float(mean_absolute_error(y_test, inv_pred)), 4),
        "rmse": round(float(root_mean_squared_error(y_test, inv_pred)), 4),
        "r2": round(float(r2_score(y_test, inv_pred)), 4),
        "top_features": _top_features(inv_features, inv_pipe.named_steps["model"].feature_importances_),
    }

    # 5. Equipment Maintenance & Recurrence Risk Classifier (RandomForestClassifier)
    df_eq = datasets["equipment_risk"]
    eq_features = [c for c in df_eq.columns if c != "maintenance_risk"]
    X_train, X_test, y_train, y_test = train_test_split(
        df_eq[eq_features], df_eq["maintenance_risk"], test_size=0.2, random_state=42, stratify=df_eq["maintenance_risk"]
    )
    eq_pipe = Pipeline([
        ("scaler", StandardScaler()),
        ("model", RandomForestClassifier(n_estimators=140, max_depth=8, random_state=42)),
    ])
    eq_pipe.fit(X_train, y_train)
    eq_pred = eq_pipe.predict(X_test)
    eq_prob = eq_pipe.predict_proba(X_test)[:, 1]
    joblib.dump({"pipeline": eq_pipe, "features": eq_features}, MODELS_DIR / "equipment_risk_model.joblib")
    metrics_report["models"]["equipment_maintenance_risk"] = {
        "algorithm": "RandomForestClassifier",
        "task_type": "binary_classification",
        "dataset_rows": int(len(df_eq)),
        "train_rows": int(len(X_train)),
        "test_rows": int(len(X_test)),
        "accuracy": round(float(accuracy_score(y_test, eq_pred)), 4),
        "f1_weighted": round(float(f1_score(y_test, eq_pred, average="weighted")), 4),
        "roc_auc": round(float(roc_auc_score(y_test, eq_prob)), 4),
        "top_features": _top_features(eq_features, eq_pipe.named_steps["model"].feature_importances_),
    }

    # 6. Unusual Resource Consumption Anomaly Detector (IsolationForest)
    df_an = datasets["consumption_anomaly"]
    an_features = list(df_an.columns)
    X_train_an, X_test_an = train_test_split(df_an[an_features], test_size=0.2, random_state=42)
    an_pipe = Pipeline([
        ("scaler", StandardScaler()),
        ("model", IsolationForest(n_estimators=120, contamination=0.08, random_state=42)),
    ])
    an_pipe.fit(X_train_an)
    an_pred = an_pipe.predict(X_test_an)  # -1 = anomaly, 1 = normal
    outlier_rate = float((an_pred == -1).mean())
    joblib.dump({"pipeline": an_pipe, "features": an_features}, MODELS_DIR / "consumption_anomaly_model.joblib")
    metrics_report["models"]["consumption_anomaly"] = {
        "algorithm": "IsolationForest",
        "task_type": "unsupervised_anomaly_detection",
        "dataset_rows": int(len(df_an)),
        "train_rows": int(len(X_train_an)),
        "test_rows": int(len(X_test_an)),
        "detected_outlier_rate": round(outlier_rate, 4),
        "contamination_target": 0.08,
        "features": an_features,
    }

    with open(MODELS_DIR / "model_metrics.json", "w", encoding="utf-8") as f:
        json.dump(metrics_report, f, indent=2)

    return metrics_report


if __name__ == "__main__":
    report = train_all_models()
    print(json.dumps(report, indent=2))
