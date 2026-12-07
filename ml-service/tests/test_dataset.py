"""
Unit tests for dataset generation, feature engineering, and temporal splitting.
"""

import pandas as pd
import numpy as np
import pytest

from src.synthetic_generator import generate_synthetic_workload
from src.dataset import build_workload_features, chronological_split, extract_features_and_target, FEATURE_COLUMNS, TARGET_COLUMN


def test_synthetic_generator_schema_and_ordering():
    df = generate_synthetic_workload(days=2, interval_seconds=60, random_seed=123)

    assert not df.empty
    assert len(df) == 2 * 1440
    assert "timestamp" in df.columns
    assert "requests_per_sec" in df.columns
    assert "is_synthetic" in df.columns
    assert df["is_synthetic"].all()

    # Verify chronological ordering
    dt_series = pd.to_datetime(df["timestamp"])
    assert dt_series.is_monotonic_increasing

    # Verify non-negative rates
    assert (df["requests_per_sec"] >= 0).all()


def test_build_workload_features_shape_and_lags():
    df = generate_synthetic_workload(days=1, interval_seconds=60, random_seed=42)
    feat_df = build_workload_features(df)

    assert not feat_df.empty
    for col in FEATURE_COLUMNS:
        assert col in feat_df.columns

    assert TARGET_COLUMN in feat_df.columns
    assert not feat_df[FEATURE_COLUMNS].isna().any().any()
    assert not feat_df[TARGET_COLUMN].isna().any()

    # Verify lag_1 equals previous row's request rate
    # For index 1 in feat_df, lag_1 should equal request rate of the preceding step
    assert feat_df["lag_1"].iloc[1] == pytest.approx(df["requests_per_sec"].iloc[5], abs=0.01)


def test_chronological_split_no_leakage():
    df = generate_synthetic_workload(days=2, interval_seconds=60, random_seed=42)
    feat_df = build_workload_features(df)

    train, val, test = chronological_split(feat_df, train_ratio=0.7, val_ratio=0.15)

    assert len(train) + len(val) + len(test) == len(feat_df)

    train_max_ts = pd.to_datetime(train["timestamp"]).max()
    val_min_ts = pd.to_datetime(val["timestamp"]).min()
    val_max_ts = pd.to_datetime(val["timestamp"]).max()
    test_min_ts = pd.to_datetime(test["timestamp"]).min()

    # Strict chronological boundary check
    assert train_max_ts <= val_min_ts
    assert val_max_ts <= test_min_ts
