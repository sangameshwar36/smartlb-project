"""
Unit & Integration Tests for Model Registry, Drift Detection, and Online Retraining.
Designed with standard library `unittest` to run deterministically with or without pytest CLI.
"""

import unittest
from src.registry import ModelRegistry, DriftDetector, ModelEntry


class DummyPredictor:
    def __init__(self, offset: float = 0.0):
        self.offset = offset

    def predict(self, X):
        return [10.0 + self.offset]


class TestDriftDetector(unittest.TestCase):
    def setUp(self):
        self.detector = DriftDetector(window_size=20, drift_threshold_mae=3.0, baseline_mae=1.5)

    def test_healthy_drift_evaluation(self):
        # Record observations with small errors (0.5 to 1.5)
        for i in range(15):
            self.detector.record(predicted=10.0, actual=10.5)

        eval_result = self.detector.evaluate()
        self.assertFalse(eval_result["driftDetected"])
        self.assertEqual(eval_result["status"], "HEALTHY")
        self.assertAlmostEqual(eval_result["currentMae"], 0.5, places=2)
        self.assertEqual(eval_result["sampleCount"], 15)

    def test_drift_detected_when_mae_exceeds_threshold(self):
        # Record observations with large errors (e.g. predicted 10.0, actual 15.0 -> MAE 5.0 > 3.0)
        for i in range(10):
            self.detector.record(predicted=10.0, actual=15.0)

        eval_result = self.detector.evaluate()
        self.assertTrue(eval_result["driftDetected"])
        self.assertEqual(eval_result["status"], "MODEL_DRIFT_DETECTED")
        self.assertAlmostEqual(eval_result["currentMae"], 5.0, places=2)
        self.assertGreater(eval_result["driftRatio"], 2.0)

    def test_psi_calculation(self):
        # Actuals following baseline distribution
        actuals = [12.0, 18.0, 22.0, 28.0, 32.0]
        psi = self.detector.calculate_psi(actuals)
        self.assertIsInstance(psi, float)
        self.assertGreaterEqual(psi, 0.0)


class TestModelRegistry(unittest.TestCase):
    def setUp(self):
        self.registry = ModelRegistry()
        self.model_active = self.registry.register(
            model_id="v1-active",
            algorithm="ArimaBaseline",
            version="1.0.0",
            status="ACTIVE",
            model_instance=DummyPredictor(0.0),
            metrics={"mae": 1.5},
        )
        self.model_shadow = self.registry.register(
            model_id="v2-shadow",
            algorithm="RfEnsemble",
            version="2.0.0",
            status="SHADOW",
            model_instance=DummyPredictor(1.0),
            metrics={"mae": 1.1},
        )

    def test_initial_state(self):
        active = self.registry.get_active()
        shadow = self.registry.get_shadow()
        self.assertIsNotNone(active)
        self.assertIsNotNone(shadow)
        self.assertEqual(active.model_id, "v1-active")
        self.assertEqual(shadow.model_id, "v2-shadow")

    def test_retrain_online_registers_shadow_without_altering_active(self):
        original_active = self.registry.get_active()

        new_shadow = self.registry.retrain_online(algorithm="OnlineRegressorTest")
        self.assertEqual(new_shadow.status, "SHADOW")

        # Active model must remain unchanged
        current_active = self.registry.get_active()
        self.assertEqual(current_active.model_id, original_active.model_id)
        self.assertEqual(current_active.status, "ACTIVE")

        # Shadow model is now the newly retrained model
        current_shadow = self.registry.get_shadow()
        self.assertEqual(current_shadow.model_id, new_shadow.model_id)

    def test_promote_shadow_to_active(self):
        promoted = self.registry.promote_shadow("v2-shadow")
        self.assertEqual(promoted.status, "ACTIVE")
        self.assertEqual(self.registry.get_active().model_id, "v2-shadow")

        # Prior active model must be retired
        old_active = self.registry.models["v1-active"]
        self.assertEqual(old_active.status, "RETIRED")

    def test_rollback_to_retired(self):
        # Promote shadow first, retiring v1-active
        self.registry.promote_shadow("v2-shadow")

        # Rollback back to v1-active
        rolled_back = self.registry.rollback("v1-active")
        self.assertEqual(rolled_back.model_id, "v1-active")
        self.assertEqual(rolled_back.status, "ACTIVE")
        self.assertEqual(self.registry.models["v2-shadow"].status, "RETIRED")


if __name__ == "__main__":
    unittest.main()
