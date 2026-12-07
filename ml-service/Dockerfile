# Production Dockerfile for SmartLB-AI Python Workload Prediction & ML Service
FROM python:3.12-slim

# Install system dependencies including curl for health checks
RUN apt-get update && apt-get install -y --no-install-recommends \
    curl \
    && rm -rf /var/lib/apt/lists/*

# Create non-root dedicated service user
RUN groupadd -g 10002 mlgroup && \
    useradd -u 10002 -g mlgroup -s /bin/sh -m mluser

WORKDIR /app

# Cache dependencies
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

# Copy source code and artifact generation pipeline
COPY . .

# Run training pipeline to ensure baseline artifacts are pre-warmed
RUN python -m src.pipeline

# Grant ownership to non-root user
RUN chown -R mluser:mlgroup /app

USER mluser:mlgroup

ENV PORT=8000
ENV PYTHONUNBUFFERED=1

EXPOSE 8000

HEALTHCHECK --interval=20s --timeout=5s --start-period=10s --retries=3 \
  CMD curl -f http://localhost:8000/health || exit 1

# Bounded concurrency and graceful timeout handling
CMD ["uvicorn", "src.app:app", "--host", "0.0.0.0", "--port", "8000", "--workers", "2", "--limit-concurrency", "150", "--timeout-keep-alive", "30"]
