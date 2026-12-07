package com.smartlb.smartlb_ai.service.health;

/**
 * Result data from a single health probe execution.
 */
public record HealthCheckResult(
    boolean successful,
    long responseTimeMs,
    int statusCode,
    String errorMessage
) {
    public static HealthCheckResult success(long responseTimeMs, int statusCode) {
        return new HealthCheckResult(true, responseTimeMs, statusCode, null);
    }

    public static HealthCheckResult failure(long responseTimeMs, int statusCode, String errorMessage) {
        return new HealthCheckResult(false, responseTimeMs, statusCode, errorMessage);
    }
}
