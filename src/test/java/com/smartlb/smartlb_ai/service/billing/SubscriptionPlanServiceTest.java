package com.smartlb.smartlb_ai.service.billing;

import com.smartlb.smartlb_ai.dto.billing.SubscriptionPlanRequest;
import com.smartlb.smartlb_ai.dto.billing.SubscriptionPlanResponse;
import com.smartlb.smartlb_ai.entity.SubscriptionPlan;
import com.smartlb.smartlb_ai.enums.PlanTier;
import com.smartlb.smartlb_ai.exception.ConflictException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.SubscriptionPlanRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("SubscriptionPlanService Unit Tests")
class SubscriptionPlanServiceTest {

    @Mock
    private SubscriptionPlanRepository planRepository;

    @InjectMocks
    private SubscriptionPlanService planService;

    @Test
    @DisplayName("Lists all active plans")
    void testGetActivePlans() {
        SubscriptionPlan plan = SubscriptionPlan.builder()
            .id(1L)
            .planKey("free")
            .name("Free Tier")
            .tier(PlanTier.FREE)
            .priceMonthly(BigDecimal.ZERO)
            .currency("USD")
            .maxWebsites(1)
            .isActive(true)
            .build();

        when(planRepository.findByIsActiveTrue()).thenReturn(List.of(plan));

        List<SubscriptionPlanResponse> result = planService.getActivePlans();
        assertThat(result).hasSize(1);
        assertThat(result.get(0).planKey()).isEqualTo("free");
    }

    @Test
    @DisplayName("Creates new plan successfully")
    void testCreatePlan() {
        SubscriptionPlanRequest req = new SubscriptionPlanRequest(
            "custom-team",
            "Custom Team",
            "Team plan",
            PlanTier.CUSTOM,
            new BigDecimal("49.00"),
            "USD",
            10,
            20,
            2_000_000L,
            50_000_000_000L,
            new BigDecimal("0.0400"),
            true,
            false,
            true,
            false,
            false,
            false,
            true
        );

        when(planRepository.existsByPlanKey("custom-team")).thenReturn(false);
        when(planRepository.save(any(SubscriptionPlan.class))).thenAnswer(i -> {
            SubscriptionPlan saved = i.getArgument(0);
            saved.setId(10L);
            return saved;
        });

        SubscriptionPlanResponse response = planService.createPlan(req);
        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.name()).isEqualTo("Custom Team");
    }

    @Test
    @DisplayName("Rejects creation with duplicate planKey")
    void testCreatePlanDuplicateKeyThrows() {
        SubscriptionPlanRequest req = new SubscriptionPlanRequest(
            "starter",
            "Starter",
            null,
            PlanTier.STARTER,
            new BigDecimal("29.00"),
            "USD",
            5,
            10,
            1_000_000L,
            10_000_000L,
            new BigDecimal("0.0500"),
            false, false, false, false, false, false, true
        );

        when(planRepository.existsByPlanKey("starter")).thenReturn(true);

        assertThatThrownBy(() -> planService.createPlan(req))
            .isInstanceOf(ConflictException.class)
            .hasMessageContaining("already exists");
    }
}

