"""
Unit tests for baseline models, ML regressors, and evaluation metrics.
"""

import numpy as np
import pytest

from src.models.baselines import LastObservationBaseline, MovingAverageBaseline
from src.models.regressor import create_gradient_boosting, evaluate_predictions


def test_last_observation_baseline():
    baseline = LastObservationBaseline(lag_idx=0)
    # X with 3 samples, 5 features each. lag_1 is first column.
    X = np.array([
        [10.0, 9.0, 8.0, 7.0, 6.0],
        [15.5, 14.0, 13.0, 12.0, 11.0],
        [20.2, 19.0, 18.0, 17.0, 16.0],
    ])
    preds = baseline.predict(X)
    assert np.allclose(preds, [10.0, 15.5, 20.2])


def test_moving_average_baseline():
    baseline = MovingAverageBaseline(num_lags=3)
    X = np.array([
        [10.0, 12.0, 14.0, 50.0, 50.0],
        [3.0, 6.0, 9.0, 50.0, 50.0],
    ])
    preds = baseline.predict(X)
    # Average of first 3 elements
    assert np.allclose(preds, [12.0, 6.0])


def test_gradient_boosting_training_and_evaluation():
    X = np.random.RandomState(42).uniform(5.0, 25.0, size=(100, 10))
    # Target is correlated with lag_1 (col 0) + noise
    y = X[:, 0] * 1.1 + np.random.RandomState(42).normal(0, 0.5, size=100)

    model = create_gradient_boosting(random_state=42, max_iter=20)
    model.fit(X[:80], y[:80])

    preds = model.predict(X[80:])
    metrics = evaluate_predictions(y[80:], preds)

    assert "mae" in metrics
    assert "rmse" in metrics
    assert "r2" in metrics
    assert metrics["mae"] >= 0
    assert metrics["rmse"] >= 0
    assert metrics["r2"] > 0.5  # Model captures the underlying trend
