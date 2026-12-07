package com.smartlb.smartlb_ai.service.canary;

import com.smartlb.smartlb_ai.dto.canary.CanaryEvaluationResponse;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Controller service for live canary deployments, automated health threshold evaluation,
 * and automated zero-downtime rollback triggering.
 *
 * <p>Enforces automated rollback gates:
 * <ul>
 *   <li>HTTP 5xx error rate delta > 0.5% triggers automatic abort</li>
 *   <li>P99 latency regression > 25% over baseline triggers automatic abort</li>
 *   <li>Circuit breaker trip spikes trigger automatic abort</li>
 * </ul>
 */
@Service
@Slf4j
public class CanaryEvaluationService {

    public static final double MAX_ERROR_RATE_DELTA = 0.5; // percentage points
    public static final double MAX_LATENCY_REGRESSION_PCT = 25.0; // percent

    private final AuditLoggingService auditLoggingService;

    private final AtomicReference<String> status = new AtomicReference<>("IDLE");
    private final AtomicInteger currentWeight = new AtomicInteger(0);
    private final AtomicReference<String> canaryVersion = new AtomicReference<>("v1.1.0-canary");
    private final AtomicReference<String> stableVersion = new AtomicReference<>("v1.0.0");

    private volatile double baselineErrorRate = 0.05;
    private volatile double canaryErrorRate = 0.05;
    private volatile double baselineP99LatencyMs = 45.0;
    private volatile double canaryP99LatencyMs = 46.0;
    private final AtomicBoolean circuitBreakerTripped = new AtomicBoolean(false);
    private final AtomicReference<String> abortReason = new AtomicReference<>(null);
    private final AtomicReference<Instant> lastEvaluatedAt = new AtomicReference<>(Instant.now());

    @Autowired
    public CanaryEvaluationService(@Autowired(required = false) AuditLoggingService auditLoggingService) {
        this.auditLoggingService = auditLoggingService;
    }

    public synchronized void startCanary(String version, int initialWeight) {
        canaryVersion.set(version);
        currentWeight.set(Math.max(1, Math.min(initialWeight, 100)));
        status.set("IN_PROGRESS");
        abortReason.set(null);
        circuitBreakerTripped.set(false);
        canaryErrorRate = baselineErrorRate;
        canaryP99LatencyMs = baselineP99LatencyMs;
        lastEvaluatedAt.set(Instant.now());

        recordAudit("CANARY_DEPLOYMENT_STARTED", AuditStatus.SUCCESS,
                Map.of("version", version, "weight", currentWeight.get()));

        log.info("Canary deployment initiated for version={} at weight={}%", version, currentWeight.get());
    }

    public synchronized CanaryEvaluationResponse evaluateCanary(
            double currentCanaryErrorRate,
            double currentCanaryP99LatencyMs,
            boolean isCircuitBreakerTripped
    ) {
        this.canaryErrorRate = currentCanaryErrorRate;
        this.canaryP99LatencyMs = currentCanaryP99LatencyMs;
        this.circuitBreakerTripped.set(isCircuitBreakerTripped);
        this.lastEvaluatedAt.set(Instant.now());

        double errorDelta = canaryErrorRate - baselineErrorRate;
        double latencyRegression = ((canaryP99LatencyMs - baselineP99LatencyMs) / baselineP99LatencyMs) * 100.0;

        // 1. Threshold Check: Error Rate Delta > 0.5%
        if (errorDelta > MAX_ERROR_RATE_DELTA) {
            String reason = String.format("HTTP 5xx error rate delta breach: %.2f%% delta exceeds threshold of %.2f%%",
                    errorDelta, MAX_ERROR_RATE_DELTA);
            log.error("CANARY ABORT TRIGGERED: {}", reason);
            abortCanary(reason, "AUTOMATED_SLO_WATCHDOG");
            return getCanaryStatus();
        }

        // 2. Threshold Check: P99 Latency Regression > 25%
        if (latencyRegression > MAX_LATENCY_REGRESSION_PCT) {
            String reason = String.format("P99 latency regression breach: %.1f%% regression exceeds threshold of %.1f%% (%.1fms vs %.1fms)",
                    latencyRegression, MAX_LATENCY_REGRESSION_PCT, canaryP99LatencyMs, baselineP99LatencyMs);
            log.error("CANARY ABORT TRIGGERED: {}", reason);
            abortCanary(reason, "AUTOMATED_LATENCY_WATCHDOG");
            return getCanaryStatus();
        }

        // 3. Threshold Check: Circuit Breaker Trip
        if (isCircuitBreakerTripped) {
            String reason = "Canary circuit breaker trip spike detected on backend instance pool";
            log.error("CANARY ABORT TRIGGERED: {}", reason);
            abortCanary(reason, "CIRCUIT_BREAKER_WATCHDOG");
            return getCanaryStatus();
        }

        if ("IN_PROGRESS".equals(status.get())) {
            status.set("HEALTHY");
        }

        return getCanaryStatus();
    }

    public synchronized void abortCanary(String reason, String triggeredBy) {
        status.set("ROLLED_BACK");
        abortReason.set(reason);
        int previousWeight = currentWeight.getAndSet(0);
        lastEvaluatedAt.set(Instant.now());

        recordAudit("CANARY_AUTOMATED_ROLLBACK", AuditStatus.FAILURE, Map.of(
                "canaryVersion", canaryVersion.get(),
                "previousWeight", previousWeight,
                "resetWeight", 0,
                "reason", reason,
                "triggeredBy", triggeredBy
        ));

        log.warn("Canary traffic reset to 0% (100% stable). Reason: {}. Triggered by: {}", reason, triggeredBy);
    }

    public synchronized void promoteCanary(int targetWeight) {
        int validatedWeight = Math.max(0, Math.min(targetWeight, 100));
        currentWeight.set(validatedWeight);
        lastEvaluatedAt.set(Instant.now());

        if (validatedWeight >= 100) {
            status.set("PROMOTED");
            stableVersion.set(canaryVersion.get());
            recordAudit("CANARY_PROMOTED_TO_PRODUCTION", AuditStatus.SUCCESS,
                    Map.of("newStableVersion", stableVersion.get(), "weight", 100));
            log.info("Canary release promoted to 100% production traffic: version={}", stableVersion.get());
        } else {
            status.set("IN_PROGRESS");
            recordAudit("CANARY_WEIGHT_INCREASED", AuditStatus.SUCCESS,
                    Map.of("version", canaryVersion.get(), "weight", validatedWeight));
            log.info("Canary traffic weight updated to {}%", validatedWeight);
        }
    }

    public CanaryEvaluationResponse getCanaryStatus() {
        double errorDelta = canaryErrorRate - baselineErrorRate;
        double latencyRegression = baselineP99LatencyMs > 0
                ? ((canaryP99LatencyMs - baselineP99LatencyMs) / baselineP99LatencyMs) * 100.0
                : 0.0;
        boolean healthy = !circuitBreakerTripped.get()
                && errorDelta <= MAX_ERROR_RATE_DELTA
                && latencyRegression <= MAX_LATENCY_REGRESSION_PCT
                && !"ROLLED_BACK".equals(status.get())
                && !"ABORTED".equals(status.get());

        return new CanaryEvaluationResponse(
                status.get(),
                currentWeight.get(),
                canaryVersion.get(),
                stableVersion.get(),
                baselineErrorRate,
                canaryErrorRate,
                errorDelta,
                baselineP99LatencyMs,
                canaryP99LatencyMs,
                latencyRegression,
                circuitBreakerTripped.get(),
                healthy,
                abortReason.get(),
                lastEvaluatedAt.get()
        );
    }

    public void setBaselineMetrics(double baselineErrorRate, double baselineP99LatencyMs) {
        this.baselineErrorRate = baselineErrorRate;
        this.baselineP99LatencyMs = baselineP99LatencyMs;
    }

    private void recordAudit(String action, AuditStatus auditStatus, Map<String, Object> metadata) {
        if (auditLoggingService != null) {
            try {
                auditLoggingService.logEvent(
                        AuditCategory.DEPLOYMENT,
                        action,
                        "canary-watchdog@smartlb.ai",
                        "SYSTEM",
                        0L,
                        1L,
                        "CANARY_RELEASE",
                        canaryVersion.get(),
                        auditStatus,
                        metadata,
                        "127.0.0.1",
                        "canary-" + System.currentTimeMillis()
                );
            } catch (Exception e) {
                log.warn("Failed to write audit log for canary event: {}", e.getMessage());
            }
        }
    }
}
