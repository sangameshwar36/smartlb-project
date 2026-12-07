package com.smartlb.smartlb_ai.dto.sla;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateSlaRequest {

    private Long websiteId;

    @NotBlank(message = "SLA name is required")
    private String name;

    private String description;

    @NotNull(message = "Target availability percentage is required")
    @DecimalMin(value = "50.0", message = "Target availability must be at least 50.0%")
    @DecimalMax(value = "100.0", message = "Target availability cannot exceed 100.0%")
    private Double targetAvailabilityPct;

    @NotNull(message = "Max latency threshold is required")
    @Min(value = 1, message = "Max latency threshold must be positive")
    private Long maxLatencyMs;

    @NotNull(message = "Target latency compliance percentage is required")
    @DecimalMin(value = "1.0", message = "Target latency compliance must be at least 1.0%")
    @DecimalMax(value = "100.0", message = "Target latency compliance cannot exceed 100.0%")
    private Double targetLatencyPct;

    @NotNull(message = "Max error rate percentage is required")
    @DecimalMin(value = "0.0", message = "Max error rate must be >= 0.0%")
    @DecimalMax(value = "100.0", message = "Max error rate cannot exceed 100.0%")
    private Double maxErrorRatePct;

    @Min(value = 1, message = "Max P95 latency must be positive")
    private Long maxP95LatencyMs;

    @Min(value = 1, message = "Max P99 latency must be positive")
    private Long maxP99LatencyMs;

    @Min(value = 1, message = "Measurement window hours must be at least 1")
    private Integer measurementWindowHours;
}

