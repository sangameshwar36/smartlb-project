#!/usr/bin/env python3
"""
SmartLB-AI Automated Concurrency & Benchmark Test Runner.
Executes load and stress tests against target endpoints without external dependencies.
Measures: Requests/sec, Latency Percentiles (P50, P90, P95, P99), and Error Rates.
"""

import sys
import time
import urllib.request
import urllib.error
import concurrent.futures
from typing import List, Dict

def percentile(values: List[float], p: float) -> float:
    if not values:
        return 0.0
    sorted_v = sorted(values)
    k = (len(sorted_v) - 1) * (p / 100.0)
    f = int(k)
    c = min(f + 1, len(sorted_v) - 1)
    d = k - f
    return sorted_v[f] + (sorted_v[c] - sorted_v[f]) * d

def execute_load_test(target_url: str, concurrency: int = 10, total_requests: int = 100) -> Dict:
    print(f"=================================================================")
    print(f"SmartLB-AI Performance Benchmark: {target_url}")
    print(f"Concurrency: {concurrency} workers | Total Requests: {total_requests}")
    print(f"=================================================================")

    latencies: List[float] = []
    success_count = 0
    failure_count = 0

    def single_request(_: int):
        t0 = time.perf_counter()
        try:
            req = urllib.request.Request(
                target_url,
                headers={"User-Agent": "SmartLB-Benchmark-Runner/1.0"}
            )
            with urllib.request.urlopen(req, timeout=5) as resp:
                status = resp.status
                latency_ms = (time.perf_counter() - t0) * 1000.0
                return status, latency_ms
        except urllib.error.HTTPError as e:
            latency_ms = (time.perf_counter() - t0) * 1000.0
            return e.code, latency_ms
        except Exception:
            latency_ms = (time.perf_counter() - t0) * 1000.0
            return 0, latency_ms

    wall_start = time.perf_counter()
    with concurrent.futures.ThreadPoolExecutor(max_workers=concurrency) as executor:
        results = list(executor.map(single_request, range(total_requests)))
    total_duration = time.perf_counter() - wall_start

    for status, lat in results:
        latencies.append(lat)
        if 200 <= status < 400:
            success_count += 1
        else:
            failure_count += 1

    rps = total_requests / total_duration if total_duration > 0 else 0.0
    p50 = percentile(latencies, 50.0)
    p90 = percentile(latencies, 90.0)
    p95 = percentile(latencies, 95.0)
    p99 = percentile(latencies, 99.0)
    avg_lat = sum(latencies) / len(latencies) if latencies else 0.0
    error_rate = (failure_count / total_requests * 100.0) if total_requests > 0 else 0.0

    print(f"Total Duration:     {total_duration:.3f} s")
    print(f"Throughput:         {rps:.2f} req/s")
    print(f"Successful Reqs:    {success_count}")
    print(f"Failed Reqs:        {failure_count}")
    print(f"Error Rate:         {error_rate:.2f}%")
    print(f"Average Latency:    {avg_lat:.2f} ms")
    print(f"P50 (Median):       {p50:.2f} ms")
    print(f"P90 Latency:        {p90:.2f} ms")
    print(f"P95 Latency:        {p95:.2f} ms")
    print(f"P99 Tail Latency:   {p99:.2f} ms")
    print(f"=================================================================")

    return {
        "duration_s": total_duration,
        "rps": rps,
        "success": success_count,
        "failures": failure_count,
        "error_rate_pct": error_rate,
        "p50_ms": p50,
        "p90_ms": p90,
        "p95_ms": p95,
        "p99_ms": p99,
    }

if __name__ == "__main__":
    url = sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8080/actuator/health"
    conc = int(sys.argv[2]) if len(sys.argv) > 2 else 10
    total = int(sys.argv[3]) if len(sys.argv) > 3 else 100
    execute_load_test(url, conc, total)

