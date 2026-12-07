"""
Dataset creation and feature engineering for workload prediction in SmartLB-AI.
Constructs supervised time-series regression samples while preventing data leakage.
"""

from typing import Tuple, List, Optional
import numpy as np
import pandas as pd

FEATURE_COLUMNS = [
    "lag_1",
    "lag_2",
    "lag_3",
    "lag_4",
    "lag_5",
    "rolling_mean_3",
    "rolling_mean_5",
    "trend",
    "hour_of_day",
    "day_of_week",
]

TARGET_COLUMN = "target_rps"


def build_workload_features(
    df: pd.DataFrame,
    rate_col: str = "requests_per_sec",
    target_horizon: int = 1,
) -> pd.DataFrame:
    """
    Build supervised feature columns from a chronological time-series DataFrame.

    Parameters:
        df: DataFrame containing at least ['timestamp', rate_col, 'hour_of_day', 'day_of_week']
        rate_col: Column name containing request rate
        target_horizon: Steps ahead to forecast (default 1 step ahead)

    Returns:
        DataFrame with feature columns and TARGET_COLUMN, with NaNs dropped chronologically.
    """
    if df.empty:
        raise ValueError("Cannot construct features from an empty DataFrame")

    work_df = df.copy()

    # Verify chronological sorting
    if "timestamp" in work_df.columns:
        work_df["_dt"] = pd.to_datetime(work_df["timestamp"])
        if not work_df["_dt"].is_monotonic_increasing:
            work_df = work_df.sort_values("_dt").reset_index(drop=True)
        work_df = work_df.drop(columns=["_dt"])

    series = work_df[rate_col].astype(float)

    # 1. Autoregressive lags
    work_df["lag_1"] = series.shift(1)
    work_df["lag_2"] = series.shift(2)
    work_df["lag_3"] = series.shift(3)
    work_df["lag_4"] = series.shift(4)
    work_df["lag_5"] = series.shift(5)

    # 2. Moving averages
    work_df["rolling_mean_3"] = series.shift(1).rolling(window=3).mean()
    work_df["rolling_mean_5"] = series.shift(1).rolling(window=5).mean()

    # 3. Short-term trend
    work_df["trend"] = work_df["lag_1"] - work_df["lag_3"]

    # 4. Contextual temporal features
    if "hour_of_day" not in work_df.columns and "timestamp" in work_df.columns:
        dt_series = pd.to_datetime(work_df["timestamp"])
        work_df["hour_of_day"] = dt_series.dt.hour
        work_df["day_of_week"] = dt_series.dt.dayofweek

    # 5. Target variable: request rate at horizon h ahead
    work_df[TARGET_COLUMN] = series.shift(-target_horizon + 1)

    # Drop warm-up rows (first 5) and tail rows that have no future target
    clean_df = work_df.dropna(subset=FEATURE_COLUMNS + [TARGET_COLUMN]).reset_index(drop=True)

    return clean_df


def chronological_split(
    df: pd.DataFrame,
    train_ratio: float = 0.70,
    val_ratio: float = 0.15,
) -> Tuple[pd.DataFrame, pd.DataFrame, pd.DataFrame]:
    """
    Split time-series data chronologically without random shuffling to prevent data leakage.

    Parameters:
        df: Supervised dataset
        train_ratio: Fraction for training
        val_ratio: Fraction for validation (remainder is test set)

    Returns:
        (train_df, val_df, test_df)
    """
    n = len(df)
    if n < 20:
        raise ValueError(f"Insufficient samples for chronological split: {n}")

    train_end = int(n * train_ratio)
    val_end = int(n * (train_ratio + val_ratio))

    train_df = df.iloc[:train_end].copy().reset_index(drop=True)
    val_df = df.iloc[train_end:val_end].copy().reset_index(drop=True)
    test_df = df.iloc[val_end:].copy().reset_index(drop=True)

    return train_df, val_df, test_df


def extract_features_and_target(
    df: pd.DataFrame
) -> Tuple[np.ndarray, np.ndarray]:
    """
    Extract numpy arrays (X, y) conforming to FEATURE_COLUMNS and TARGET_COLUMN.
    """
    X = df[FEATURE_COLUMNS].to_numpy(dtype=np.float64)
    y = df[TARGET_COLUMN].to_numpy(dtype=np.float64)
    return X, y
