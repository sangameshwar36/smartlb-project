package com.smartlb.smartlb_ai.dto.federation;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EvacuationRequest {
    @NotBlank(message = "Evacuation reason is required")
    private String reason;

    @Min(value = 0, message = "Drain seconds must be non-negative")
    @Max(value = 3600, message = "Drain seconds cannot exceed 3600")
    @Builder.Default
    private int drainSeconds = 30;

    private List<String> targetPeerClusters;
}
