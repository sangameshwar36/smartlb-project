package com.smartlb.smartlb_ai.service;

import com.smartlb.smartlb_ai.dto.CreateWebsiteRequest;
import com.smartlb.smartlb_ai.dto.PageResponse;
import com.smartlb.smartlb_ai.dto.UpdateWebsiteRequest;
import com.smartlb.smartlb_ai.dto.WebsiteResponse;
import com.smartlb.smartlb_ai.entity.RoutingPolicy;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import com.smartlb.smartlb_ai.exception.AccessDeniedException;
import com.smartlb.smartlb_ai.exception.ConflictException;
import com.smartlb.smartlb_ai.repository.RoutingPolicyRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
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
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("WebsiteService Unit Tests")
class WebsiteServiceTest {

    @Mock private WebsiteRepository websiteRepository;
    @Mock private RoutingPolicyRepository routingPolicyRepository;
    @Mock private TenantAccessValidator accessValidator;
    @Mock private com.smartlb.smartlb_ai.service.billing.QuotaEnforcementService quotaEnforcementService;

    @InjectMocks
    private WebsiteService websiteService;

    private Tenant tenant;
    private Website website;

    @BeforeEach
    void setUp() {
        tenant = Tenant.builder().id(10L).name("Acme Corp").slug("acme-corp").build();
        website = Website.builder()
            .id(100L)
            .tenant(tenant)
            .name("Main Web App")
            .domain("app.acme.com")
            .description("Production application")
            .status(WebsiteStatus.ACTIVE)
            .createdAt(Instant.now())
            .updatedAt(Instant.now())
            .servers(new ArrayList<>())
            .build();
    }

    @Test
    @DisplayName("Website creation succeeds and sets default ROUND_ROBIN routing policy")
    void createWebsite_succeeds() {
        when(accessValidator.verifyAndGetTenant(10L)).thenReturn(tenant);
        when(websiteRepository.existsByDomain("app.acme.com")).thenReturn(false);
        when(websiteRepository.save(any(Website.class))).thenAnswer(invocation -> {
            Website w = invocation.getArgument(0);
            w.setId(100L);
            return w;
        });
        when(routingPolicyRepository.save(any(RoutingPolicy.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CreateWebsiteRequest request = new CreateWebsiteRequest("Main Web App", "app.acme.com", "Production application");
        WebsiteResponse response = websiteService.createWebsite(10L, request);

        assertThat(response).isNotNull();
        assertThat(response.id()).isEqualTo(100L);
        assertThat(response.domain()).isEqualTo("app.acme.com");
        assertThat(response.routingStrategy()).isEqualTo(RoutingStrategy.ROUND_ROBIN);
        verify(websiteRepository).save(any(Website.class));
        verify(routingPolicyRepository).save(any(RoutingPolicy.class));
    }

    @Test
    @DisplayName("Website creation fails with 409 Conflict when domain is already registered")
    void createWebsite_duplicateDomain_throwsConflict() {
        when(accessValidator.verifyAndGetTenant(10L)).thenReturn(tenant);
        when(websiteRepository.existsByDomain("app.acme.com")).thenReturn(true);

        CreateWebsiteRequest request = new CreateWebsiteRequest("Duplicate", "app.acme.com", "Desc");

        assertThatThrownBy(() -> websiteService.createWebsite(10L, request))
            .isInstanceOf(ConflictException.class)
            .hasMessageContaining("already registered");

        verify(websiteRepository, never()).save(any());
    }

    @Test
    @DisplayName("Website creation fails when user has no access to tenant")
    void createWebsite_unauthorizedTenant_throwsAccessDenied() {
        when(accessValidator.verifyAndGetTenant(999L)).thenThrow(new AccessDeniedException("No access"));

        CreateWebsiteRequest request = new CreateWebsiteRequest("Web", "web.com", null);

        assertThatThrownBy(() -> websiteService.createWebsite(999L, request))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("getWebsites returns paginated responses for authorized tenant")
    void getWebsites_returnsPage() {
        when(accessValidator.verifyAndGetTenant(10L)).thenReturn(tenant);
        when(websiteRepository.findByTenant(eq(tenant), any()))
            .thenReturn(new PageImpl<>(List.of(website), PageRequest.of(0, 10), 1));

        PageResponse<WebsiteResponse> response = websiteService.getWebsites(10L, PageRequest.of(0, 10));

        assertThat(response.totalElements()).isEqualTo(1);
        assertThat(response.content()).hasSize(1);
        assertThat(response.content().get(0).name()).isEqualTo("Main Web App");
    }

    @Test
    @DisplayName("getWebsiteById returns details for authorized website")
    void getWebsiteById_succeeds() {
        when(accessValidator.verifyAndGetWebsite(10L, 100L)).thenReturn(website);

        WebsiteResponse response = websiteService.getWebsiteById(10L, 100L);

        assertThat(response.id()).isEqualTo(100L);
        assertThat(response.domain()).isEqualTo("app.acme.com");
    }

    @Test
    @DisplayName("updateWebsite modifies mutable attributes")
    void updateWebsite_succeeds() {
        when(accessValidator.verifyAndGetWebsite(10L, 100L)).thenReturn(website);
        when(websiteRepository.save(any(Website.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UpdateWebsiteRequest request = new UpdateWebsiteRequest("Renamed App", "New desc", WebsiteStatus.INACTIVE);
        WebsiteResponse response = websiteService.updateWebsite(10L, 100L, request);

        assertThat(response.name()).isEqualTo("Renamed App");
        assertThat(response.description()).isEqualTo("New desc");
        assertThat(response.status()).isEqualTo(WebsiteStatus.INACTIVE);
    }

    @Test
    @DisplayName("deleteWebsite cascades removal of website")
    void deleteWebsite_succeeds() {
        when(accessValidator.verifyAndGetWebsite(10L, 100L)).thenReturn(website);

        websiteService.deleteWebsite(10L, 100L);

        verify(websiteRepository).delete(website);
    }
}
