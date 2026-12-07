package com.smartlb.smartlb_ai.dto.report;

import com.smartlb.smartlb_ai.enums.ReportFormat;
import com.smartlb.smartlb_ai.enums.ReportStatus;
import com.smartlb.smartlb_ai.enums.ReportType;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class ReportResponse {
    private Long id;
    private Long tenantId;
    private Long websiteId;
    private ReportType reportType;
    private ReportFormat format;
    private ReportStatus status;
    private String title;
    private String fileName;
    private Instant periodStart;
    private Instant periodEnd;
    private Double dataCompletenessPct;
    private String errorMessage;
    private Instant createdAt;
    private Instant completedAt;
}

