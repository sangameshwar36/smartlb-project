# SmartLB-AI: Performance & Stress Testing Guide

## 1. Overview
This guide provides instructions for benchmarking and stress testing SmartLB-AI.
Testing validates throughput (RPS), tail latency percentiles ($P_{50}, P_{90}, P_{95}, P_{99}$), and self-healing under simulated backend failure.

---

## 2. Load Testing Suites

Four test profiles are provided under `load-tests/`:

| Scenario | File | Description | Target Profile |
|---|---|---|---|
| **Smoke Test** | `smoke-test.js` | Baseline sanity check | 5 VUs, 30s |
| **Load Test** | `load-test.js` | Sustained concurrent load | Ramp to 50 VUs, 2m |
| **Stress & Spike** | `stress-spike-test.js` | Sudden burst traffic | 10 $\rightarrow$ 150 VUs in 10s |
| **Fault Recovery** | `backend-failure-recovery-test.js` | Backend degradation & circuit break | 20 VUs under fault injection |

---

## 3. Running Load Tests

### Option A: Using k6 (Recommended)
```bash
# Run all test scenarios
./load-tests/run-load-tests.sh http://localhost:8080 all

# Run specific scenario
./load-tests/run-load-tests.sh http://localhost:8080 load
```

### Option B: Using Native Python Runner (No k6 required)
```bash
# Syntax: python3 load-tests/runner.py <target_url> <concurrency> <total_requests>
python3 load-tests/runner.py http://localhost:8080/actuator/health 20 200
```

---

## 4. Key Performance Targets
- **Median ($P_{50}$) Latency**: $< 20\text{ ms}$ for cached proxy routes.
- **Tail ($P_{95}$) Latency**: $< 150\text{ ms}$ under normal load ($50\text{ VUs}$).
- **Peak Burst ($P_{99}$) Latency**: $< 500\text{ ms}$ during $150\text{ VU}$ spikes.
- **Error Rate**: $< 1\%$ non-429 responses.

