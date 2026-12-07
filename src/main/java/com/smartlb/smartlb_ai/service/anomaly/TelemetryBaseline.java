package com.smartlb.smartlb_ai.service.anomaly;

/**
 * Historical baseline statistics calculated over recent telemetry windows.
 */
public record TelemetryBaseline(
    double meanRps,
    double stdRps,
    double meanLatencyMs,
    double stdLatencyMs,
    double meanErrorRatePercent,
    int sampleCount,
    boolean hasSufficientData
) {
    public static TelemetryBaseline insufficient() {
        return new TelemetryBaseline(0.0, 0.0, 0.0, 0.0, 0.0, 0, false);
    }
}
