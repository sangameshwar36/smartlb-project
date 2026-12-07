"""
Synthetic Workload Generator for SmartLB-AI Phase 5.2.

Generates statistically grounded, explicitly labeled synthetic telemetry
for training and evaluating time-series workload prediction models.
Models diurnal patterns, weekly cycles, burst events, and operational noise.
"""

from datetime import datetime, timedelta, timezone
from typing import List, Dict, Any, Optional
import numpy as np
import pandas as pd


def generate_synthetic_workload(
    tenant_id: int = 1,
    website_id: int = 100,
    days: int = 7,
    interval_seconds: int = 60,
    base_rps: float = 10.0,
    daily_amplitude: float = 8.0,
    weekly_amplitude: float = 4.0,
    burst_probability: float = 0.01,
    burst_multiplier: float = 3.0,
    noise_std: float = 1.0,
    random_seed: int = 42,
    start_time: Optional[datetime] = None,
) -> pd.DataFrame:
    """
    Generate synthetic website-level time-series request rates.

    Parameters:
        tenant_id: Tenant ID owning the website
        website_id: Website identifier
        days: Duration in days
        interval_seconds: Aggregation interval (default 60s)
        base_rps: Minimum baseline request rate
        daily_amplitude: Magnitude of daily sine curve
        weekly_amplitude: Magnitude of weekday vs weekend variation
        burst_probability: Probability of flash burst event per interval
        burst_multiplier: Load multiplier during burst events
        noise_std: Standard deviation of additive Gaussian noise
        random_seed: Seed for deterministic reproducibility
        start_time: Starting timestamp (defaults to UTC 7 days ago)

    Returns:
        DataFrame containing chronological, labeled synthetic telemetry.
    """
    rng = np.random.RandomState(random_seed)

    if start_time is None:
        start_time = datetime.now(timezone.utc) - timedelta(days=days)

    total_steps = int((days * 86400) / interval_seconds)
    timestamps = [start_time + timedelta(seconds=i * interval_seconds) for i in range(total_steps)]

    records: List[Dict[str, Any]] = []

    for i, ts in enumerate(timestamps):
        # Minute of day in [0, 1440)
        minute_of_day = ts.hour * 60 + ts.minute
        # Day of week in [0, 6] (Monday = 0)
        day_of_week = ts.weekday()

        # 1. Diurnal cycle (peak around 14:00 UTC, trough around 02:00 UTC)
        # Shift angle so peak is at ~14h (840 minutes)
        diurnal_angle = 2.0 * np.pi * (minute_of_day - 120) / 1440.0
        diurnal_component = daily_amplitude * np.sin(diurnal_angle)

        # 2. Weekly cycle (weekdays higher than weekend)
        weekly_factor = 1.0 if day_of_week < 5 else 0.65
        weekly_component = weekly_amplitude * (weekly_factor - 0.8)

        # 3. Random noise
        noise = rng.normal(0, noise_std)

        # 4. Flash surge / burst
        is_burst = rng.random() < burst_probability
        burst_factor = burst_multiplier if is_burst else 1.0

        # Calculate requests per second
        raw_rps = (base_rps + diurnal_component + weekly_component + noise) * burst_factor
        rps = max(0.1, float(raw_rps))

        total_requests = int(np.round(rps * interval_seconds))
        avg_latency = float(max(10.0, 20.0 + (rps * 1.5) + rng.normal(0, 2.0)))
        error_rate_pct = float(min(100.0, max(0.0, (0.2 + (0.05 * rps if is_burst else 0.0) + rng.normal(0, 0.1)))))

        records.append({
            "timestamp": ts.isoformat(),
            "tenant_id": tenant_id,
            "website_id": website_id,
            "requests_per_sec": round(rps, 2),
            "total_requests": total_requests,
            "avg_latency_ms": round(avg_latency, 2),
            "error_rate_pct": round(error_rate_pct, 2),
            "hour_of_day": ts.hour,
            "day_of_week": day_of_week,
            "is_burst": is_burst,
            "is_synthetic": True,
        })

    df = pd.DataFrame(records)
    # Ensure strict chronological ordering
    df["timestamp_dt"] = pd.to_datetime(df["timestamp"])
    df = df.sort_values("timestamp_dt").reset_index(drop=True)
    df = df.drop(columns=["timestamp_dt"])
    return df
