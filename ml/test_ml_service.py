"""Automated verification for FastAPI ML service, trained models, and insufficient-data handling."""
import json
import subprocess
import sys
import time
import unittest
import urllib.request
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent


class TestMlPredictiveService(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.proc = subprocess.Popen(
            [sys.executable, "-m", "uvicorn", "app:app", "--host", "127.0.0.1", "--port", "8011"],
            cwd=str(BASE_DIR),
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
        )
        deadline = time.time() + 45
        while time.time() < deadline:
            try:
                with urllib.request.urlopen("http://127.0.0.1:8011/health", timeout=2) as resp:
                    if resp.status == 200:
                        return
            except Exception:
                time.sleep(0.5)
        cls.tearDownClass()
        raise RuntimeError("FastAPI ML test server failed to start")

    @classmethod
    def tearDownClass(cls) -> None:
        if getattr(cls, "proc", None):
            cls.proc.terminate()
            try:
                cls.proc.wait(timeout=5)
            except Exception:
                cls.proc.kill()

    def test_health_and_metrics(self) -> None:
        with urllib.request.urlopen("http://127.0.0.1:8011/health", timeout=5) as resp:
            data = json.loads(resp.read().decode("utf-8"))
        self.assertEqual(data["status"], "UP")
        self.assertGreaterEqual(len(data["models_loaded"]), 6)

        with urllib.request.urlopen("http://127.0.0.1:8011/metrics", timeout=5) as resp:
            metrics = json.loads(resp.read().decode("utf-8"))
        self.assertIn("cleaning_workload", metrics["models"])
        self.assertIn("equipment_maintenance_risk", metrics["models"])

    def test_comprehensive_prediction_and_insufficient_data_handling(self) -> None:
        # 1. Valid comprehensive payload
        payload = {
            "wards": [
                {
                    "wardId": 1,
                    "wardName": "ICU Wing A",
                    "wardType": "ICU",
                    "totalRoomsCount": 6,
                    "occupiedRoomsCount": 5,
                    "pendingCleaningTasks": 3,
                    "hygieneViolations": 2,
                    "cleaningCompletionRate": 81.0,
                    "linenAvailabilityRate": 88.0,
                    "equipmentReadinessRate": 90.0,
                    "maxWasteFillPct": 86.0,
                    "hygieneScore": 84.5,
                    "scoreDelta7d": -3.2,
                }
            ],
            "linen_summary": {
                "totalLinen": 18,
                "cleanCount": 4,
                "inLaundryCount": 6,
                "dueForChangeCount": 4,
                "avgWashCycles": 22.0,
                "totalBeds": 10,
                "occupiedBeds": 8,
                "criticalWardRatio": 0.6,
            },
            "inventory_items": [
                {
                    "itemId": 1,
                    "itemCode": "INV-GLV-NIT",
                    "itemName": "Nitrile Exam Gloves",
                    "currentStock": 18,
                    "minimumThreshold": 40,
                    "reorderQuantity": 120,
                    "dailyConsumptionAvg": 12.0,
                    "daysSinceRestock": 10,
                }
            ],
            "equipment_items": [
                {
                    "equipmentId": 1,
                    "equipmentCode": "EQ-VENT-01",
                    "name": "Hamilton Ventilator",
                    "category": "VENTILATOR",
                    "condition": "FAIR",
                    "daysSinceLastMaintenance": 195,
                    "daysUntilNextDue": -5,
                    "pastMaintenanceCount": 3,
                    "totalDowntimeMinutes": 140,
                }
            ],
            "consumption_telemetry": {
                "occupancyRatio": 0.6,
                "dailyLinenChanges": 48.0,
                "dailyChemicalLiters": 32.0,
                "dailyWasteKg": 95.0,
            },
            "history_points_count": 10,
        }
        req = urllib.request.Request(
            "http://127.0.0.1:8011/predict/comprehensive",
            data=json.dumps(payload).encode("utf-8"),
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        with urllib.request.urlopen(req, timeout=10) as resp:
            out = json.loads(resp.read().decode("utf-8"))
        self.assertEqual(out["mlServiceStatus"], "ONLINE")
        self.assertFalse(out["insufficientData"])
        self.assertEqual(len(out["cleaningWorkloadForecasts"]), 1)
        self.assertFalse(out["wardHygieneDeteriorationRisks"][0]["insufficientData"])
        self.assertGreater(len(out["optimizationRecommendations"]), 0)

        # 2. Insufficient history payload handled gracefully
        sparse_payload = {
            "wards": [{"wardId": 1, "wardName": "ICU", "wardType": "ICU"}],
            "linen_summary": {},
            "inventory_items": [],
            "equipment_items": [],
            "consumption_telemetry": {},
            "history_points_count": 1,
        }
        req2 = urllib.request.Request(
            "http://127.0.0.1:8011/predict/comprehensive",
            data=json.dumps(sparse_payload).encode("utf-8"),
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        with urllib.request.urlopen(req2, timeout=10) as resp2:
            out2 = json.loads(resp2.read().decode("utf-8"))
        self.assertTrue(out2["insufficientData"])
        self.assertTrue(out2["wardHygieneDeteriorationRisks"][0]["insufficientData"])
        self.assertTrue(out2["linenDemandForecast"]["insufficientData"])
        self.assertTrue(out2["consumptionAnomalyAnalysis"]["insufficientData"])


if __name__ == "__main__":
    unittest.main(verbosity=2)
