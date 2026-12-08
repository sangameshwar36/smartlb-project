package com.smartlb.smartlb_ai.service;

import com.smartlb.smartlb_ai.dto.*;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import com.smartlb.smartlb_ai.exception.AccessDeniedException;
import com.smartlb.smartlb_ai.exception.ConflictException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("BackendServerService Unit Tests")
class BackendServerServiceTest {

    @Mock private BackendServerRepository serverRepository;
    @Mock private TenantAccessValidator accessValidator;
    @Mock private com.smartlb.smartlb_ai.service.state.BackendStateTracker backendStateTracker;
    @Mock private com.smartlb.smartlb_ai.service.billing.QuotaEnforcementService quotaEnforcementService;

    @InjectMocks
    private BackendServerService serverService;

    private Tenant tenant;
    private Website website;
    private BackendServer server;

    @BeforeEach
    void setUp() {
        tenant = Tenant.builder().id(10L).name("Acme Corp").slug("acme-corp").build();
        website = Website.builder().id(100L).tenant(tenant).name("App").domain("app.acme.com").status(WebsiteStatus.ACTIVE).build();
        server = BackendServer.builder()
            .id(500L)
            .website(website)
            .name("App Node 1")
            .host("10.0.0.1")
            .port(8080)
            .weight(5)
            .enabled(true)
            .createdAt(Instant.now())
            .updatedAt(Instant.now())
            .build();
    }

    @Test
    @DisplayName("registerServer succeeds with valid inputs and default weight")
    void registerServer_succeeds() {
        when(accessValidator.verifyAndGetWebsite(10L, 100L)).thenReturn(website);
        when(serverRepository.existsByWebsiteAndHostAndPort(website, "10.0.0.1", 8080)).thenReturn(false);
        when(serverRepository.save(any(BackendServer.class))).thenAnswer(invocation -> {
            BackendServer s = invocation.getArgument(0);
            s.setId(500L);
            return s;
        });

        CreateBackendServerRequest request = new CreateBackendServerRequest("App Node 1", "10.0.0.1", 8080, 5, true);
        BackendServerResponse response = serverService.registerServer(10L, 100L, request);

        assertThat(response).isNotNull();
        assertThat(response.id()).isEqualTo(500L);
        assertThat(response.host()).isEqualTo("10.0.0.1");
        assertThat(response.port()).isEqualTo(8080);
        assertThat(response.weight()).isEqualTo(5);
        assertThat(response.enabled()).isTrue();
    }

    @Test
    @DisplayName("registerServer throws ConflictException on duplicate host:port for the website")
    void registerServer_duplicate_throwsConflict() {
        when(accessValidator.verifyAndGetWebsite(10L, 100L)).thenReturn(website);
        when(serverRepository.existsByWebsiteAndHostAndPort(website, "10.0.0.1", 8080)).thenReturn(true);

        CreateBackendServerRequest request = new CreateBackendServerRequest("App Node 1", "10.0.0.1", 8080, 1, true);

        assertThatThrownBy(() -> serverService.registerServer(10L, 100L, request))
            .isInstanceOf(ConflictException.class)
            .hasMessageContaining("already registered");

        verify(serverRepository, never()).save(any());
    }

    @Test
    @DisplayName("registerServer reports a duplicate (409) before checking the plan quota")
    void registerServer_duplicate_checkedBeforeQuota() {
        when(accessValidator.verifyAndGetWebsite(10L, 100L)).thenReturn(website);
        when(serverRepository.existsByWebsiteAndHostAndPort(website, "10.0.0.1", 8080)).thenReturn(true);

        CreateBackendServerRequest request = new CreateBackendServerRequest("App Node 1", " 10.0.0.1 ", 8080, 1, true);

        assertThatThrownBy(() -> serverService.registerServer(10L, 100L, request))
            .isInstanceOf(ConflictException.class);

        verify(quotaEnforcementService, never()).validateBackendServerCreationQuota(any(), any());
    }

    @Test
    @DisplayName("getServers returns paginated list")
    void getServers_returnsPage() {
        when(accessValidator.verifyAndGetWebsite(10L, 100L)).thenReturn(website);
        when(serverRepository.findByWebsite(eq(website), any()))
            .thenReturn(new PageImpl<>(List.of(server), PageRequest.of(0, 10), 1));

        PageResponse<BackendServerResponse> response = serverService.getServers(10L, 100L, PageRequest.of(0, 10));

        assertThat(response.totalElements()).isEqualTo(1);
        assertThat(response.content().get(0).name()).isEqualTo("App Node 1");
    }

    @Test
    @DisplayName("updateServerStatus toggles enabled state without altering other fields")
    void updateServerStatus_succeeds() {
        when(accessValidator.verifyAndGetServer(10L, 100L, 500L)).thenReturn(server);
        when(serverRepository.save(any(BackendServer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UpdateBackendServerStatusRequest request = new UpdateBackendServerStatusRequest(false);
        BackendServerResponse response = serverService.updateServerStatus(10L, 100L, 500L, request);

        assertThat(response.enabled()).isFalse();
        assertThat(response.host()).isEqualTo("10.0.0.1");
    }

    @Test
    @DisplayName("deleteServer removes server from website")
    void deleteServer_succeeds() {
        when(accessValidator.verifyAndGetServer(10L, 100L, 500L)).thenReturn(server);

        serverService.deleteServer(10L, 100L, 500L);

        verify(serverRepository).delete(server);
    }
}
