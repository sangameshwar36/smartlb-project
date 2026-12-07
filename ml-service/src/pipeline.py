"""
Training and evaluation pipeline for SmartLB-AI workload prediction.
Runs model selection against baselines, evaluates on test data, and saves artifacts.
"""

import os
import json
from datetime import datetime, timezone
from typing import Dict, Any, Tuple
import joblib
import pandas as pd

from src.synthetic_generator import generate_synthetic_workload
from src.dataset import build_workload_features, chronological_split, extract_features_and_target, FEATURE_COLUMNS
from src.models.baselines import LastObservationBaseline, MovingAverageBaseline
from src.models.regressor import create_gradient_boosting, create_random_forest, evaluate_predictions

ARTIFACTS_DIR = os.path.join(os.path.dirname(os.path.dirname(__file__)), "artifacts")


def run_training_pipeline(
    days: int = 7,
    interval_seconds: int = 60,
    random_seed: int = 42,
    artifacts_dir: str = ARTIFACTS_DIR,
) -> Dict[str, Any]:
    """
    Execute end-to-end training, model selection, evaluation, and artifact saving.
    """
    os.makedirs(artifacts_dir, exist_ok=True)

    print("=" * 60)
    print("SMARTLB-AI WORKLOAD PREDICTION TRAINING PIPELINE")
    print("=" * 60)

    # 1. Generate / Ingest Telemetry Dataset
    print(f"Generating synthetic training workload ({days} days, {interval_seconds}s intervals)...")
    raw_df = generate_synthetic_workload(days=days, interval_seconds=interval_seconds, random_seed=random_seed)
    print(f"Total raw observations: {len(raw_df)}")

    # 2. Build Features
    feature_df = build_workload_features(raw_df)
    print(f"Engineered samples: {len(feature_df)}")

    # 3. Chronological Split (70% Train, 15% Val, 15% Test)
    train_df, val_df, test_df = chronological_split(feature_df, train_ratio=0.70, val_ratio=0.15)
    print(f"Chronological Split -> Train: {len(train_df)}, Val: {len(val_df)}, Test: {len(test_df)}")

    X_train, y_train = extract_features_and_target(train_df)
    X_val, y_val = extract_features_and_target(val_df)
    X_test, y_test = extract_features_and_target(test_df)

    # 4. Train and Evaluate Candidate Models on Validation Set
    models = {
        "LastObservationBaseline": LastObservationBaseline(),
        "MovingAverageBaseline": MovingAverageBaseline(),
        "HistGradientBoosting": create_gradient_boosting(random_state=random_seed),
        "RandomForest": create_random_forest(random_state=random_seed),
    }

    comparison_results = {}
    best_model_name = None
    best_val_mae = float("inf")

    print("\nModel Evaluation on Validation Set:")
    print("-" * 60)
    for name, model in models.items():
        if hasattr(model, "fit"):
            model.fit(X_train, y_train)

        val_preds = model.predict(X_val)
        val_metrics = evaluate_predictions(y_val, val_preds)
        comparison_results[name] = val_metrics
        print(f"[{name:25s}] MAE: {val_metrics['mae']:7.4f} | RMSE: {val_metrics['rmse']:7.4f} | R2: {val_metrics['r2']:7.4f}")

        # Baselines are not selected as production ML models, but serve as benchmarks
        if name not in ("LastObservationBaseline", "MovingAverageBaseline"):
            if val_metrics["mae"] < best_val_mae:
                best_val_mae = val_metrics["mae"]
                best_model_name = name

    print("-" * 60)
    print(f"Selected Best Machine Learning Model: {best_model_name} (Validation MAE: {best_val_mae:.4f})")

    best_model = models[best_model_name]

    # 5. Final Evaluation on Hold-Out Test Set
    test_preds = best_model.predict(X_test)
    test_metrics = evaluate_predictions(y_test, test_preds)
    print(f"\nFinal Test Set Performance for {best_model_name}:")
    print(f"  MAE:  {test_metrics['mae']:.4f}")
    print(f"  RMSE: {test_metrics['rmse']:.4f}")
    print(f"  R2:   {test_metrics['r2']:.4f}")

    # 6. Save Model Artifact and Metadata
    model_path = os.path.join(artifacts_dir, "workload_model.joblib")
    metadata_path = os.path.join(artifacts_dir, "model_metadata.json")

    joblib.dump(best_model, model_path)

    metadata = {
        "model_version": "1.0.0",
        "algorithm": best_model_name,
        "trained_at": datetime.now(timezone.utc).isoformat(),
        "feature_columns": FEATURE_COLUMNS,
        "dataset_info": {
            "is_synthetic": True,
            "days": days,
            "interval_seconds": interval_seconds,
            "train_samples": len(train_df),
            "val_samples": len(val_df),
            "test_samples": len(test_df),
            "train_start": train_df["timestamp"].iloc[0],
            "train_end": train_df["timestamp"].iloc[-1],
        },
        "validation_comparison": comparison_results,
        "test_metrics": test_metrics,
    }

    with open(metadata_path, "w") as f:
        json.dump(metadata, f, indent=2)

    print(f"\nArtifacts saved to {artifacts_dir}:")
    print(f"  - Model: {model_path}")
    print(f"  - Metadata: {metadata_path}")
    print("=" * 60)

    return metadata


if __name__ == "__main__":
    run_training_pipeline()
