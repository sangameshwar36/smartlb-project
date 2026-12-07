package com.smartlb.smartlb_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.PageResponse;
import com.smartlb.smartlb_ai.dto.report.CreateReportRequest;
import com.smartlb.smartlb_ai.dto.report.ReportResponse;
import com.smartlb.smartlb_ai.enums.ReportFormat;
import com.smartlb.smartlb_ai.enums.ReportStatus;
import com.smartlb.smartlb_ai.enums.ReportType;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.report.ReportGenerationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(
    controllers = ReportController.class,
    excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE,
        classes = {JwtAuthenticationFilter.class, JwtTokenProvider.class, JwtAuthenticationEntryPoint.class}
    )
)
@DisplayName("ReportController REST API Tests")
class ReportControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @MockitoBean
    private ReportGenerationService reportGenerationService;

    @MockitoBean
    private TenantAccessValidator tenantAccessValidator;

    @Test
    @WithMockUser
    @DisplayName("POST /api/v1/reports creates report and returns 201 Created")
    void testCreateReport() throws Exception {
        when(tenantAccessValidator.resolveTenantId(any())).thenReturn(1L);

        CreateReportRequest req = CreateReportRequest.builder()
            .reportType(ReportType.DAILY_PERFORMANCE)
            .format(ReportFormat.CSV)
            .title("Daily Performance Audit")
            .build();

        ReportResponse resp = ReportResponse.builder()
            .id(1L)
            .tenantId(1L)
            .reportType(ReportType.DAILY_PERFORMANCE)
            .format(ReportFormat.CSV)
            .status(ReportStatus.COMPLETED)
            .title("Daily Performance Audit")
            .fileName("report-daily_performance-1001.csv")
            .dataCompletenessPct(100.0)
            .createdAt(Instant.now())
            .build();

        when(reportGenerationService.createReport(eq(1L), any(CreateReportRequest.class))).thenReturn(resp);

        mockMvc.perform(post("/api/v1/reports")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(1))
            .andExpect(jsonPath("$.status").value("COMPLETED"))
            .andExpect(jsonPath("$.format").value("CSV"));
    }

    @Test
    @WithMockUser
    @DisplayName("GET /api/v1/reports/{id}/download downloads report attachment")
    void testDownloadReport() throws Exception {
        when(tenantAccessValidator.resolveTenantId(any())).thenReturn(1L);

        byte[] content = "Timestamp,RPS,Latency\n2026-11-13T10:00:00Z,25.0,40.0".getBytes(StandardCharsets.UTF_8);
        ReportGenerationService.ReportDownloadPayload payload =
            new ReportGenerationService.ReportDownloadPayload(content, "report-daily.csv", "text/csv");

        when(reportGenerationService.downloadReport(1L, 1L)).thenReturn(payload);

        mockMvc.perform(get("/api/v1/reports/1/download"))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "form-data; name=\"attachment\"; filename=\"report-daily.csv\""))
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "text/csv"))
            .andExpect(content().bytes(content));
    }
}
