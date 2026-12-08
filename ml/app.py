"""FastAPI predictive intelligence microservice for Smart Hospital Hygiene & Resource Platform."""
from __future__ import annotations

import json
import os
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Dict, List

import joblib
import numpy as np
import pandas as pd
from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field

from data_pipeline import (
    EQUIPMENT_CATEGORY_RISK,
    WARD_TYPE_WEIGHTS,
    evaluate_data_sufficiency,
)
from train_models import MODELS_DIR, train_all_models

app = FastAPI(
    title="Smart Hospital Hygiene & Resource ML Engine",
    description="Scikit-learn predictive intelligence service for cleaning workload, ward hygiene risk, linen demand, inventory stockout, maintenance risk, and anomaly detection.",
    version="1.0.0",
)

cors_origins = [o.strip() for o in os.environ.get("CORS_ORIGINS", "*").split(",") if o.strip()]
app.add_middleware(
    CORSMiddleware,
    allow_origins=cors_origins or ["*"],
    allow_methods=["*"],
    allow_headers=["*"],
)

MODEL_ARTIFACTS: Dict[str, Any] = {}
METRICS_CACHE: Dict[str, Any] = {}


def load_artifacts(force_train_if_missing: bool = True) -> None:
    global MODEL_ARTIFACTS, METRICS_CACHE
    required_files = [
        "cleaning_workload_model.joblib",
        "ward_hygiene_model.joblib",
        "linen_demand_model.joblib",
        "inventory_forecast_model.joblib",
        "equipment_risk_model.joblib",
        "consumption_anomaly_model.joblib",
        "model_metrics.json",
    ]
    missing = [f for f in required_files if not (MODELS_DIR / f).exists()]
    if missing and force_train_if_missing:
        train_all_models()

    MODEL_ARTIFACTS = {
        "cleaning_workload": joblib.load(MODELS_DIR / "cleaning_workload_model.joblib"),
        "ward_hygiene": joblib.load(MODELS_DIR / "ward_hygiene_model.joblib"),
        "linen_demand": joblib.load(MODELS_DIR / "linen_demand_model.joblib"),
        "inventory_forecast": joblib.load(MODELS_DIR / "inventory_forecast_model.joblib"),
        "equipment_risk": joblib.load(MODELS_DIR / "equipment_risk_model.joblib"),
        "consumption_anomaly": joblib.load(MODELS_DIR / "consumption_anomaly_model.joblib"),
    }
    with open(MODELS_DIR / "model_metrics.json", "r", encoding="utf-8") as f:
        METRICS_CACHE = json.load(f)


@app.on_event("startup")
def on_startup() -> None:
    load_artifacts(force_train_if_missing=True)


class ComprehensivePayload(BaseModel):
    wards: List[Dict[str, Any]] = Field(default_factory=list)
    linen_summary: Dict[str, Any] = Field(default_factory=dict)
    inventory_items: List[Dict[str, Any]] = Field(default_factory=list)
    equipment_items: List[Dict[str, Any]] = Field(default_factory=list)
    consumption_telemetry: Dict[str, Any] = Field(default_factory=dict)
    history_points_count: int = 0


@app.get("/health")
def health() -> Dict[str, Any]:
    return {
        "status": "UP",
        "models_loaded": list(MODEL_ARTIFACTS.keys()),
        "trained_at": METRICS_CACHE.get("trained_at"),
        "model_version": METRICS_CACHE.get("model_version", "1.0.0"),
    }


@app.get("/metrics")
def get_metrics() -> Dict[str, Any]:
    if not METRICS_CACHE:
        load_artifacts(force_train_if_missing=True)
    return METRICS_CACHE


@app.post("/retrain")
def retrain() -> Dict[str, Any]:
    report = train_all_models()
    load_artifacts(force_train_if_missing=False)
    return {"status": "RETRAINED", "report": report}


@app.post("/predict/comprehensive")
def predict_comprehensive(payload: ComprehensivePayload) -> Dict[str, Any]:
    if not MODEL_ARTIFACTS:
        load_artifacts(force_train_if_missing=True)

    raw_payload = payload.model_dump()
    sufficient_global, issues = evaluate_data_sufficiency(raw_payload)
    now = datetime.now()
    day_of_week = now.weekday()
    is_weekend = 1 if day_of_week >= 5 else 0

    # 1 & 2. Cleaning Workload + Ward Hygiene Deterioration
    cleaning_predictions: List[Dict[str, Any]] = []
    hygiene_risk_predictions: List[Dict[str, Any]] = []
    recommendations: List[Dict[str, Any]] = []

    cw_bundle = MODEL_ARTIFACTS["cleaning_workload"]
    wh_bundle = MODEL_ARTIFACTS["ward_hygiene"]
    label_map = {0: "STABLE", 1: "AT_RISK", 2: "DETERIORATING"}
    hygiene_history_sufficient = payload.history_points_count >= 3

    for w in payload.wards:
        ward_type = str(w.get("wardType", "GENERAL_WARD")).upper()
        weight = WARD_TYPE_WEIGHTS.get(ward_type, 1.0)
        total_rooms = max(1, int(w.get("totalRoomsCount", 1)))
        occupied_rooms = int(w.get("occupiedRoomsCount", max(0, total_rooms - int(w.get("readyRoomsCount", 0)))))
        pending = int(w.get("pendingCleaningTasks", 0))
        violations = int(w.get("hygieneViolations", 0))
        turnaround = float(w.get("avgTurnaroundMin", 30.0))

        cw_row = pd.DataFrame([{
            "occupied_rooms": occupied_rooms,
            "total_rooms": total_rooms,
            "pending_tasks": pending,
            "overdue_tasks": violations,
            "avg_turnaround_min": turnaround,
            "ward_criticality_weight": weight,
            "day_of_week": day_of_week,
            "is_weekend": is_weekend,
        }])[cw_bundle["features"]]
        pred_tasks = round(float(cw_bundle["pipeline"].predict(cw_row)[0]), 1)
        pred_tasks = max(1.0, pred_tasks)
        cw_r2 = METRICS_CACHE["models"]["cleaning_workload"]["r2"]

        cleaning_predictions.append({
            "wardId": w.get("wardId"),
            "wardName": w.get("wardName"),
            "wardType": ward_type,
            "predictedTasksNext24h": pred_tasks,
            "currentPendingTasks": pending,
            "confidence": round(max(0.5, min(0.99, cw_r2)), 4),
            "explanation": f"Forecast driven by {occupied_rooms}/{total_rooms} occupied rooms, criticality weight {weight}, and {pending} active backlog tasks.",
        })

        # Hygiene deterioration prediction
        if not hygiene_history_sufficient:
            hygiene_risk_predictions.append({
                "wardId": w.get("wardId"),
                "wardName": w.get("wardName"),
                "insufficientData": True,
                "riskLabel": "INSUFFICIENT_DATA",
                "deteriorationProbability": 0.0,
                "explanation": "Need >= 3 recorded hygiene telemetry points before scoring deterioration trajectory.",
            })
        else:
            clean_rate = float(w.get("cleaningCompletionRate", 90.0))
            linen_rate = float(w.get("linenAvailabilityRate", 92.0))
            equip_rate = float(w.get("equipmentReadinessRate", 95.0))
            bin_fill = float(w.get("maxWasteFillPct", 45.0))
            curr_score = float(w.get("hygieneScore", 90.0))
            delta_7d = float(w.get("scoreDelta7d", 0.0))

            wh_row = pd.DataFrame([{
                "cleaning_completion_rate": clean_rate,
                "pending_cleaning_tasks": pending,
                "hygiene_violations": violations,
                "linen_availability_rate": linen_rate,
                "equipment_readiness_rate": equip_rate,
                "max_waste_bin_fill_pct": bin_fill,
                "current_hygiene_score": curr_score,
                "score_delta_7d": delta_7d,
            }])[wh_bundle["features"]]
            probs = wh_bundle["pipeline"].predict_proba(wh_row)[0]
            cls_idx = int(np.argmax(probs))
            risk_label = label_map.get(cls_idx, "STABLE")
            det_prob = round(float(probs[1] + probs[2]) if len(probs) >= 3 else float(probs[cls_idx]), 4)

            reasons = []
            if clean_rate < 88.0:
                reasons.append(f"cleaning completion {clean_rate}%")
            if violations > 0:
                reasons.append(f"{violations} active hygiene/schedule violation(s)")
            if delta_7d < -1.0:
                reasons.append(f"7-day downward score drift ({delta_7d:+.1f}%)")
            if bin_fill >= 80.0:
                reasons.append(f"waste bin fill {bin_fill:.0f}%")
            if not reasons:
                reasons.append(f"balanced compliance metrics (score {curr_score}%, completion {clean_rate}%)")

            hygiene_risk_predictions.append({
                "wardId": w.get("wardId"),
                "wardName": w.get("wardName"),
                "insufficientData": False,
                "riskLabel": risk_label,
                "deteriorationProbability": det_prob,
                "currentScore": curr_score,
                "confidence": round(float(np.max(probs)), 4),
                "explanation": "Key drivers: " + "; ".join(reasons) + ".",
            })

            if risk_label in ("DETERIORATING", "AT_RISK"):
                recommendations.append({
                    "priority": "HIGH" if risk_label == "DETERIORATING" else "MEDIUM",
                    "domain": "HYGIENE_STAFFING",
                    "target": w.get("wardName"),
                    "action": f"Deploy +1 sanitation specialist and trigger verification audit in {w.get('wardName')}",
                    "rationale": f"Predicted hygiene risk {risk_label} (prob {round(det_prob * 100)}%) driven by " + "; ".join(reasons),
                })

    # 3. Linen Demand Forecast
    ls = payload.linen_summary
    linen_total = int(ls.get("totalLinen", 0))
    if linen_total < 1:
        linen_forecast = {
            "insufficientData": True,
            "predictedDemand48h": 0,
            "currentCleanReserve": 0,
            "confidence": 0.0,
            "explanation": "No linen inventory records available to forecast 48-hour demand.",
        }
    else:
        ld_bundle = MODEL_ARTIFACTS["linen_demand"]
        occ_beds = int(ls.get("occupiedBeds", 2))
        tot_beds = max(occ_beds, int(ls.get("totalBeds", 6)))
        clean_stock = int(ls.get("cleanCount", 2))
        in_laundry = int(ls.get("inLaundryCount", 1))
        due_change = int(ls.get("dueForChangeCount", 0))
        avg_wash = float(ls.get("avgWashCycles", 12.0))
        crit_ratio = float(ls.get("criticalWardRatio", 0.5))

        ld_row = pd.DataFrame([{
            "occupied_beds": occ_beds,
            "total_beds": tot_beds,
            "clean_linen_stock": clean_stock,
            "in_laundry_count": in_laundry,
            "due_for_change_count": due_change,
            "avg_wash_cycles": avg_wash,
            "critical_ward_ratio": crit_ratio,
        }])[ld_bundle["features"]]
        pred_demand = round(float(ld_bundle["pipeline"].predict(ld_row)[0]), 1)
        shortfall = round(max(0.0, pred_demand - clean_stock), 1)
        ld_r2 = METRICS_CACHE["models"]["linen_demand"]["r2"]

        linen_forecast = {
            "insufficientData": False,
            "predictedDemand48h": pred_demand,
            "currentCleanReserve": clean_stock,
            "inLaundryCount": in_laundry,
            "projectedDeficit": shortfall,
            "confidence": round(max(0.5, min(0.99, ld_r2)), 4),
            "explanation": f"Based on {occ_beds}/{tot_beds} occupied beds, {due_change} pending changes, and {round(crit_ratio*100)}% critical-ward share.",
        }
        if shortfall > 0:
            recommendations.append({
                "priority": "HIGH" if shortfall > 5 else "MEDIUM",
                "domain": "LINEN_LOGISTICS",
                "target": "Central Laundry Dispatch",
                "action": f"Expedite laundry sterilization for {in_laundry} items or dispatch {int(np.ceil(shortfall))} additional clean sets",
                "rationale": f"Predicted 48h demand ({pred_demand}) exceeds clean reserve ({clean_stock}).",
            })

    # 4. Consumable Inventory Depletion Forecasts
    inv_forecasts: List[Dict[str, Any]] = []
    inv_bundle = MODEL_ARTIFACTS["inventory_forecast"]
    inv_r2 = METRICS_CACHE["models"]["inventory_forecast"]["r2"]
    occ_rooms_total = sum(int(w.get("occupiedRoomsCount", 1)) for w in payload.wards) or 2

    for item in payload.inventory_items:
        stock = int(item.get("currentStock", 0))
        threshold = int(item.get("minimumThreshold", 10))
        daily_rate = max(1.5, float(item.get("dailyConsumptionAvg", max(2.0, threshold * 0.15))))
        days_since = int(item.get("daysSinceRestock", 5))

        inv_row = pd.DataFrame([{
            "current_stock": stock,
            "minimum_threshold": threshold,
            "daily_consumption_avg": daily_rate,
            "occupied_rooms": occ_rooms_total,
            "days_since_restock": days_since,
        }])[inv_bundle["features"]]
        days_left = round(max(0.1, float(inv_bundle["pipeline"].predict(inv_row)[0])), 1)
        urgency = "CRITICAL" if (days_left <= 4.0 or stock <= threshold) else ("WARNING" if days_left <= 12.0 else "NORMAL")
        rec_order = max(int(item.get("reorderQuantity", threshold * 2)), int(np.ceil(daily_rate * 21 - stock)))

        inv_forecasts.append({
            "itemId": item.get("itemId"),
            "itemCode": item.get("itemCode"),
            "itemName": item.get("itemName"),
            "currentStock": stock,
            "minimumThreshold": threshold,
            "estimatedDailyUsage": round(daily_rate, 1),
            "predictedDaysUntilStockout": days_left,
            "urgency": urgency,
            "recommendedReorderQty": max(0, rec_order),
            "confidence": round(max(0.5, min(0.99, inv_r2)), 4),
            "explanation": f"At ~{round(daily_rate,1)} units/day across {occ_rooms_total} occupied rooms, stock of {stock} covers ~{days_left} days.",
        })
        if urgency in ("CRITICAL", "WARNING"):
            recommendations.append({
                "priority": "HIGH" if urgency == "CRITICAL" else "MEDIUM",
                "domain": "INVENTORY_PROCUREMENT",
                "target": item.get("itemCode"),
                "action": f"Reorder {max(10, rec_order)} units of {item.get('itemName')}",
                "rationale": f"Predicted stockout in ~{days_left} days (current stock {stock} vs minimum {threshold}).",
            })

    # 5 & 6. Equipment Maintenance Risk & Recurring Failure Prediction
    equip_risks: List[Dict[str, Any]] = []
    eq_bundle = MODEL_ARTIFACTS["equipment_risk"]
    cond_map = {"EXCELLENT": 5, "NEW": 5, "GOOD": 4, "FAIR": 3, "POOR": 2, "CRITICAL": 1}

    for eq in payload.equipment_items:
        cat = str(eq.get("category", "INFUSION_PUMP")).upper()
        cat_weight = EQUIPMENT_CATEGORY_RISK.get(cat, 1.15)
        days_since = int(eq.get("daysSinceLastMaintenance", 60))
        days_to_due = int(eq.get("daysUntilNextDue", 30))
        past_count = int(eq.get("pastMaintenanceCount", 1))
        downtime = int(eq.get("totalDowntimeMinutes", 0))
        cond_str = str(eq.get("condition", "GOOD")).upper()
        cond_score = cond_map.get(cond_str, 4)

        eq_row = pd.DataFrame([{
            "days_since_last_maintenance": days_since,
            "days_until_next_due": days_to_due,
            "past_maintenance_count": past_count,
            "total_downtime_minutes": downtime,
            "condition_score": cond_score,
            "category_risk_weight": cat_weight,
        }])[eq_bundle["features"]]
        probs = eq_bundle["pipeline"].predict_proba(eq_row)[0]
        fail_prob = round(float(probs[1]), 4)
        risk_tier = "HIGH" if fail_prob >= 0.65 else ("MEDIUM" if fail_prob >= 0.35 else "LOW")
        recurring_risk = (past_count >= 2 and fail_prob >= 0.45) or (downtime >= 90)

        factors = []
        if days_to_due <= 7:
            factors.append(f"due window {days_to_due}d")
        if past_count >= 2:
            factors.append(f"{past_count} historical repairs")
        if cond_score <= 3:
            factors.append(f"condition {cond_str}")
        if downtime > 0:
            factors.append(f"{downtime}m cumulative downtime")
        if not factors:
            factors.append(f"condition {cond_str}, {days_to_due}d until next calibration")

        equip_risks.append({
            "equipmentId": eq.get("equipmentId"),
            "equipmentCode": eq.get("equipmentCode"),
            "equipmentName": eq.get("name"),
            "category": cat,
            "failureRiskProbability": fail_prob,
            "riskTier": risk_tier,
            "recurringMaintenanceLikely": recurring_risk,
            "confidence": round(float(np.max(probs)), 4),
            "explanation": "Factors: " + ", ".join(factors) + ".",
        })
        if risk_tier == "HIGH" or recurring_risk:
            recommendations.append({
                "priority": "HIGH" if risk_tier == "HIGH" else "MEDIUM",
                "domain": "BIOMEDICAL_MAINTENANCE",
                "target": eq.get("equipmentCode"),
                "action": f"Schedule preventive inspection & OEM check for {eq.get('name')} ({eq.get('equipmentCode')})",
                "rationale": f"Failure probability {round(fail_prob*100)}% (recurring={recurring_risk}); " + ", ".join(factors),
            })

    # 7. Consumption Anomaly Detection (IsolationForest)
    ct = payload.consumption_telemetry
    an_bundle = MODEL_ARTIFACTS["consumption_anomaly"]
    if not ct:
        anomaly_result = {
            "insufficientData": True,
            "anomalyDetected": False,
            "status": "INSUFFICIENT_DATA",
            "explanation": "No live daily consumption telemetry supplied for anomaly detection.",
        }
    else:
        an_row = pd.DataFrame([{
            "occupancy_ratio": float(ct.get("occupancyRatio", 0.5)),
            "daily_linen_changes": float(ct.get("dailyLinenChanges", 12.0)),
            "daily_chemical_liters": float(ct.get("dailyChemicalLiters", 8.0)),
            "daily_waste_kg": float(ct.get("dailyWasteKg", 18.0)),
        }])[an_bundle["features"]]
        is_outlier = int(an_bundle["pipeline"].predict(an_row)[0]) == -1
        raw_score = float(an_bundle["pipeline"].decision_function(an_row)[0])
        anomaly_result = {
            "insufficientData": False,
            "anomalyDetected": is_outlier,
            "anomalyScore": round(raw_score, 4),
            "status": "UNUSUAL_CONSUMPTION_SPIKE" if is_outlier else "NORMAL_PATTERN",
            "observedTelemetry": an_row.iloc[0].to_dict(),
            "explanation": (
                "IsolationForest flagged unusual resource consumption relative to hospital room occupancy."
                if is_outlier
                else "Daily linen, chemical, and waste consumption aligns within normal occupancy bounds."
            ),
        }
        if is_outlier:
            recommendations.append({
                "priority": "HIGH",
                "domain": "RESOURCE_AUDIT",
                "target": "Hospital Consumption Profile",
                "action": "Audit chemical dispensing and linen turnover logs for unexplained usage variance",
                "rationale": f"IsolationForest anomaly score {round(raw_score, 4)} detected significant deviation vs occupancy.",
            })

    # 8. Sort recommendations
    prio_rank = {"HIGH": 0, "MEDIUM": 1, "LOW": 2}
    recommendations.sort(key=lambda r: prio_rank.get(r["priority"], 9))
    if not recommendations:
        recommendations.append({
            "priority": "LOW",
            "domain": "OPERATIONAL_OPTIMIZATION",
            "target": "Hospital-Wide",
            "action": "Maintain current preventive cleaning & inventory cadence",
            "rationale": "No acute deterioration, stockout, or equipment risks detected by current Scikit-learn models.",
        })

    return {
        "generatedAt": datetime.now(timezone.utc).isoformat(),
        "mlServiceStatus": "ONLINE",
        "modelVersion": METRICS_CACHE.get("model_version", "1.0.0"),
        "insufficientData": not sufficient_global,
        "sufficiencyWarnings": issues,
        "cleaningWorkloadForecasts": cleaning_predictions,
        "wardHygieneDeteriorationRisks": hygiene_risk_predictions,
        "linenDemandForecast": linen_forecast,
        "inventoryDepletionForecasts": inv_forecasts,
        "equipmentMaintenanceRisks": equip_risks,
        "consumptionAnomalyAnalysis": anomaly_result,
        "optimizationRecommendations": recommendations[:12],
        "modelMetricsSummary": METRICS_CACHE.get("models", {}),
    }
