"""
Integration tests for FastAPI endpoints (/health and /predict/workload).
"""

from fastapi.testclient import TestClient
from src.app import app

client = TestClient(app)


def test_health_endpoint():
    response = client.get("/health")
    assert response.status_code == 200
    data = response.json()
    assert data["status"] == "UP"
    assert "version" in data
    assert data["modelLoaded"] is True
    assert "algorithm" in data


def test_predict_workload_valid_request():
    payload = {
        "tenantId": 10,
        "websiteId": 100,
        "recentRequestRates": [10.5, 12.0, 13.5, 15.0, 18.2],
        "hourOfDay": 14,
        "dayOfWeek": 2,
    }
    response = client.post("/predict/workload", json=payload)
    assert response.status_code == 200
    data = response.json()
    assert data["tenantId"] == 10
    assert data["websiteId"] == 100
    assert data["predictedRequestRate"] >= 0.0
    assert data["confidenceLower"] <= data["confidenceUpper"]
    assert isinstance(data["surgeDetected"], bool)
    assert "predictedAt" in data
    assert "expiresAt" in data
    assert "modelVersion" in data


def test_predict_workload_few_samples_padding():
    # Only 2 samples provided, should be automatically padded and succeed
    payload = {
        "tenantId": 5,
        "websiteId": 50,
        "recentRequestRates": [8.0, 9.5],
    }
    response = client.post("/predict/workload", json=payload)
    assert response.status_code == 200
    data = response.json()
    assert data["predictedRequestRate"] >= 0.0


def test_predict_workload_invalid_tenant():
    # tenantId must be > 0
    payload = {
        "tenantId": 0,
        "websiteId": 100,
        "recentRequestRates": [10.0],
    }
    response = client.post("/predict/workload", json=payload)
    assert response.status_code == 422  # Validation error


def test_predict_workload_empty_rates():
    payload = {
        "tenantId": 1,
        "websiteId": 1,
        "recentRequestRates": [],
    }
    response = client.post("/predict/workload", json=payload)
    assert response.status_code == 422
