package com.smartlb.smartlb_ai.service.billing;

import com.smartlb.smartlb_ai.entity.SubscriptionPlan;
import com.smartlb.smartlb_ai.entity.UsageAggregate;
import com.smartlb.smartlb_ai.enums.PlanTier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("BillingCalculationService Unit Tests")
class BillingCalculationServiceTest {

    private final BillingCalculationService calculationService = new BillingCalculationService();

    @Test
    @DisplayName("Calculates exact base plan price when usage is within quota")
    void testCalculateBillWithinQuota() {
        SubscriptionPlan plan = SubscriptionPlan.builder()
            .planKey("starter")
            .name("Starter")
            .tier(PlanTier.STARTER)
            .priceMonthly(new BigDecimal("29.00"))
            .monthlyRequestQuota(1_000_000L)
            .overagePricePerThousandRequests(new BigDecimal("0.0500"))
            .build();

        UsageAggregate usage = UsageAggregate.builder()
            .totalRequests(500_000L)
            .build();

        BillingCalculationService.BillCalculationResult result = calculationService.calculatePeriodBill(
            plan, usage, BigDecimal.ZERO, BigDecimal.ZERO
        );

        assertThat(result.basePlanFee()).isEqualByComparingTo("29.00");
        assertThat(result.overageRequests()).isEqualTo(0L);
        assertThat(result.overageFee()).isEqualByComparingTo("0.00");
        assertThat(result.totalAmount()).isEqualByComparingTo("29.00");
    }

    @Test
    @DisplayName("Calculates overage fees with ceiling division per 1000 requests")
    void testCalculateBillWithOverage() {
        SubscriptionPlan plan = SubscriptionPlan.builder()
            .planKey("starter")
            .name("Starter")
            .tier(PlanTier.STARTER)
            .priceMonthly(new BigDecimal("29.00"))
            .monthlyRequestQuota(1_000_000L)
            .overagePricePerThousandRequests(new BigDecimal("0.0500"))
            .build();

        // 1,000,001 requests -> 1 request over quota -> 1 thousand block -> $0.05
        UsageAggregate usage = UsageAggregate.builder()
            .totalRequests(1_000_001L)
            .build();

        BillingCalculationService.BillCalculationResult result = calculationService.calculatePeriodBill(
            plan, usage, BigDecimal.ZERO, BigDecimal.ZERO
        );

        assertThat(result.basePlanFee()).isEqualByComparingTo("29.00");
        assertThat(result.overageRequests()).isEqualTo(1L);
        assertThat(result.overageFee()).isEqualByComparingTo("0.05");
        assertThat(result.totalAmount()).isEqualByComparingTo("29.05");
    }

    @Test
    @DisplayName("Applies tax and discount correctly to taxable subtotal")
    void testCalculateBillWithTaxAndDiscount() {
        SubscriptionPlan plan = SubscriptionPlan.builder()
            .planKey("professional")
            .name("Professional")
            .tier(PlanTier.PROFESSIONAL)
            .priceMonthly(new BigDecimal("100.00"))
            .monthlyRequestQuota(10_000_000L)
            .overagePricePerThousandRequests(new BigDecimal("0.0300"))
            .build();

        UsageAggregate usage = UsageAggregate.builder()
            .totalRequests(5_000_000L)
            .build();

        // Base 100 - Discount 10 = Subtotal 90. Tax 10% on 90 = 9. Total = 99.00
        BillingCalculationService.BillCalculationResult result = calculationService.calculatePeriodBill(
            plan, usage, new BigDecimal("10.00"), new BigDecimal("10.0")
        );

        assertThat(result.basePlanFee()).isEqualByComparingTo("100.00");
        assertThat(result.discountAmount()).isEqualByComparingTo("10.00");
        assertThat(result.taxAmount()).isEqualByComparingTo("9.00");
        assertThat(result.totalAmount()).isEqualByComparingTo("99.00");
    }
}

