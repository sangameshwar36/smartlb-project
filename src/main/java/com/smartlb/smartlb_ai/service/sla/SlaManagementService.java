package com.smartlb.smartlb_ai.service.sla;

import com.smartlb.smartlb_ai.dto.PageResponse;
import com.smartlb.smartlb_ai.dto.sla.CreateSlaRequest;
import com.smartlb.smartlb_ai.dto.sla.SlaComplianceResponse;
import com.smartlb.smartlb_ai.dto.sla.SlaResponse;
import com.smartlb.smartlb_ai.dto.sla.UpdateSlaRequest;
import com.smartlb.smartlb_ai.entity.SlaConfiguration;
import com.smartlb.smartlb_ai.entity.SlaEvaluation;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.SlaStatus;
import com.smartlb.smartlb_ai.exception.ConflictException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.SlaConfigurationRepository;
import com.smartlb.smartlb_ai.repository.SlaEvaluationRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class SlaManagementService {

    private final SlaConfigurationRepository slaConfigurationRepository;
    private final SlaEvaluationRepository slaEvaluationRepository;
    private final SlaEvaluationService slaEvaluationService;
    private final TenantAccessValidator tenantAccessValidator;
    private final WebsiteRepository websiteRepository;

    @Transactional
    public SlaResponse createSla(Long tenantId, CreateSlaRequest request) {
        tenantAccessValidator.verifyAndGetTenant(tenantId);
        if (request.getWebsiteId() != null) {
            tenantAccessValidator.verifyAndGetWebsite(tenantId, request.getWebsiteId());
        }

        if (slaConfigurationRepository.existsByTenantIdAndName(tenantId, request.getName().trim())) {
            throw new ConflictException("An SLA with name '" + request.getName() + "' already exists for this tenant.");
        }

        SlaConfiguration sla = SlaConfiguration.builder()
            .tenantId(tenantId)
            .websiteId(request.getWebsiteId())
            .name(request.getName().trim())
            .description(request.getDescription())
            .targetAvailabilityPct(request.getTargetAvailabilityPct())
            .maxLatencyMs(request.getMaxLatencyMs())
            .targetLatencyPct(request.getTargetLatencyPct())
            .maxErrorRatePct(request.getMaxErrorRatePct())
            .maxP95LatencyMs(request.getMaxP95LatencyMs())
            .maxP99LatencyMs(request.getMaxP99LatencyMs())
            .measurementWindowHours(request.getMeasurementWindowHours() != null ? request.getMeasurementWindowHours() : 24)
            .enabled(true)
            .build();

        SlaConfiguration saved = slaConfigurationRepository.save(sla);
        log.info("SLA configured: id={}, name={}, tenantId={}", saved.getId(), saved.getName(), tenantId);

        // Perform initial evaluation immediately
        slaEvaluationService.evaluateSla(saved, null, null);

        return mapToResponse(saved);
    }

    @Transactional
    public SlaResponse updateSla(Long tenantId, Long slaId, UpdateSlaRequest request) {
        tenantAccessValidator.verifyAndGetTenant(tenantId);
        SlaConfiguration sla = slaConfigurationRepository.findByIdAndTenantId(slaId, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("SLA not found with id: " + slaId));

        if (request.getName() != null && !request.getName().isBlank()) {
            sla.setName(request.getName().trim());
        }
        if (request.getDescription() != null) {
            sla.setDescription(request.getDescription());
        }
        if (request.getTargetAvailabilityPct() != null) {
            sla.setTargetAvailabilityPct(request.getTargetAvailabilityPct());
        }
        if (request.getMaxLatencyMs() != null) {
            sla.setMaxLatencyMs(request.getMaxLatencyMs());
        }
        if (request.getTargetLatencyPct() != null) {
            sla.setTargetLatencyPct(request.getTargetLatencyPct());
        }
        if (request.getMaxErrorRatePct() != null) {
            sla.setMaxErrorRatePct(request.getMaxErrorRatePct());
        }
        if (request.getMaxP95LatencyMs() != null) {
            sla.setMaxP95LatencyMs(request.getMaxP95LatencyMs());
        }
        if (request.getMaxP99LatencyMs() != null) {
            sla.setMaxP99LatencyMs(request.getMaxP99LatencyMs());
        }
        if (request.getMeasurementWindowHours() != null) {
            sla.setMeasurementWindowHours(request.getMeasurementWindowHours());
        }
        if (request.getEnabled() != null) {
            sla.setEnabled(request.getEnabled());
        }

        SlaConfiguration updated = slaConfigurationRepository.save(sla);
        log.info("SLA updated: id={}, tenantId={}", slaId, tenantId);

        // Re-evaluate
        slaEvaluationService.evaluateSla(updated, null, null);

        return mapToResponse(updated);
    }

    @Transactional(readOnly = true)
    public SlaResponse getSla(Long tenantId, Long slaId) {
        tenantAccessValidator.verifyAndGetTenant(tenantId);
        SlaConfiguration sla = slaConfigurationRepository.findByIdAndTenantId(slaId, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("SLA not found with id: " + slaId));
        return mapToResponse(sla);
    }

    @Transactional(readOnly = true)
    public PageResponse<SlaResponse> listSlas(Long tenantId, Pageable pageable) {
        tenantAccessValidator.verifyAndGetTenant(tenantId);
        Page<SlaConfiguration> page = slaConfigurationRepository.findByTenantId(tenantId, pageable);
        return PageResponse.of(page.map(this::mapToResponse));
    }

    @Transactional
    public void deleteSla(Long tenantId, Long slaId) {
        tenantAccessValidator.verifyAndGetTenant(tenantId);
        SlaConfiguration sla = slaConfigurationRepository.findByIdAndTenantId(slaId, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("SLA not found with id: " + slaId));

        slaConfigurationRepository.delete(sla);
        log.info("SLA deleted: id={}, tenantId={}", slaId, tenantId);
    }

    @Transactional
    public SlaComplianceResponse evaluateSlaManually(Long tenantId, Long slaId) {
        tenantAccessValidator.verifyAndGetTenant(tenantId);
        SlaConfiguration sla = slaConfigurationRepository.findByIdAndTenantId(slaId, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("SLA not found with id: " + slaId));
        return slaEvaluationService.evaluateSla(sla, null, null);
    }

    @Transactional(readOnly = true)
    public SlaComplianceResponse getSlaCompliance(Long tenantId, Long slaId) {
        tenantAccessValidator.verifyAndGetTenant(tenantId);
        SlaConfiguration sla = slaConfigurationRepository.findByIdAndTenantId(slaId, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("SLA not found with id: " + slaId));

        Optional<SlaEvaluation> latest = slaEvaluationRepository.findFirstBySlaConfigIdOrderByEvaluatedAtDesc(slaId);
        if (latest.isPresent()) {
            SlaEvaluation eval = latest.get();
            var violations = slaEvaluationService.getViolations(slaId, 20);
            return SlaComplianceResponse.builder()
                .slaConfigId(sla.getId())
                .tenantId(sla.getTenantId())
                .websiteId(sla.getWebsiteId())
                .slaName(sla.getName())
                .status(eval.getStatus())
                .windowStart(eval.getWindowStart())
                .windowEnd(eval.getWindowEnd())
                .targetAvailabilityPct(sla.getTargetAvailabilityPct())
                .actualAvailabilityPct(eval.getAvailabilityPct())
                .targetLatencyMs(sla.getMaxLatencyMs())
                .targetLatencyCompliancePct(sla.getTargetLatencyPct())
                .actualLatencyCompliancePct(eval.getLatencyCompliancePct())
                .maxErrorRatePct(sla.getMaxErrorRatePct())
                .actualErrorRatePct(eval.getErrorRatePct())
                .maxP95LatencyMs(sla.getMaxP95LatencyMs())
                .actualP95LatencyMs(eval.getP95LatencyMs())
                .maxP99LatencyMs(sla.getMaxP99LatencyMs())
                .actualP99LatencyMs(eval.getP99LatencyMs())
                .totalRequests(eval.getTotalRequests())
                .failedRequests(eval.getFailedRequests())
                .downtimeSeconds(eval.getDowntimeSeconds())
                .remainingErrorBudgetPct(eval.getRemainingErrorBudgetPct())
                .complianceSummary(eval.getComplianceSummary())
                .evaluatedAt(eval.getEvaluatedAt())
                .recentViolations(violations)
                .build();
        }

        // If no evaluation exists yet, evaluate live
        return slaEvaluationService.evaluateSla(sla, null, null);
    }

    public SlaResponse mapToResponse(SlaConfiguration sla) {
        String websiteDomain = null;
        if (sla.getWebsiteId() != null) {
            websiteDomain = websiteRepository.findById(sla.getWebsiteId())
                .map(Website::getDomain)
                .orElse(null);
        }

        Optional<SlaEvaluation> evalOpt = slaEvaluationRepository.findFirstBySlaConfigIdOrderByEvaluatedAtDesc(sla.getId());

        return SlaResponse.builder()
            .id(sla.getId())
            .tenantId(sla.getTenantId())
            .websiteId(sla.getWebsiteId())
            .websiteDomain(websiteDomain)
            .name(sla.getName())
            .description(sla.getDescription())
            .targetAvailabilityPct(sla.getTargetAvailabilityPct())
            .maxLatencyMs(sla.getMaxLatencyMs())
            .targetLatencyPct(sla.getTargetLatencyPct())
            .maxErrorRatePct(sla.getMaxErrorRatePct())
            .maxP95LatencyMs(sla.getMaxP95LatencyMs())
            .maxP99LatencyMs(sla.getMaxP99LatencyMs())
            .measurementWindowHours(sla.getMeasurementWindowHours())
            .enabled(sla.isEnabled())
            .currentStatus(evalOpt.map(SlaEvaluation::getStatus).orElse(SlaStatus.INSUFFICIENT_DATA))
            .currentAvailabilityPct(evalOpt.map(SlaEvaluation::getAvailabilityPct).orElse(100.0))
            .currentP95LatencyMs(evalOpt.map(SlaEvaluation::getP95LatencyMs).orElse(0.0))
            .currentErrorRatePct(evalOpt.map(SlaEvaluation::getErrorRatePct).orElse(0.0))
            .remainingErrorBudgetPct(evalOpt.map(SlaEvaluation::getRemainingErrorBudgetPct).orElse(100.0))
            .lastEvaluatedAt(evalOpt.map(SlaEvaluation::getEvaluatedAt).orElse(null))
            .createdAt(sla.getCreatedAt())
            .updatedAt(sla.getUpdatedAt())
            .build();
    }
}
