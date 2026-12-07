package com.smartlb.smartlb_ai.service.protocol;

import com.smartlb.smartlb_ai.dto.protocol.StreamingProtocolConfigDto;
import com.smartlb.smartlb_ai.dto.protocol.StreamingProtocolStatsDto;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.exception.AccessDeniedException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import com.smartlb.smartlb_ai.service.observability.LoadBalancerMetricsService;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * Service managing real-time and streaming protocol configurations and telemetry.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class StreamingProtocolService {

    private final WebsiteRepository websiteRepository;
    private final TenantAccessValidator tenantAccessValidator;
    private final AuditLoggingService auditLoggingService;
    private final LoadBalancerMetricsService metricsService;
    private final BackendStateTracker backendStateTracker;

    @Transactional(readOnly = true)
    public StreamingProtocolStatsDto getProtocolStats(Long tenantId, Long websiteId) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        validateWebsiteOwnership(tenantId, websiteId);

        Map<String, Integer> streamsByBackend = backendStateTracker.getActiveStreamsSummary();

        return StreamingProtocolStatsDto.builder()
            .activeWebSocketTunnels(metricsService.getActiveWebSockets())
            .activeSseStreams(metricsService.getActiveSse())
            .activeGrpcStreams(metricsService.getActiveGrpc())
            .totalActiveStreams(metricsService.getActiveWebSockets() + metricsService.getActiveSse() + metricsService.getActiveGrpc())
            .totalBytesUpstream(metricsService.getTotalBytesUpstream())
            .totalBytesDownstream(metricsService.getTotalBytesDownstream())
            .protocolUpgradeRejections(metricsService.getProtocolUpgradeRejections())
            .activeStreamsByBackend(streamsByBackend)
            .build();
    }

    @Transactional(readOnly = true)
    public StreamingProtocolConfigDto getProtocolConfig(Long tenantId, Long websiteId) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        Website website = validateWebsiteOwnership(tenantId, websiteId);

        return StreamingProtocolConfigDto.builder()
            .allowWebSockets(website.isAllowWebSockets())
            .allowSseStreaming(website.isAllowSseStreaming())
            .allowGrpcHttp2(website.isAllowGrpcHttp2())
            .maxConcurrentStreamsPerTenant(website.getMaxConcurrentStreamsPerTenant())
            .streamIdleTimeoutSeconds(website.getStreamIdleTimeoutSeconds())
            .build();
    }

    @Transactional
    public StreamingProtocolConfigDto updateProtocolConfig(
        Long tenantId,
        Long websiteId,
        StreamingProtocolConfigDto config,
        String actor
    ) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        Website website = validateWebsiteOwnership(tenantId, websiteId);

        website.setAllowWebSockets(config.isAllowWebSockets());
        website.setAllowSseStreaming(config.isAllowSseStreaming());
        website.setAllowGrpcHttp2(config.isAllowGrpcHttp2());
        if (config.getMaxConcurrentStreamsPerTenant() > 0) {
            website.setMaxConcurrentStreamsPerTenant(config.getMaxConcurrentStreamsPerTenant());
        }
        if (config.getStreamIdleTimeoutSeconds() > 0) {
            website.setStreamIdleTimeoutSeconds(config.getStreamIdleTimeoutSeconds());
        }

        Website saved = websiteRepository.save(website);

        if (auditLoggingService != null) {
            auditLoggingService.logEvent(
                AuditCategory.CONFIGURATION,
                "STREAMING_PROTOCOL_CONFIG_UPDATED",
                actor != null ? actor : "system",
                "ADMIN",
                null,
                tenantId,
                "Website",
                String.valueOf(websiteId),
                AuditStatus.SUCCESS,
                null,
                null,
                null
            );
        }

        return StreamingProtocolConfigDto.builder()
            .allowWebSockets(saved.isAllowWebSockets())
            .allowSseStreaming(saved.isAllowSseStreaming())
            .allowGrpcHttp2(saved.isAllowGrpcHttp2())
            .maxConcurrentStreamsPerTenant(saved.getMaxConcurrentStreamsPerTenant())
            .streamIdleTimeoutSeconds(saved.getStreamIdleTimeoutSeconds())
            .build();
    }

    private Website validateWebsiteOwnership(Long tenantId, Long websiteId) {
        Website website = websiteRepository.findById(websiteId)
            .orElseThrow(() -> new ResourceNotFoundException("Website", "id", websiteId));

        if (website.getTenant() == null || !website.getTenant().getId().equals(tenantId)) {
            throw new AccessDeniedException("Website " + websiteId + " does not belong to tenant " + tenantId);
        }
        return website;
    }
}
