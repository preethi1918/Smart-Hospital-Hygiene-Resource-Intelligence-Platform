"""Data preparation and feature engineering pipeline for Smart Hospital ML models."""
from __future__ import annotations

import os
from pathlib import Path
from typing import Dict, Any, Tuple
import numpy as np
import pandas as pd

WARD_TYPE_WEIGHTS = {
    "OPERATION_THEATRE": 1.45,
    "ICU": 1.35,
    "NICU": 1.30,
    "EMERGENCY_TRAUMA": 1.40,
    "ISOLATION": 1.35,
    "LABORATORY": 1.10,
    "PEDIATRIC": 1.15,
    "GENERAL_WARD": 1.00,
}

EQUIPMENT_CATEGORY_RISK = {
    "VENTILATOR": 1.35,
    "UVC_DISINFECTION_ROBOT": 1.25,
    "DEFIBRILLATOR": 1.30,
    "ANESTHESIA_MACHINE": 1.35,
    "INFUSION_PUMP": 1.15,
    "PATIENT_MONITOR": 1.10,
    "DIALYSIS_MACHINE": 1.30,
    "HEPA_MOBILE_FILTER": 1.15,
    "SUCTION_MACHINE": 1.05,
}


def generate_cleaning_workload_dataset(n_rows: int = 600, seed: int = 42) -> pd.DataFrame:
    rng = np.random.default_rng(seed)
    occupied_rooms = rng.integers(1, 22, size=n_rows)
    total_rooms = occupied_rooms + rng.integers(0, 8, size=n_rows)
    pending_tasks = rng.integers(0, 10, size=n_rows)
    overdue_tasks = rng.integers(0, 4, size=n_rows)
    avg_turnaround = rng.normal(32.0, 8.0, size=n_rows).clip(12.0, 75.0)
    ward_weight = rng.choice(list(WARD_TYPE_WEIGHTS.values()), size=n_rows)
    day_of_week = rng.integers(0, 7, size=n_rows)
    is_weekend = (day_of_week >= 5).astype(int)

    # Realistic clinical turnover relationship + stochastic variance
    base_demand = (
        occupied_rooms * 1.15 * ward_weight
        + total_rooms * 0.35
        + pending_tasks * 0.75
        + overdue_tasks * 1.30
        + (avg_turnaround - 25.0) * 0.08
        - is_weekend * 1.4
    )
    noise = rng.normal(0, 1.8, size=n_rows)
    predicted_tasks_24h = np.round(np.clip(base_demand + noise, 1, 60), 1)

    return pd.DataFrame({
        "occupied_rooms": occupied_rooms,
        "total_rooms": total_rooms,
        "pending_tasks": pending_tasks,
        "overdue_tasks": overdue_tasks,
        "avg_turnaround_min": np.round(avg_turnaround, 2),
        "ward_criticality_weight": np.round(ward_weight, 2),
        "day_of_week": day_of_week,
        "is_weekend": is_weekend,
        "tasks_next_24h": predicted_tasks_24h,
    })


def generate_ward_hygiene_dataset(n_rows: int = 600, seed: int = 43) -> pd.DataFrame:
    rng = np.random.default_rng(seed)
    cleaning_rate = rng.uniform(55.0, 100.0, size=n_rows)
    pending_tasks = rng.integers(0, 12, size=n_rows)
    violations = rng.integers(0, 6, size=n_rows)
    linen_rate = rng.uniform(60.0, 100.0, size=n_rows)
    equip_rate = rng.uniform(65.0, 100.0, size=n_rows)
    waste_fill = rng.uniform(15.0, 99.0, size=n_rows)
    score_delta_7d = rng.normal(-0.5, 3.8, size=n_rows).clip(-15.0, 12.0)

    composite = (
        0.38 * cleaning_rate
        + 0.22 * linen_rate
        + 0.20 * equip_rate
        - violations * 3.8
        - np.maximum(0.0, waste_fill - 75.0) * 0.25
        + score_delta_7d * 0.65
    )
    # Observed current score has independent telemetry noise; future outcome carries realistic stochastic shift
    current_score = np.round(np.clip(composite + 8.0 + rng.normal(0, 3.2, size=n_rows), 45.0, 99.8), 2)
    future_outcome = composite + rng.normal(0, 4.5, size=n_rows)
    # 0 = STABLE, 1 = AT_RISK, 2 = DETERIORATING
    label = np.where(future_outcome < 76.0, 2, np.where(future_outcome < 88.0, 1, 0))

    return pd.DataFrame({
        "cleaning_completion_rate": np.round(cleaning_rate, 2),
        "pending_cleaning_tasks": pending_tasks,
        "hygiene_violations": violations,
        "linen_availability_rate": np.round(linen_rate, 2),
        "equipment_readiness_rate": np.round(equip_rate, 2),
        "max_waste_bin_fill_pct": np.round(waste_fill, 2),
        "current_hygiene_score": current_score,
        "score_delta_7d": np.round(score_delta_7d, 2),
        "deterioration_class": label,
    })


def generate_linen_demand_dataset(n_rows: int = 550, seed: int = 44) -> pd.DataFrame:
    rng = np.random.default_rng(seed)
    occupied_beds = rng.integers(1, 45, size=n_rows)
    total_beds = occupied_beds + rng.integers(1, 20, size=n_rows)
    clean_linen_stock = rng.integers(2, 65, size=n_rows)
    in_laundry = rng.integers(0, 25, size=n_rows)
    due_for_change = rng.integers(0, 15, size=n_rows)
    avg_wash_cycles = rng.uniform(4.0, 52.0, size=n_rows)
    critical_ward_ratio = rng.uniform(0.0, 1.0, size=n_rows)

    demand_48h = (
        occupied_beds * (1.85 + 0.65 * critical_ward_ratio)
        + due_for_change * 1.15
        + (total_beds - occupied_beds) * 0.25
        + np.maximum(0.0, avg_wash_cycles - 35.0) * 0.20
        + rng.normal(0, 2.5, size=n_rows)
    )
    demand_48h = np.round(np.clip(demand_48h, 2, 160), 1)

    return pd.DataFrame({
        "occupied_beds": occupied_beds,
        "total_beds": total_beds,
        "clean_linen_stock": clean_linen_stock,
        "in_laundry_count": in_laundry,
        "due_for_change_count": due_for_change,
        "avg_wash_cycles": np.round(avg_wash_cycles, 1),
        "critical_ward_ratio": np.round(critical_ward_ratio, 2),
        "linen_demand_48h": demand_48h,
    })


def generate_inventory_forecast_dataset(n_rows: int = 550, seed: int = 45) -> pd.DataFrame:
    rng = np.random.default_rng(seed)
    current_stock = rng.integers(1, 1500, size=n_rows)
    min_threshold = rng.integers(15, 300, size=n_rows)
    daily_consumption = rng.uniform(2.0, 95.0, size=n_rows)
    occupied_rooms = rng.integers(2, 40, size=n_rows)
    days_since_restock = rng.integers(0, 45, size=n_rows)

    effective_daily = daily_consumption * (0.85 + occupied_rooms / 80.0)
    days_to_stockout = np.clip(current_stock / np.maximum(1.0, effective_daily) + rng.normal(0, 0.9, size=n_rows), 0.2, 180.0)

    return pd.DataFrame({
        "current_stock": current_stock,
        "minimum_threshold": min_threshold,
        "daily_consumption_avg": np.round(daily_consumption, 2),
        "occupied_rooms": occupied_rooms,
        "days_since_restock": days_since_restock,
        "days_until_stockout": np.round(days_to_stockout, 2),
    })


def generate_equipment_risk_dataset(n_rows: int = 600, seed: int = 46) -> pd.DataFrame:
    rng = np.random.default_rng(seed)
    days_since_maint = rng.integers(1, 365, size=n_rows)
    days_to_due = rng.integers(-60, 120, size=n_rows)
    past_maint_count = rng.integers(0, 14, size=n_rows)
    total_downtime = rng.integers(0, 900, size=n_rows)
    condition_score = rng.integers(1, 6, size=n_rows)  # 5=EXCELLENT, 1=CRITICAL
    category_weight = rng.choice(list(EQUIPMENT_CATEGORY_RISK.values()), size=n_rows)

    risk_logit = (
        (days_since_maint - 120) * 0.014
        - days_to_due * 0.032
        + past_maint_count * 0.28
        + (total_downtime / 120.0) * 0.45
        + (4 - condition_score) * 0.95
        + (category_weight - 1.1) * 1.4
        + rng.normal(0, 0.55, size=n_rows)
    )
    prob = 1.0 / (1.0 + np.exp(-risk_logit))
    high_risk = (prob >= 0.50).astype(int)

    return pd.DataFrame({
        "days_since_last_maintenance": days_since_maint,
        "days_until_next_due": days_to_due,
        "past_maintenance_count": past_maint_count,
        "total_downtime_minutes": total_downtime,
        "condition_score": condition_score,
        "category_risk_weight": np.round(category_weight, 2),
        "maintenance_risk": high_risk,
    })


def generate_consumption_anomaly_dataset(n_rows: int = 500, seed: int = 47) -> pd.DataFrame:
    rng = np.random.default_rng(seed)
    occupancy_ratio = rng.uniform(0.35, 0.98, size=n_rows)
    daily_linen_changes = occupancy_ratio * 28.0 + rng.normal(0, 2.8, size=n_rows)
    daily_chemical_liters = occupancy_ratio * 16.0 + rng.normal(0, 1.8, size=n_rows)
    daily_waste_kg = occupancy_ratio * 42.0 + rng.normal(0, 4.5, size=n_rows)

    # Inject 8% true operational spikes/anomalies for contamination calibration
    n_anom = max(1, int(n_rows * 0.08))
    anom_idx = rng.choice(n_rows, size=n_anom, replace=False)
    daily_linen_changes[anom_idx] *= rng.uniform(1.8, 2.7, size=n_anom)
    daily_chemical_liters[anom_idx] *= rng.uniform(1.9, 3.0, size=n_anom)
    daily_waste_kg[anom_idx] *= rng.uniform(1.8, 2.8, size=n_anom)

    return pd.DataFrame({
        "occupancy_ratio": np.round(occupancy_ratio, 3),
        "daily_linen_changes": np.round(np.clip(daily_linen_changes, 1.0, 250.0), 2),
        "daily_chemical_liters": np.round(np.clip(daily_chemical_liters, 0.5, 180.0), 2),
        "daily_waste_kg": np.round(np.clip(daily_waste_kg, 1.0, 350.0), 2),
    })


def prepare_training_datasets(output_dir: Path | str | None = None) -> Dict[str, pd.DataFrame]:
    datasets = {
        "cleaning_workload": generate_cleaning_workload_dataset(),
        "ward_hygiene": generate_ward_hygiene_dataset(),
        "linen_demand": generate_linen_demand_dataset(),
        "inventory_forecast": generate_inventory_forecast_dataset(),
        "equipment_risk": generate_equipment_risk_dataset(),
        "consumption_anomaly": generate_consumption_anomaly_dataset(),
    }
    if output_dir is not None:
        out_path = Path(output_dir)
        out_path.mkdir(parents=True, exist_ok=True)
        for name, df in datasets.items():
            df.to_csv(out_path / f"{name}.csv", index=False)
    return datasets


def evaluate_data_sufficiency(payload: Dict[str, Any]) -> Tuple[bool, list[str]]:
    issues = []
    if len(payload.get("wards", [])) < 1:
        issues.append("At least 1 active ward record is required.")
    if int(payload.get("history_points_count", 0)) < 3:
        issues.append("Insufficient historical telemetry (< 3 hygiene/task log points) for trend calibration.")
    if len(payload.get("inventory_items", [])) < 1:
        issues.append("No consumable inventory SKUs available for depletion forecasting.")
    if len(payload.get("equipment_items", [])) < 1:
        issues.append("No medical equipment records available for maintenance risk scoring.")
    return (len(issues) == 0, issues)
