from fastapi.testclient import TestClient
from src.app import app

client = TestClient(app)


def test_predict_anomaly_normal_traffic():
    payload = {
        "tenantId": 1,
        "websiteId": 10,
        "backendId": 101,
        "rps": 15.0,
        "avgLatencyMs": 50.0,
        "p95LatencyMs": 75.0,
        "errorRatePercent": 0.5,
        "activeRequests": 2,
        "baselineRps": 15.0,
        "baselineLatencyMs": 50.0,
    }
    response = client.post("/predict/anomaly", json=payload)
    assert response.status_code == 200
    data = response.json()
    assert "isAnomaly" in data
    assert "anomalyScore" in data
    assert "severity" in data
    assert "explanation" in data
    assert data["modelVersion"] == "isolation-forest-1.0.0"


def test_predict_anomaly_severe_outlier():
    payload = {
        "tenantId": 1,
        "websiteId": 10,
        "backendId": 101,
        "rps": 350.0,
        "avgLatencyMs": 2500.0,
        "p95LatencyMs": 4000.0,
        "errorRatePercent": 85.0,
        "activeRequests": 250,
        "baselineRps": 10.0,
        "baselineLatencyMs": 40.0,
    }
    response = client.post("/predict/anomaly", json=payload)
    assert response.status_code == 200
    data = response.json()
    assert data["isAnomaly"] is True
    assert data["severity"] in ["HIGH", "CRITICAL"]
