package com.smartlb.smartlb_ai.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration properties for SmartLB-AI reverse proxy and health-checking subsystems.
 */
@Configuration
@ConfigurationProperties(prefix = "smartlb")
@Getter
@Setter
public class SmartLbProperties {

    private ProxyProperties proxy = new ProxyProperties();
    private HealthCheckProperties healthCheck = new HealthCheckProperties();
    private TelemetryProperties telemetry = new TelemetryProperties();
    private IntelligentRoutingProperties intelligentRouting = new IntelligentRoutingProperties();
    private MlProperties ml = new MlProperties();
    private ScalingProperties scaling = new ScalingProperties();
    private AnomalyProperties anomaly = new AnomalyProperties();
    private CircuitBreakerProperties circuitBreaker = new CircuitBreakerProperties();
    private SelfHealingProperties selfHealing = new SelfHealingProperties();
    private RateLimiterProperties rateLimiter = new RateLimiterProperties();
    private SlaProperties sla = new SlaProperties();
    private RegionProperties region = new RegionProperties();
    private BillingProperties billing = new BillingProperties();
    private CacheProperties cache = new CacheProperties();
    private DomainVerificationProperties domainVerification = new DomainVerificationProperties();

    /**
     * Domain ownership verification for websites registered on the platform.
     *
     * <p>When enabled, a newly registered website receives a DNS TXT challenge token and
     * the reverse proxy refuses to route traffic for its domain until the tenant has
     * published {@code _smartlb-challenge.<domain> TXT "<token>"} and triggered verification.
     * Domains ending in one of {@code exemptSuffixes} (reserved test / local names that no one
     * can own publicly) are treated as verified immediately so local development keeps working.
     */
    @Getter
    @Setter
    public static class DomainVerificationProperties {
        private boolean enabled = true;
        private java.util.List<String> exemptSuffixes = new java.util.ArrayList<>(java.util.List.of(
            "localhost", "local", "test", "example", "invalid",
            "example.com", "example.net", "example.org"
        ));
        private String challengePrefix = "_smartlb-challenge";
        private int dnsTimeoutMs = 3000;
    }

    @Getter
    @Setter
    public static class CacheProperties {
        private boolean enabled = false;
        private int domainTtlSeconds = 300;
        private int backendPoolTtlSeconds = 30;
        private int tenantQuotaTtlSeconds = 600;
    }

    @Getter
    @Setter
    public static class BillingProperties {
        private boolean enabled = true;
        private int trialDays = 14;
        private int gracePeriodDays = 3;
        private String defaultCurrency = "USD";
        private String paymentProvider = "MOCK";
        private String stripeApiKey = "";
        private String stripeWebhookSecret = "";
        private String razorpayKeyId = "";
        private String razorpayKeySecret = "";
    }

    @Getter
    @Setter
    public static class RegionProperties {
        private String currentRegionId = "us-east-1";
        private boolean multiRegionEnabled = true;
        private int healthCheckIntervalMs = 30000;
        private int healthCheckTimeoutMs = 3000;
        private int failoverThreshold = 3;
        private int failoverCooldownSeconds = 300;
        private String interRegionToken = "smartlb-internal-region-auth-token-2026";
    }

    @Getter
    @Setter
    public static class SlaProperties {
        private boolean enabled = true;
        private long evaluationIntervalMs = 300000; // 5 minutes
    }

    @Getter
    @Setter
    public static class AnomalyProperties {
        private boolean enabled = true;
        private long evaluationIntervalMs = 15000;
        private double trafficSpikeMultiplier = 2.5;
        private double trafficDropRatio = 0.15;
        private double latencySpikeMultiplier = 2.0;
        private double errorRateThresholdPercent = 10.0;
        private double mlAnomalyThreshold = -0.3;
        private int baselineMinSamples = 3;
        private int retentionDays = 7;
    }

    @Getter
    @Setter
    public static class CircuitBreakerProperties {
        private boolean enabled = true;
        private double failureRateThresholdPercent = 50.0;
        private int consecutiveFailuresThreshold = 5;
        private int openDurationSeconds = 30;
        private int halfOpenProbeLimit = 3;
    }

    @Getter
    @Setter
    public static class SelfHealingProperties {
        private boolean enabled = true;
        private int cooldownSeconds = 60;
        private int maxRecoveryRetries = 3;
        private boolean autoMitigationEnabled = true;
    }

    @Getter
    @Setter
    public static class RateLimiterProperties {
        private boolean enabled = true;
        private double defaultTenantRps = 100.0;
        private double defaultWebsiteRps = 50.0;
        private double burstMultiplier = 1.5;
    }

    @Getter
    @Setter
    public static class ScalingProperties {
        private boolean enabled = true;
        private long evaluationIntervalMs = 15000;
        private int defaultMinReplicas = 1;
        private int defaultMaxReplicas = 5;
        private int defaultScaleUpCooldownSeconds = 180;
        private int defaultScaleDownCooldownSeconds = 300;
        private double defaultScaleUpThresholdRps = 20.0;
        private double defaultScaleDownThresholdRps = 5.0;
        private double defaultTargetRpsPerReplica = 15.0;
        private double defaultTargetLatencyMs = 250.0;
        private int defaultPredictionHorizonMinutes = 5;
        private int defaultMaxScaleUpBatch = 2;
        private int defaultMaxScaleDownBatch = 1;
        private int maxReplicasPerTenant = 25;
        private int globalMaxReplicas = 100;
        private int startupTimeoutMs = 5000;
        private int drainTimeoutSeconds = 10;
        private String adapter = "simulation"; // "simulation" or "docker"
    }

    @Getter
    @Setter
    public static class ProxyProperties {
        private boolean enabled = true;
        private int requestTimeoutMs = 10000;
        private int connectTimeoutMs = 5000;
        private long maxBodySizeBytes = 10485760; // 10MB
        private boolean allowPrivateTargets = true;
        /**
         * How many other healthy backends to try when the selected backend
         * cannot be reached. 0 disables failover.
         */
        private int maxFailoverAttempts = 2;
    }

    @Getter
    @Setter
    public static class HealthCheckProperties {
        private boolean enabled = true;
        private int intervalMs = 10000;
        private int connectTimeoutMs = 2000;
        private int responseTimeoutMs = 3000;
        private int failureThreshold = 3;
        private int recoveryThreshold = 2;
        private String path = "/health";
        private boolean allowPrivateTargets = true;
    }

    @Getter
    @Setter
    public static class TelemetryProperties {
        private boolean enabled = true;
        private int aggregationIntervalMs = 10000; // 10s
        private int retentionDays = 7;
        private int maxQueryWindowMinutes = 1440; // 24 hours max range per API request
    }

    @Getter
    @Setter
    public static class IntelligentRoutingProperties {
        private double weightActiveRequests = 0.30;
        private double weightLatency = 0.35;
        private double weightErrorRate = 0.35;
        private int maxStalenessSeconds = 60;
    }

    @Getter
    @Setter
    public static class MlProperties {
        private boolean enabled = true;
        private String serviceUrl = "http://localhost:8000";
        private int connectTimeoutMs = 500;
        private int readTimeoutMs = 1000;
        private int cacheTtlSeconds = 30;
        private double surgeThresholdRps = 20.0;
        private double surgeWeightActiveRequests = 0.50;
        private double surgeWeightLatency = 0.25;
        private double surgeWeightErrorRate = 0.25;
    }
}
