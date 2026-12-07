package com.smartlb.smartlb_ai.service.billing;

import com.smartlb.smartlb_ai.dto.billing.SubscriptionPlanResponse;
import com.smartlb.smartlb_ai.dto.billing.TenantSubscriptionResponse;
import com.smartlb.smartlb_ai.entity.SubscriptionHistory;
import com.smartlb.smartlb_ai.entity.SubscriptionPlan;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.TenantSubscription;
import com.smartlb.smartlb_ai.enums.PlanTier;
import com.smartlb.smartlb_ai.enums.SubscriptionStatus;
import com.smartlb.smartlb_ai.repository.SubscriptionHistoryRepository;
import com.smartlb.smartlb_ai.repository.SubscriptionPlanRepository;
import com.smartlb.smartlb_ai.repository.TenantRepository;
import com.smartlb.smartlb_ai.repository.TenantSubscriptionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("SubscriptionLifecycleService Unit Tests")
class SubscriptionLifecycleServiceTest {

    @Mock private TenantSubscriptionRepository subscriptionRepository;
    @Mock private SubscriptionPlanRepository planRepository;
    @Mock private SubscriptionHistoryRepository historyRepository;
    @Mock private TenantRepository tenantRepository;
    @Mock private SubscriptionPlanService planService;

    @InjectMocks
    private SubscriptionLifecycleService lifecycleService;

    private Tenant tenant;
    private SubscriptionPlan freePlan;
    private SubscriptionPlan proPlan;

    @BeforeEach
    void setUp() {
        tenant = Tenant.builder().id(100L).name("Acme Corp").slug("acme").build();

        freePlan = SubscriptionPlan.builder()
            .id(1L)
            .planKey("free")
            .name("Free Tier")
            .tier(PlanTier.FREE)
            .priceMonthly(BigDecimal.ZERO)
            .build();

        proPlan = SubscriptionPlan.builder()
            .id(2L)
            .planKey("professional")
            .name("Professional")
            .tier(PlanTier.PROFESSIONAL)
            .priceMonthly(new BigDecimal("99.00"))
            .build();
    }

    @Test
    @DisplayName("Auto-creates default free subscription if tenant has none")
    void testGetOrCreateDefaultSubscription() {
        when(subscriptionRepository.findByTenantId(100L)).thenReturn(Optional.empty());
        when(tenantRepository.findById(100L)).thenReturn(Optional.of(tenant));
        when(planRepository.findByTierAndIsActiveTrue(PlanTier.FREE)).thenReturn(Optional.of(freePlan));
        when(subscriptionRepository.save(any(TenantSubscription.class))).thenAnswer(i -> i.getArgument(0));

        TenantSubscription sub = lifecycleService.getOrCreateTenantSubscription(100L);

        assertThat(sub).isNotNull();
        assertThat(sub.getPlan().getPlanKey()).isEqualTo("free");
        assertThat(sub.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        verify(historyRepository).save(any(SubscriptionHistory.class));
    }

    @Test
    @DisplayName("Upgrades plan and logs audit record")
    void testUpgradePlan() {
        Instant now = Instant.now();
        TenantSubscription sub = TenantSubscription.builder()
            .id(50L)
            .tenantId(100L)
            .tenantName("Acme Corp")
            .plan(freePlan)
            .status(SubscriptionStatus.ACTIVE)
            .currentPeriodStart(now)
            .currentPeriodEnd(now.plus(30, ChronoUnit.DAYS))
            .build();

        when(subscriptionRepository.findByTenantId(100L)).thenReturn(Optional.of(sub));
        when(planService.getPlanEntityByKey("professional")).thenReturn(proPlan);
        when(subscriptionRepository.save(any(TenantSubscription.class))).thenAnswer(i -> i.getArgument(0));
        when(planService.toResponse(proPlan)).thenReturn(new SubscriptionPlanResponse(
            2L, "professional", "Professional", "", PlanTier.PROFESSIONAL,
            new BigDecimal("99.00"), "USD", 20, 50, 10_000_000L, 1000L,
            BigDecimal.ZERO, true, true, true, true, false, false, true, now, now
        ));

        TenantSubscriptionResponse response = lifecycleService.selectPlan(100L, "professional", "admin");

        assertThat(response.plan().planKey()).isEqualTo("professional");
        verify(historyRepository).save(any(SubscriptionHistory.class));
    }

    @Test
    @DisplayName("Cancels subscription at period end")
    void testCancelSubscription() {
        Instant now = Instant.now();
        TenantSubscription sub = TenantSubscription.builder()
            .id(50L)
            .tenantId(100L)
            .tenantName("Acme Corp")
            .plan(proPlan)
            .status(SubscriptionStatus.ACTIVE)
            .currentPeriodStart(now)
            .currentPeriodEnd(now.plus(30, ChronoUnit.DAYS))
            .cancelAtPeriodEnd(false)
            .build();

        when(subscriptionRepository.findByTenantId(100L)).thenReturn(Optional.of(sub));
        when(subscriptionRepository.save(any(TenantSubscription.class))).thenAnswer(i -> i.getArgument(0));
        when(planService.toResponse(proPlan)).thenReturn(new SubscriptionPlanResponse(
            2L, "professional", "Professional", "", PlanTier.PROFESSIONAL,
            new BigDecimal("99.00"), "USD", 20, 50, 10_000_000L, 1000L,
            BigDecimal.ZERO, true, true, true, true, false, false, true, now, now
        ));

        TenantSubscriptionResponse response = lifecycleService.cancelSubscription(100L, "Moving away", "user1");

        assertThat(response.cancelAtPeriodEnd()).isTrue();
        assertThat(response.cancelledAt()).isNotNull();
    }
}
