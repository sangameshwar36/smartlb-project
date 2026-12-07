package com.smartlb.smartlb_ai.service.multicloud;

import com.smartlb.smartlb_ai.dto.multicloud.*;
import com.smartlb.smartlb_ai.entity.HybridEdgeAgent;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.enums.EdgeAgentStatus;
import com.smartlb.smartlb_ai.enums.Role;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.HybridEdgeAgentRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("HybridEdgeAgentService Unit Tests")
class HybridEdgeAgentServiceTest {

    @Mock
    private HybridEdgeAgentRepository edgeAgentRepository;

    @Mock
    private TenantAccessValidator accessValidator;

    @Mock
    private AuditLoggingService auditLoggingService;

    private HybridEdgeAgentService edgeAgentService;

    private User testUser;

    @BeforeEach
    void setUp() {
        edgeAgentService = new HybridEdgeAgentService(
            edgeAgentRepository,
            accessValidator,
            auditLoggingService
        );

        testUser = User.builder()
            .id(100L)
            .email("admin@acme.com")
            .role(Role.ADMIN)
            .build();
    }

    @Test
    @DisplayName("registerAgent generates unique slb_agent_ token, hashes it, and logs audit event")
    void testRegisterAgentSuccess() {
        when(accessValidator.getCurrentUser()).thenReturn(testUser);
        when(edgeAgentRepository.existsByTenantIdAndName(1L, "datacenter-primary-agent")).thenReturn(false);

        EdgeAgentRegistrationRequest request = new EdgeAgentRegistrationRequest(
            "datacenter-primary-agent",
            "us-east-onprem-dc1"
        );

        EdgeAgentRegistrationResponse response = edgeAgentService.registerAgent(1L, request);

        assertThat(response.agentIdentifier()).startsWith("slb-ag-");
        assertThat(response.rawToken()).startsWith("slb_agent_");
        assertThat(response.status()).isEqualTo(EdgeAgentStatus.ONLINE);
        assertThat(response.launchCommand()).contains(response.rawToken());

        ArgumentCaptor<HybridEdgeAgent> captor = ArgumentCaptor.forClass(HybridEdgeAgent.class);
        verify(edgeAgentRepository).save(captor.capture());

        HybridEdgeAgent saved = captor.getValue();
        assertThat(saved.getTenantId()).isEqualTo(1L);
        assertThat(saved.getName()).isEqualTo("datacenter-primary-agent");
        assertThat(saved.getTokenHash()).isNotEmpty();
        assertThat(saved.getTokenHash()).isNotEqualTo(response.rawToken()); // Must be hashed

        verify(auditLoggingService).logEvent(
            eq(com.smartlb.smartlb_ai.enums.AuditCategory.SECURITY),
            eq("EDGE_AGENT_REGISTERED"),
            eq("admin@acme.com"),
            anyString(),
            eq(100L),
            eq(1L),
            eq("EDGE_AGENT"),
            eq(response.agentIdentifier()),
            eq(com.smartlb.smartlb_ai.enums.AuditStatus.SUCCESS),
            anyMap(),
            anyString(),
            anyString()
        );
    }

    @Test
    @DisplayName("processHeartbeat updates agent telemetry when valid token provided")
    void testProcessHeartbeatValidToken() {
        String rawToken = "slb_agent_test_token_123456789";
        String tokenHash = HybridEdgeAgentService.hashToken(rawToken);

        HybridEdgeAgent agent = HybridEdgeAgent.builder()
            .id(5L)
            .tenantId(1L)
            .agentIdentifier("slb-ag-001")
            .name("dc1-agent")
            .siteLabel("dc1")
            .tokenHash(tokenHash)
            .status(EdgeAgentStatus.ONLINE)
            .cpuUtilizationPct(10.0)
            .memoryUtilizationPct(20.0)
            .localBackendsCount(1)
            .lastHeartbeatAt(Instant.now().minus(30, ChronoUnit.SECONDS))
            .registeredAt(Instant.now().minus(1, ChronoUnit.DAYS))
            .build();

        when(edgeAgentRepository.findByTenantIdAndAgentIdentifier(1L, "slb-ag-001"))
            .thenReturn(Optional.of(agent));

        EdgeAgentHeartbeatRequest request = new EdgeAgentHeartbeatRequest(
            "slb-ag-001",
            "dc1",
            34.5,
            62.0,
            List.of(
                new EdgeBackendTelemetry("192.168.1.10", 8080, true, 1.5),
                new EdgeBackendTelemetry("192.168.1.11", 8080, true, 2.1)
            )
        );

        EdgeAgentHeartbeatResponse resp = edgeAgentService.processHeartbeat(1L, rawToken, request);

        assertThat(resp.agentIdentifier()).isEqualTo("slb-ag-001");
        assertThat(resp.status()).isEqualTo(EdgeAgentStatus.ONLINE);
        assertThat(resp.nextHeartbeatIntervalSec()).isEqualTo(15);

        assertThat(agent.getCpuUtilizationPct()).isEqualTo(34.5);
        assertThat(agent.getMemoryUtilizationPct()).isEqualTo(62.0);
        assertThat(agent.getLocalBackendsCount()).isEqualTo(2);
        verify(edgeAgentRepository).save(agent);
    }

    @Test
    @DisplayName("processHeartbeat rejects invalid token with AccessDeniedException")
    void testProcessHeartbeatInvalidToken() {
        String rawToken = "slb_agent_legitimate_token";
        String tokenHash = HybridEdgeAgentService.hashToken(rawToken);

        HybridEdgeAgent agent = HybridEdgeAgent.builder()
            .id(5L)
            .tenantId(1L)
            .agentIdentifier("slb-ag-001")
            .tokenHash(tokenHash)
            .status(EdgeAgentStatus.ONLINE)
            .build();

        when(edgeAgentRepository.findByTenantIdAndAgentIdentifier(1L, "slb-ag-001"))
            .thenReturn(Optional.of(agent));

        EdgeAgentHeartbeatRequest request = new EdgeAgentHeartbeatRequest(
            "slb-ag-001", "dc1", 10.0, 20.0, List.of()
        );

        assertThatThrownBy(() -> edgeAgentService.processHeartbeat(1L, "slb_agent_invalid_forged_token", request))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("Invalid agent authentication token");
    }

    @Test
    @DisplayName("revokeAgent marks agent REVOKED and invalidates token hash")
    void testRevokeAgent() {
        when(accessValidator.getCurrentUser()).thenReturn(testUser);

        HybridEdgeAgent agent = HybridEdgeAgent.builder()
            .id(10L)
            .tenantId(2L)
            .agentIdentifier("slb-ag-revoke-me")
            .name("revokable-agent")
            .siteLabel("dc2")
            .tokenHash("some_valid_hash")
            .status(EdgeAgentStatus.ONLINE)
            .build();

        when(edgeAgentRepository.findByTenantIdAndAgentIdentifier(2L, "slb-ag-revoke-me"))
            .thenReturn(Optional.of(agent));

        edgeAgentService.revokeAgent(2L, "slb-ag-revoke-me");

        assertThat(agent.getStatus()).isEqualTo(EdgeAgentStatus.REVOKED);
        assertThat(agent.getTokenHash()).startsWith("REVOKED_");
        verify(edgeAgentRepository).save(agent);
    }

    @Test
    @DisplayName("getFleetSummary transitions stale agents (>120s) and returns counts")
    void testGetFleetSummaryStaleTransition() {
        HybridEdgeAgent activeAgent = HybridEdgeAgent.builder()
            .id(1L)
            .tenantId(1L)
            .agentIdentifier("slb-ag-active")
            .name("active-1")
            .siteLabel("site-a")
            .status(EdgeAgentStatus.ONLINE)
            .lastHeartbeatAt(Instant.now().minus(10, ChronoUnit.SECONDS))
            .registeredAt(Instant.now())
            .build();

        HybridEdgeAgent staleAgent = HybridEdgeAgent.builder()
            .id(2L)
            .tenantId(1L)
            .agentIdentifier("slb-ag-stale")
            .name("stale-1")
            .siteLabel("site-b")
            .status(EdgeAgentStatus.ONLINE)
            .lastHeartbeatAt(Instant.now().minus(150, ChronoUnit.SECONDS)) // > 120s threshold
            .registeredAt(Instant.now())
            .build();

        when(edgeAgentRepository.findByTenantIdOrderByRegisteredAtDesc(1L))
            .thenReturn(List.of(activeAgent, staleAgent));

        MultiCloudFleetSummaryDto summary = edgeAgentService.getFleetSummary(1L);

        assertThat(summary.totalAgentsOnline()).isEqualTo(1);
        assertThat(summary.totalAgentsStale()).isEqualTo(1);
        assertThat(summary.cloudDistribution()).containsKey("AWS");
        assertThat(summary.cloudDistribution()).containsKey("ON_PREMISES");
    }
}
