# SmartLB-AI Machine Learning Service (Phase 5.2)

Workload forecasting and predictive traffic analysis microservice for SmartLB-AI Load Balancer.

## Architecture

```
Java Spring Boot Backend (Intelligent Routing)
             │
             │ HTTP POST /predict/workload (Timeout <= 1s, Cached)
             ▼
FastAPI Prediction Service (:8000)
             │
      ┌──────┴──────┐
      ▼             ▼
Trained Model   Fallback Baseline
(HistGradient)  (Moving Average)
```

## Setup & Running Locally

### 1. Install dependencies
```bash
pip install -r requirements.txt
```

### 2. Train and evaluate models
```bash
python -m src.pipeline
```

### 3. Run unit tests
```bash
pytest
```

### 4. Start the HTTP service
```bash
uvicorn src.app:app --host 0.0.0.0 --port 8000 --reload
```

## API Endpoints

- `GET /health`: Health check and model metadata.
- `POST /predict/workload`: Predict future request rate (RPS) for a tenant/website.

## Docker Build
```bash
docker build -t smartlb-ml-service:latest .
docker run -p 8000:8000 smartlb-ml-service:latest
```
