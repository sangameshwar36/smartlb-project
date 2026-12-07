"""
Unsupervised Anomaly Detection using Isolation Forest for SmartLB-AI Phase 5.4.
Analyzes multidimensional operational telemetry (RPS, latency, error rate, concurrency, deviations).
"""

import numpy as np
from sklearn.ensemble import IsolationForest


class AnomalyDetector:
    def __init__(self, contamination: float = 0.05, random_state: int = 42):
        self.contamination = contamination
        self.random_state = random_state
        self.model = IsolationForest(
            n_estimators=100,
            contamination=contamination,
            random_state=random_state,
            n_jobs=-1,
        )
        self.is_fitted = False
        self._fit_default_baseline()

    def _fit_default_baseline(self):
        """Fit with a synthetic baseline distribution of normal operational telemetry."""
        np.random.seed(self.random_state)
        n_samples = 500
        normal_rps = np.random.uniform(5.0, 30.0, n_samples)
        normal_latency = np.random.uniform(20.0, 150.0, n_samples)
        normal_p95 = normal_latency * np.random.uniform(1.2, 1.8, n_samples)
        normal_error_rate = np.random.uniform(0.0, 2.0, n_samples)
        normal_active = np.random.poisson(3, n_samples)
        normal_rps_dev = np.random.normal(0.0, 1.0, n_samples)
        normal_lat_dev = np.random.normal(0.0, 1.0, n_samples)

        X_normal = np.column_stack(
            [
                normal_rps,
                normal_latency,
                normal_p95,
                normal_error_rate,
                normal_active,
                normal_rps_dev,
                normal_lat_dev,
            ]
        )
        self.model.fit(X_normal)
        self.is_fitted = True

    def score(self, features: list[float]) -> tuple[bool, float, str]:
        """
        Score a telemetry vector.
        Returns: (is_anomaly, anomaly_score, severity)
        Score ranges from approx -0.5 (very anomalous) to +0.5 (normal).
        """
        X = np.array(features).reshape(1, -1)
        raw_score = float(self.model.decision_function(X)[0])
        is_anomaly = raw_score < 0.0

        if raw_score < -0.25:
            severity = "CRITICAL"
        elif raw_score < -0.15:
            severity = "HIGH"
        elif raw_score < 0.0:
            severity = "MEDIUM"
        else:
            severity = "LOW"

        return is_anomaly, raw_score, severity
