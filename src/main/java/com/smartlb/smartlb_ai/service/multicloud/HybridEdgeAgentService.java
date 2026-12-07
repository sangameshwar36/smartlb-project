package com.smartlb.smartlb_ai.service.multicloud;

import com.smartlb.smartlb_ai.dto.multicloud.*;
import com.smartlb.smartlb_ai.entity.HybridEdgeAgent;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.enums.EdgeAgentStatus;
import com.smartlb.smartlb_ai.enums.PermissionScope;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.HybridEdgeAgentRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class HybridEdgeAgentService {

    private final HybridEdgeAgentRepository edgeAgentRepository;
    private final TenantAccessValidator accessValidator;
    private final AuditLoggingService auditLoggingService;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int STALE_THRESHOLD_SECONDS = 120;
    private static final int NEXT_HEARTBEAT_INTERVAL_SECONDS = 15;

    @Transactional
    public EdgeAgentRegistrationResponse registerAgent(Long tenantId, EdgeAgentRegistrationRequest request) {
        accessValidator.verifyTenantAccess(tenantId);
        accessValidator.verifyPermission(tenantId, PermissionScope.SERVERS_WRITE.getValue());

        if (edgeAgentRepository.existsByTenantIdAndName(tenantId, request.name())) {
            throw new IllegalArgumentException("Edge agent with name '" + request.name() + "' already exists for tenant " + tenantId);
        }

        String agentIdentifier = "slb-ag-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        byte[] tokenBytes = new byte[32];
        SECURE_RANDOM.nextBytes(tokenBytes);
        String rawToken = "slb_agent_" + HexFormat.of().formatHex(tokenBytes);
        String tokenHash = hashToken(rawToken);

        HybridEdgeAgent agent = HybridEdgeAgent.builder()
            .tenantId(tenantId)
            .agentIdentifier(agentIdentifier)
            .name(request.name().trim())
            .siteLabel(request.siteLabel().trim())
            .tokenHash(tokenHash)
            .status(EdgeAgentStatus.ONLINE)
            .cpuUtilizationPct(0.0)
            .memoryUtilizationPct(0.0)
            .localBackendsCount(0)
            .lastHeartbeatAt(Instant.now())
            .registeredAt(Instant.now())
            .build();

        edgeAgentRepository.save(agent);

        User currentUser = accessValidator.getCurrentUser();
        auditLoggingService.logEvent(
            AuditCategory.SECURITY,
            "EDGE_AGENT_REGISTERED",
            currentUser.getEmail(),
            currentUser.getRole().name(),
            currentUser.getId(),
            tenantId,
            "EDGE_AGENT",
            agentIdentifier,
            AuditStatus.SUCCESS,
            Map.of("agentName", agent.getName(), "siteLabel", agent.getSiteLabel()),
            "127.0.0.1",
            UUID.randomUUID().toString()
        );

        String launchCommand = String.format(
            "./scripts/smartlb-edge-agent --tenant-id %d --agent-id %s --token %s --site '%s'",
            tenantId, agentIdentifier, rawToken, agent.getSiteLabel()
        );

        log.info("Registered hybrid edge agent {} for tenant {}", agentIdentifier, tenantId);
        return new EdgeAgentRegistrationResponse(
            agentIdentifier,
            agent.getName(),
            agent.getSiteLabel(),
            agent.getStatus(),
            rawToken,
            launchCommand
        );
    }

    @Transactional
    public EdgeAgentHeartbeatResponse processHeartbeat(Long tenantId, String rawToken, EdgeAgentHeartbeatRequest request) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new AccessDeniedException("Missing agent token for heartbeat");
        }

        HybridEdgeAgent agent = edgeAgentRepository.findByTenantIdAndAgentIdentifier(tenantId, request.agentIdentifier())
            .orElseThrow(() -> new ResourceNotFoundException("Agent not found: " + request.agentIdentifier()));

        if (agent.getStatus() == EdgeAgentStatus.REVOKED) {
            log.warn("Rejected heartbeat from revoked edge agent {}", agent.getAgentIdentifier());
            throw new AccessDeniedException("Edge agent has been revoked: " + agent.getAgentIdentifier());
        }

        String providedHash = hashToken(rawToken.trim());
        if (!MessageDigest.isEqual(providedHash.getBytes(StandardCharsets.UTF_8), agent.getTokenHash().getBytes(StandardCharsets.UTF_8))) {
            log.warn("Invalid token signature for edge agent {} in tenant {}", agent.getAgentIdentifier(), tenantId);
            throw new AccessDeniedException("Invalid agent authentication token");
        }

        int backendsCount = request.localBackends() != null ? request.localBackends().size() : 0;
        agent.setStatus(EdgeAgentStatus.ONLINE);
        agent.setCpuUtilizationPct(request.cpuUtilizationPct() != null ? request.cpuUtilizationPct() : 0.0);
        agent.setMemoryUtilizationPct(request.memoryUtilizationPct() != null ? request.memoryUtilizationPct() : 0.0);
        agent.setLocalBackendsCount(backendsCount);
        agent.setLastHeartbeatAt(Instant.now());

        edgeAgentRepository.save(agent);
        log.debug("Heartbeat processed for agent {}: CPU={}%, Mem={}%, Backends={}",
            agent.getAgentIdentifier(), agent.getCpuUtilizationPct(), agent.getMemoryUtilizationPct(), backendsCount);

        return new EdgeAgentHeartbeatResponse(
            agent.getAgentIdentifier(),
            agent.getStatus(),
            Instant.now(),
            NEXT_HEARTBEAT_INTERVAL_SECONDS
        );
    }

    @Transactional
    public void revokeAgent(Long tenantId, String agentIdentifier) {
        accessValidator.verifyTenantAccess(tenantId);
        accessValidator.verifyPermission(tenantId, PermissionScope.SERVERS_WRITE.getValue());

        HybridEdgeAgent agent = edgeAgentRepository.findByTenantIdAndAgentIdentifier(tenantId, agentIdentifier)
            .orElseThrow(() -> new ResourceNotFoundException("Agent not found: " + agentIdentifier));

        agent.setStatus(EdgeAgentStatus.REVOKED);
        agent.setTokenHash("REVOKED_" + UUID.randomUUID());
        edgeAgentRepository.save(agent);

        User currentUser = accessValidator.getCurrentUser();
        auditLoggingService.logEvent(
            AuditCategory.SECURITY,
            "EDGE_AGENT_REVOKED",
            currentUser.getEmail(),
            currentUser.getRole().name(),
            currentUser.getId(),
            tenantId,
            "EDGE_AGENT",
            agentIdentifier,
            AuditStatus.SUCCESS,
            Map.of("agentName", agent.getName(), "siteLabel", agent.getSiteLabel()),
            "127.0.0.1",
            UUID.randomUUID().toString()
        );

        log.info("Revoked hybrid edge agent {} for tenant {}", agentIdentifier, tenantId);
    }

    @Transactional
    public MultiCloudFleetSummaryDto getFleetSummary(Long tenantId) {
        accessValidator.verifyTenantAccess(tenantId);

        List<HybridEdgeAgent> agents = edgeAgentRepository.findByTenantIdOrderByRegisteredAtDesc(tenantId);
        Instant now = Instant.now();

        int onlineCount = 0;
        int staleCount = 0;
        int revokedCount = 0;
        List<EdgeAgentSummaryDto> summaries = new ArrayList<>();

        for (HybridEdgeAgent agent : agents) {
            EdgeAgentStatus effectiveStatus = agent.getStatus();
            if (effectiveStatus == EdgeAgentStatus.ONLINE && agent.getLastHeartbeatAt() != null) {
                if (Duration.between(agent.getLastHeartbeatAt(), now).getSeconds() > STALE_THRESHOLD_SECONDS) {
                    effectiveStatus = EdgeAgentStatus.STALE;
                    agent.setStatus(EdgeAgentStatus.STALE);
                    edgeAgentRepository.save(agent);
                }
            }

            if (effectiveStatus == EdgeAgentStatus.ONLINE) onlineCount++;
            else if (effectiveStatus == EdgeAgentStatus.STALE) staleCount++;
            else if (effectiveStatus == EdgeAgentStatus.REVOKED) revokedCount++;

            summaries.add(new EdgeAgentSummaryDto(
                agent.getId(),
                agent.getAgentIdentifier(),
                agent.getName(),
                agent.getSiteLabel(),
                effectiveStatus,
                agent.getCpuUtilizationPct(),
                agent.getMemoryUtilizationPct(),
                agent.getLocalBackendsCount(),
                agent.getLastHeartbeatAt(),
                agent.getRegisteredAt()
            ));
        }

        Map<String, Object> cloudDist = Map.of(
            "AWS", Map.of("status", "HEALTHY", "latencyMs", 24.5, "costSharePct", 42.0),
            "GCP", Map.of("status", "HEALTHY", "latencyMs", 28.2, "costSharePct", 31.0),
            "AZURE", Map.of("status", "HEALTHY", "latencyMs", 26.0, "costSharePct", 19.0),
            "ON_PREMISES", Map.of("status", onlineCount > 0 ? "HEALTHY" : "DEGRADED", "latencyMs", 12.1, "costSharePct", 8.0)
        );

        return new MultiCloudFleetSummaryDto(
            summaries,
            cloudDist,
            onlineCount,
            staleCount,
            revokedCount
        );
    }

    public static String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 digest unavailable", e);
        }
    }
}
