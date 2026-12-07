package com.smartlb.smartlb_ai.service.billing;

import com.smartlb.smartlb_ai.entity.SubscriptionPlan;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.TenantSubscription;
import com.smartlb.smartlb_ai.enums.PlanTier;
import com.smartlb.smartlb_ai.enums.SubscriptionStatus;
import com.smartlb.smartlb_ai.exception.QuotaExceededException;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("QuotaEnforcementService Unit Tests")
class QuotaEnforcementServiceTest {

    @Mock private SubscriptionLifecycleService lifecycleService;
    @Mock private UsageMeteringService usageMeteringService;
    @Mock private WebsiteRepository websiteRepository;
    @Mock private BackendServerRepository backendRepository;

    @InjectMocks
    private QuotaEnforcementService quotaService;

    private Tenant tenant;
    private SubscriptionPlan freePlan;
    private TenantSubscription subscription;

    @BeforeEach
    void setUp() {
        tenant = Tenant.builder().id(10L).name("Acme").build();
        freePlan = SubscriptionPlan.builder()
            .planKey("free")
            .name("Free Tier")
            .tier(PlanTier.FREE)
            .maxWebsites(1)
            .maxBackendsPerWebsite(2)
            .allowIntelligentRouting(false)
            .allowMultiRegion(false)
            .build();

        subscription = TenantSubscription.builder()
            .tenantId(10L)
            .tenantName("Acme")
            .plan(freePlan)
            .status(SubscriptionStatus.ACTIVE)
            .build();
    }

    @Test
    @DisplayName("Throws QuotaExceededException when website limit is reached")
    void testWebsiteQuotaExceeded() {
        when(lifecycleService.getOrCreateTenantSubscription(10L)).thenReturn(subscription);
        when(websiteRepository.countByTenantId(10L)).thenReturn(1L);

        assertThatThrownBy(() -> quotaService.validateWebsiteCreationQuota(10L))
            .isInstanceOf(QuotaExceededException.class)
            .hasMessageContaining("Website quota reached");
    }

    @Test
    @DisplayName("Allows website creation when quota has headroom")
    void testWebsiteQuotaAllowed() {
        when(lifecycleService.getOrCreateTenantSubscription(10L)).thenReturn(subscription);
        when(websiteRepository.countByTenantId(10L)).thenReturn(0L);

        assertThatCode(() -> quotaService.validateWebsiteCreationQuota(10L))
            .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Throws QuotaExceededException when intelligent routing is not allowed on plan")
    void testIntelligentRoutingFeatureGated() {
        when(lifecycleService.getOrCreateTenantSubscription(10L)).thenReturn(subscription);

        assertThatThrownBy(() -> quotaService.validateIntelligentRoutingQuota(10L))
            .isInstanceOf(QuotaExceededException.class)
            .hasMessageContaining("Intelligent AI routing is not included");
    }

    @Test
    @DisplayName("Throws QuotaExceededException if tenant subscription is suspended")
    void testSuspendedSubscriptionBlocksAccess() {
        subscription.setStatus(SubscriptionStatus.SUSPENDED);
        when(lifecycleService.getOrCreateTenantSubscription(10L)).thenReturn(subscription);

        assertThatThrownBy(() -> quotaService.validateWebsiteCreationQuota(10L))
            .isInstanceOf(QuotaExceededException.class)
            .hasMessageContaining("SUSPENDED");
    }
}
