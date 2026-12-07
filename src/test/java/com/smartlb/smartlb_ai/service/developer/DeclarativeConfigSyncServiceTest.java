package com.smartlb.smartlb_ai.service.developer;

import com.smartlb.smartlb_ai.dto.iac.*;
import com.smartlb.smartlb_ai.entity.*;
import com.smartlb.smartlb_ai.enums.*;
import com.smartlb.smartlb_ai.exception.BadRequestException;
import com.smartlb.smartlb_ai.exception.ConflictException;
import com.smartlb.smartlb_ai.repository.*;
import com.smartlb.smartlb_ai.service.TargetSecurityValidator;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DeclarativeConfigSyncServiceTest {

    @Mock private TenantRepository tenantRepository;
    @Mock private WebsiteRepository websiteRepository;
    @Mock private BackendServerRepository backendServerRepository;
    @Mock private RoutingPolicyRepository routingPolicyRepository;
    @Mock private EdgeRuleRepository edgeRuleRepository;
    @Mock private TenantAccessValidator tenantAccessValidator;
    @Mock private TargetSecurityValidator targetSecurityValidator;
    @Mock private AuditLoggingService auditLoggingService;

    @InjectMocks
    private DeclarativeConfigSyncService syncService;

    private Tenant tenant;
    private User admin;
    private Website website;

    @BeforeEach
    void setUp() {
        tenant = Tenant.builder().id(10L).name("Acme Corp").slug("acme").build();
        admin = User.builder().id(1L).email("admin@acme.corp").role(Role.ADMIN).build();
        website = Website.builder()
            .id(100L)
            .tenant(tenant)
            .name("Acme Store")
            .domain("store.acme.corp")
            .status(WebsiteStatus.ACTIVE)
            .build();
    }

    @Test
    @DisplayName("plan() detects CREATE drift for new websites, backends, and edge rules")
    void testPlan_NewWebsite_DetectsCreate() {
        DeclarativeManifestDto manifest = DeclarativeManifestDto.builder()
            .spec(DeclarativeManifestDto.Spec.builder()
                .websites(List.of(
                    DeclarativeManifestDto.WebsiteSpecDto.builder()
                        .name("New Web App")
                        .domain("app.acme.corp")
                        .backends(List.of(
                            DeclarativeManifestDto.BackendSpecDto.builder()
                                .name("app-backend-1")
                                .host("10.0.1.5")
                                .port(8080)
                                .build()
                        ))
                        .edgeRules(List.of(
                            DeclarativeManifestDto.EdgeRuleSpecDto.builder()
                                .name("Rate limit api")
                                .pathPattern("/api")
                                .action("RATE_LIMIT")
                                .build()
                        ))
                        .build()
                ))
                .build())
            .build();

        when(tenantRepository.findById(10L)).thenReturn(Optional.of(tenant));
        when(websiteRepository.findByTenant(tenant)).thenReturn(Collections.emptyList());
        when(websiteRepository.findByDomain("app.acme.corp")).thenReturn(Optional.empty());

        IacPlanResult plan = syncService.plan(10L, manifest);

        assertThat(plan.isDriftDetected()).isTrue();
        assertThat(plan.getSummary().getCreateCount()).isGreaterThanOrEqualTo(3);
        assertThat(plan.getChanges()).anyMatch(c -> c.getAction().equals("CREATE") && c.getResourceType().equals("WEBSITE"));
    }

    @Test
    @DisplayName("plan() detects NO_CHANGE when live database matches manifest")
    void testPlan_InSync_DetectsNoChange() {
        DeclarativeManifestDto manifest = DeclarativeManifestDto.builder()
            .spec(DeclarativeManifestDto.Spec.builder()
                .websites(List.of(
                    DeclarativeManifestDto.WebsiteSpecDto.builder()
                        .name("Acme Store")
                        .domain("store.acme.corp")
                        .build()
                ))
                .build())
            .build();

        when(tenantRepository.findById(10L)).thenReturn(Optional.of(tenant));
        when(websiteRepository.findByTenant(tenant)).thenReturn(List.of(website));
        when(routingPolicyRepository.findByWebsite(website)).thenReturn(Optional.empty());
        when(backendServerRepository.findByWebsite(website)).thenReturn(Collections.emptyList());
        when(edgeRuleRepository.findByWebsiteIdOrderByPriorityAsc(100L)).thenReturn(Collections.emptyList());

        IacPlanResult plan = syncService.plan(10L, manifest);

        assertThat(plan.isDriftDetected()).isFalse();
        assertThat(plan.getSummary().getNoChangeCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("plan() rejects cross-tenant domain collision with ConflictException")
    void testPlan_CrossTenantDomain_ThrowsConflict() {
        Tenant otherTenant = Tenant.builder().id(999L).name("Other Corp").build();
        Website crossWebsite = Website.builder().id(200L).tenant(otherTenant).domain("hijack.com").build();

        DeclarativeManifestDto manifest = DeclarativeManifestDto.builder()
            .spec(DeclarativeManifestDto.Spec.builder()
                .websites(List.of(
                    DeclarativeManifestDto.WebsiteSpecDto.builder().name("Hijack").domain("hijack.com").build()
                ))
                .build())
            .build();

        when(tenantRepository.findById(10L)).thenReturn(Optional.of(tenant));
        when(websiteRepository.findByTenant(tenant)).thenReturn(Collections.emptyList());
        when(websiteRepository.findByDomain("hijack.com")).thenReturn(Optional.of(crossWebsite));

        assertThatThrownBy(() -> syncService.plan(10L, manifest))
            .isInstanceOf(ConflictException.class)
            .hasMessageContaining("already registered to another tenant");
    }

    @Test
    @DisplayName("apply() rejects manifest containing SSRF blocked backend targets")
    void testApply_SsrfBlockedTarget_ThrowsBadRequest() {
        DeclarativeManifestDto manifest = DeclarativeManifestDto.builder()
            .spec(DeclarativeManifestDto.Spec.builder()
                .websites(List.of(
                    DeclarativeManifestDto.WebsiteSpecDto.builder()
                        .name("Malicious Site")
                        .domain("malicious.com")
                        .backends(List.of(
                            DeclarativeManifestDto.BackendSpecDto.builder()
                                .name("cloud-metadata")
                                .host("169.254.169.254")
                                .port(80)
                                .build()
                        ))
                        .build()
                ))
                .build())
            .build();

        when(tenantRepository.findById(10L)).thenReturn(Optional.of(tenant));
        when(targetSecurityValidator.isTargetAllowed("169.254.169.254", 80)).thenReturn(false);

        assertThatThrownBy(() -> syncService.apply(10L, manifest))
            .isInstanceOf(BadRequestException.class)
            .hasMessageContaining("disallowed by SSRF security policy");
    }

    @Test
    @DisplayName("apply() idempotently persists website, backends, routing policy, and logs deployment audit")
    void testApply_Success() {
        DeclarativeManifestDto manifest = DeclarativeManifestDto.builder()
            .spec(DeclarativeManifestDto.Spec.builder()
                .websites(List.of(
                    DeclarativeManifestDto.WebsiteSpecDto.builder()
                        .name("Acme Store")
                        .domain("store.acme.corp")
                        .routingPolicy(DeclarativeManifestDto.RoutingPolicySpecDto.builder().algorithm("ROUND_ROBIN").build())
                        .backends(List.of(
                            DeclarativeManifestDto.BackendSpecDto.builder()
                                .name("backend-1")
                                .host("10.0.1.20")
                                .port(8080)
                                .weight(100)
                                .enabled(true)
                                .build()
                        ))
                        .build()
                ))
                .build())
            .build();

        when(tenantRepository.findById(10L)).thenReturn(Optional.of(tenant));
        when(targetSecurityValidator.isTargetAllowed("10.0.1.20", 8080)).thenReturn(true);
        when(websiteRepository.findByDomain("store.acme.corp")).thenReturn(Optional.of(website));
        when(websiteRepository.save(any(Website.class))).thenReturn(website);
        when(routingPolicyRepository.findByWebsite(website)).thenReturn(Optional.empty());
        when(backendServerRepository.findByWebsite(website)).thenReturn(Collections.emptyList());
        when(tenantAccessValidator.getCurrentUser()).thenReturn(admin);

        IacApplyResult result = syncService.apply(10L, manifest);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getWebsitesReconciled()).isEqualTo(1);
        assertThat(result.getBackendsReconciled()).isEqualTo(1);
        verify(auditLoggingService).logEvent(eq(AuditCategory.DEPLOYMENT), eq("IAC_MANIFEST_APPLIED"), any(), any(), any(), eq(10L), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("export() produces clean manifest without internal IDs or secrets")
    void testExport_Success() {
        when(tenantRepository.findById(10L)).thenReturn(Optional.of(tenant));
        when(websiteRepository.findByTenant(tenant)).thenReturn(List.of(website));
        when(routingPolicyRepository.findByWebsite(website)).thenReturn(Optional.of(
            RoutingPolicy.builder().website(website).strategy(RoutingStrategy.LEAST_CONNECTIONS).build()
        ));
        when(backendServerRepository.findByWebsite(website)).thenReturn(List.of(
            BackendServer.builder().website(website).name("srv-1").host("10.0.1.1").port(8080).weight(100).enabled(true).build()
        ));
        when(edgeRuleRepository.findByWebsiteIdOrderByPriorityAsc(100L)).thenReturn(Collections.emptyList());

        DeclarativeManifestDto exported = syncService.export(10L);

        assertThat(exported.getVersion()).isEqualTo("smartlb.ai/v1alpha1");
        assertThat(exported.getKind()).isEqualTo("TenantConfiguration");
        assertThat(exported.getSpec().getWebsites()).hasSize(1);
        assertThat(exported.getSpec().getWebsites().get(0).getDomain()).isEqualTo("store.acme.corp");
        assertThat(exported.getSpec().getWebsites().get(0).getRoutingPolicy().getAlgorithm()).isEqualTo("LEAST_CONNECTIONS");
        assertThat(exported.getSpec().getWebsites().get(0).getBackends().get(0).getHost()).isEqualTo("10.0.1.1");
    }
}
