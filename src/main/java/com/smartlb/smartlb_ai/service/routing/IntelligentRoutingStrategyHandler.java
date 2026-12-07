package com.smartlb.smartlb_ai.service.routing;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.dto.ml.WorkloadPredictionResponse;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import com.smartlb.smartlb_ai.service.ml.WorkloadPredictionService;
import com.smartlb.smartlb_ai.service.telemetry.BackendTelemetryService;
import com.smartlb.smartlb_ai.service.telemetry.BackendTelemetrySnapshot;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Intelligent (Adaptive & Predictive) load balancing strategy.
 *
 * <p>Selects an eligible backend server using real-time operational telemetry:
 * active concurrency, response latency, and error rate, augmented with predictive
 * machine-learning workload forecasts.
 *
 * <p>Uses a deterministic, normalized composite penalty score:
 * <pre>
 *   Penalty Score = (w_active * normActive) + (w_latency * normLatency) + (w_error * normError)
 * </pre>
 * where lower scores represent more desirable, higher-performing backends.
 *
 * <p>When predictive forecasting identifies an upcoming surge, scoring dynamically shifts
 * sensitivity toward active concurrency to proactively prevent queue buildup and backend saturation.
 *
 * <p>Missing, stale, or unavailable telemetry and predictions are treated explicitly without fabricating
 * measurements. Ties are broken via deterministic round-robin rotation.
 */
@Component
@Slf4j
public class IntelligentRoutingStrategyHandler implements RoutingStrategyHandler {

    private final BackendTelemetryService backendTelemetryService;
    private final WorkloadPredictionService workloadPredictionService;
    private final SmartLbProperties properties;
    private final ConcurrentHashMap<Long, AtomicInteger> tieBreakerMap = new ConcurrentHashMap<>();

    private static final double EPSILON = 1e-6;

    public IntelligentRoutingStrategyHandler(
        BackendTelemetryService backendTelemetryService,
        WorkloadPredictionService workloadPredictionService,
        SmartLbProperties properties
    ) {
        this.backendTelemetryService = backendTelemetryService;
        this.workloadPredictionService = workloadPredictionService;
        this.properties = properties;
    }

    @Override
    public RoutingStrategy getStrategy() {
        return RoutingStrategy.INTELLIGENT;
    }

    @Override
    public BackendServer selectBackend(Long websiteId, List<BackendServer> eligibleServers) {
        if (eligibleServers == null || eligibleServers.isEmpty()) {
            return null;
        }

        if (eligibleServers.size() == 1) {
            return eligibleServers.get(0);
        }

        // 1. Check for latest valid workload prediction to detect upcoming surges
        boolean isSurgePredicted = false;
        if (properties.getMl().isEnabled() && websiteId != null) {
            Optional<WorkloadPredictionResponse> predictionOpt =
                workloadPredictionService.getLatestPrediction(websiteId);

            if (predictionOpt.isPresent() && !predictionOpt.get().isExpired()) {
                WorkloadPredictionResponse pred = predictionOpt.get();
                if (Boolean.TRUE.equals(pred.getSurgeDetected())
                    || (pred.getPredictedRequestRate() != null && pred.getPredictedRequestRate() >= properties.getMl().getSurgeThresholdRps())) {
                    isSurgePredicted = true;
                }
            }
        }

        // 2. Gather real-time telemetry snapshots for all eligible candidate backends
        List<BackendTelemetrySnapshot> snapshots =
            backendTelemetryService.getSnapshots(websiteId, eligibleServers);

        // 3. Compute normalization bounds across candidate pool
        int maxActive = 0;
        double maxLatency = 0.0;

        for (BackendTelemetrySnapshot s : snapshots) {
            if (s.activeRequests() > maxActive) {
                maxActive = s.activeRequests();
            }
            if (s.avgLatencyMs() != null && s.avgLatencyMs() > maxLatency) {
                maxLatency = s.avgLatencyMs();
            }
        }

        // 4. Evaluate composite score for each candidate (lower score is better)
        double bestScore = Double.MAX_VALUE;
        List<BackendServer> bestCandidates = new ArrayList<>();

        for (int i = 0; i < eligibleServers.size(); i++) {
            BackendServer server = eligibleServers.get(i);
            BackendTelemetrySnapshot snapshot = snapshots.get(i);
            double score = calculateScore(snapshot, maxActive, maxLatency, isSurgePredicted);

            if (score < bestScore - EPSILON) {
                bestScore = score;
                bestCandidates.clear();
                bestCandidates.add(server);
            } else if (Math.abs(score - bestScore) <= EPSILON) {
                bestCandidates.add(server);
            }
        }

        if (bestCandidates.size() == 1) {
            return bestCandidates.get(0);
        }

        // 5. Break ties evenly using round-robin rotation
        AtomicInteger tieBreaker = tieBreakerMap.computeIfAbsent(
            websiteId != null ? websiteId : 0L,
            k -> new AtomicInteger(0)
        );

        int current = tieBreaker.getAndIncrement();
        int index = Math.floorMod(current, bestCandidates.size());
        return bestCandidates.get(index);
    }

    /**
     * Computes the normalized composite penalty score with standard Phase 5.1 weights.
     */
    public double calculateScore(
        BackendTelemetrySnapshot snapshot,
        double maxActive,
        double maxLatency
    ) {
        return calculateScore(snapshot, maxActive, maxLatency, false);
    }

    /**
     * Computes the normalized composite penalty score with optional surge adaptation.
     *
     * @param snapshot the backend operational snapshot
     * @param maxActive pool-wide maximum active requests (for scaling)
     * @param maxLatency pool-wide maximum observed latency in ms (for scaling)
     * @param surgePredicted whether an upcoming traffic surge was forecast by ML
     * @return composite penalty score in the range [0.0, 1.0+] (lower is better)
     */
    public double calculateScore(
        BackendTelemetrySnapshot snapshot,
        double maxActive,
        double maxLatency,
        boolean surgePredicted
    ) {
        double wActive;
        double wLatency;
        double wError;

        if (surgePredicted) {
            // Under predicted surge, dynamically prioritize concurrency dispersion to prevent queue buildup
            wActive = properties.getMl().getSurgeWeightActiveRequests();
            wLatency = properties.getMl().getSurgeWeightLatency();
            wError = properties.getMl().getSurgeWeightErrorRate();
        } else {
            wActive = properties.getIntelligentRouting().getWeightActiveRequests();
            wLatency = properties.getIntelligentRouting().getWeightLatency();
            wError = properties.getIntelligentRouting().getWeightErrorRate();
        }

        // 1. Normalize active requests: [0.0, 1.0]
        double normActive = snapshot.activeRequests() / Math.max(10.0, maxActive);

        // 2. Normalize latency and error rate based on telemetry reliability
        double normLatency;
        double normError;

        if (snapshot.hasReliableMetrics()) {
            // Reliable telemetry present: penalize higher latency and higher error rates
            double refLatency = Math.max(200.0, maxLatency);
            normLatency = Math.min(1.0, snapshot.avgLatencyMs() / refLatency);
            normError = Math.min(1.0, Math.max(0.0, snapshot.errorRatePercent() / 100.0));
        } else {
            // Missing, stale, or unavailable telemetry:
            // Do NOT fabricate values. Assign neutral midpoint for unmeasured latency
            // and 0 penalty for unmeasured error rate, allowing the backend to be probed/served.
            normLatency = 0.5;
            normError = 0.0;
        }

        return (wActive * normActive) + (wLatency * normLatency) + (wError * normError);
    }
}
