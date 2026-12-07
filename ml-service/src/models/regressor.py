"""
Machine learning regressors and evaluation metrics for workload prediction.
"""

from typing import Dict, Any, Tuple
import numpy as np
from sklearn.ensemble import RandomForestRegressor, HistGradientBoostingRegressor
from sklearn.metrics import mean_absolute_error, mean_squared_error, r2_score


def create_random_forest(random_state: int = 42, n_estimators: int = 100, max_depth: int = 10) -> RandomForestRegressor:
    """Create a reproducible Random Forest Regressor."""
    return RandomForestRegressor(
        n_estimators=n_estimators,
        max_depth=max_depth,
        random_state=random_state,
        n_jobs=-1,
    )


def create_gradient_boosting(random_state: int = 42, max_iter: int = 100) -> HistGradientBoostingRegressor:
    """Create a fast, reproducible Histogram Gradient Boosting Regressor."""
    return HistGradientBoostingRegressor(
        max_iter=max_iter,
        random_state=random_state,
    )


def evaluate_predictions(y_true: np.ndarray, y_pred: np.ndarray) -> Dict[str, float]:
    """
    Compute standard regression evaluation metrics.
    Ensures negative predictions are bounded to zero for physical rate validity.
    """
    y_pred_bounded = np.maximum(0.0, y_pred)

    mae = float(mean_absolute_error(y_true, y_pred_bounded))
    rmse = float(np.sqrt(mean_squared_error(y_true, y_pred_bounded)))
    r2 = float(r2_score(y_true, y_pred_bounded))

    # Safe MAPE calculation for non-zero ground truth
    non_zero = y_true > 0.01
    if np.any(non_zero):
        mape = float(np.mean(np.abs((y_true[non_zero] - y_pred_bounded[non_zero]) / y_true[non_zero])) * 100.0)
    else:
        mape = 0.0

    return {
        "mae": round(mae, 4),
        "rmse": round(rmse, 4),
        "r2": round(r2, 4),
        "mape_pct": round(mape, 2),
    }
