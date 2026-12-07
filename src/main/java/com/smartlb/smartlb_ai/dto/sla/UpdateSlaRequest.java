package com.smartlb.smartlb_ai.dto.sla;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateSlaRequest {

    private String name;
    private String description;

    @DecimalMin(value = "50.0", message = "Target availability must be at least 50.0%")
    @DecimalMax(value = "100.0", message = "Target availability cannot exceed 100.0%")
    private Double targetAvailabilityPct;

    @Min(value = 1, message = "Max latency threshold must be positive")
    private Long maxLatencyMs;

    @DecimalMin(value = "1.0", message = "Target latency compliance must be at least 1.0%")
    @DecimalMax(value = "100.0", message = "Target latency compliance cannot exceed 100.0%")
    private Double targetLatencyPct;

    @DecimalMin(value = "0.0", message = "Max error rate must be >= 0.0%")
    @DecimalMax(value = "100.0", message = "Max error rate cannot exceed 100.0%")
    private Double maxErrorRatePct;

    @Min(value = 1, message = "Max P95 latency must be positive")
    private Long maxP95LatencyMs;

    @Min(value = 1, message = "Max P99 latency must be positive")
    private Long maxP99LatencyMs;

    @Min(value = 1, message = "Measurement window hours must be at least 1")
    private Integer measurementWindowHours;

    private Boolean enabled;
}

