"""
Baseline forecasting models for workload prediction.
Provides benchmarks to prove machine learning models deliver measurable value.
"""

from typing import Optional
import numpy as np


class LastObservationBaseline:
    """
    Naive persistence forecast baseline.
    Predicts that future request rate equals the most recent observed rate (lag_1).
    """

    def __init__(self, lag_idx: int = 0) -> None:
        self.lag_idx = lag_idx
        self.name = "LastObservationBaseline"

    def fit(self, X: np.ndarray, y: Optional[np.ndarray] = None) -> "LastObservationBaseline":
        return self

    def predict(self, X: np.ndarray) -> np.ndarray:
        if X.ndim == 1:
            X = X.reshape(1, -1)
        return X[:, self.lag_idx].copy()


class MovingAverageBaseline:
    """
    Moving-average baseline.
    Predicts future rate as the average of recent lagged observations (lag_1 to lag_5).
    """

    def __init__(self, num_lags: int = 5) -> None:
        self.num_lags = num_lags
        self.name = f"MovingAverageBaseline(k={num_lags})"

    def fit(self, X: np.ndarray, y: Optional[np.ndarray] = None) -> "MovingAverageBaseline":
        return self

    def predict(self, X: np.ndarray) -> np.ndarray:
        if X.ndim == 1:
            X = X.reshape(1, -1)
        # Average across first num_lags columns
        return np.mean(X[:, :self.num_lags], axis=1)
