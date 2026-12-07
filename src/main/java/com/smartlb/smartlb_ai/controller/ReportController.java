package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.PageResponse;
import com.smartlb.smartlb_ai.dto.report.CreateReportRequest;
import com.smartlb.smartlb_ai.dto.report.ReportResponse;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.report.ReportGenerationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * REST controller for asynchronous and on-demand report generation, inspection, and downloads.
 */
@RestController
@RequestMapping({"/api/v1/reports", "/api/v1/tenants/{tenantId}/reports"})
@RequiredArgsConstructor
public class ReportController {

    private final ReportGenerationService reportGenerationService;
    private final TenantAccessValidator tenantAccessValidator;

    @PostMapping
    public ResponseEntity<ReportResponse> createReport(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @Valid @RequestBody CreateReportRequest request
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        ReportResponse response = reportGenerationService.createReport(resolvedId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<PageResponse<ReportResponse>> getReports(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        return ResponseEntity.ok(reportGenerationService.getReports(resolvedId, pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ReportResponse> getReport(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @PathVariable Long id
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        return ResponseEntity.ok(reportGenerationService.getReport(resolvedId, id));
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> downloadReport(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @PathVariable Long id
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        var payload = reportGenerationService.downloadReport(resolvedId, id);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(payload.contentType()));
        headers.setContentDispositionFormData("attachment", payload.fileName());
        headers.setContentLength(payload.content().length);

        return new ResponseEntity<>(payload.content(), headers, HttpStatus.OK);
    }
}

