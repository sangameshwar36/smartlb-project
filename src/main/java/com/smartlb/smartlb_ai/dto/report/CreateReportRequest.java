package com.smartlb.smartlb_ai.dto.report;

import com.smartlb.smartlb_ai.enums.ReportFormat;
import com.smartlb.smartlb_ai.enums.ReportType;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateReportRequest {

    private Long websiteId;

    @NotNull(message = "Report type is required")
    private ReportType reportType;

    @NotNull(message = "Report format is required")
    private ReportFormat format;

    private String title;
    private Instant periodStart;
    private Instant periodEnd;
}

