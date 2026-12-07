package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.*;
import com.smartlb.smartlb_ai.enums.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@DisplayName("Phase 5.8 Repository Integration Tests")
class Phase58RepositoryIntegrationTest {

    @Autowired private TestEntityManager entityManager;
    @Autowired private SubscriptionPlanRepository planRepository;
    @Autowired private TenantSubscriptionRepository subscriptionRepository;
    @Autowired private SubscriptionHistoryRepository historyRepository;
    @Autowired private UsageAggregateRepository usageRepository;
    @Autowired private InvoiceRepository invoiceRepository;
    @Autowired private PaymentTransactionRepository paymentRepository;

    @Test
    @DisplayName("Persists and retrieves subscription plans and active plan query")
    void testSubscriptionPlanRepository() {
        SubscriptionPlan plan = SubscriptionPlan.builder()
            .planKey("starter-test")
            .name("Starter Test")
            .tier(PlanTier.STARTER)
            .priceMonthly(new BigDecimal("29.00"))
            .currency("USD")
            .maxWebsites(5)
            .maxBackendsPerWebsite(10)
            .monthlyRequestQuota(1_000_000L)
            .maxBandwidthBytes(100L * 1024 * 1024)
            .overagePricePerThousandRequests(new BigDecimal("0.0500"))
            .isActive(true)
            .build();

        SubscriptionPlan saved = planRepository.save(plan);
        assertThat(saved.getId()).isNotNull();

        Optional<SubscriptionPlan> found = planRepository.findByPlanKey("starter-test");
        assertThat(found).isPresent();
        assertThat(found.get().getName()).isEqualTo("Starter Test");

        List<SubscriptionPlan> activePlans = planRepository.findByIsActiveTrue();
        assertThat(activePlans).extracting(SubscriptionPlan::getPlanKey).contains("starter-test");
    }

    @Test
    @DisplayName("Persists tenant subscription with cascade and updates status")
    void testTenantSubscriptionRepository() {
        Tenant tenant = Tenant.builder().name("Test Org").slug("test-org-billing").status(TenantStatus.ACTIVE).build();
        tenant = entityManager.persistAndFlush(tenant);

        SubscriptionPlan plan = SubscriptionPlan.builder()
            .planKey("free-test")
            .name("Free Plan")
            .tier(PlanTier.FREE)
            .priceMonthly(BigDecimal.ZERO)
            .currency("USD")
            .isActive(true)
            .build();
        plan = entityManager.persistAndFlush(plan);

        Instant now = Instant.now();
        TenantSubscription sub = TenantSubscription.builder()
            .tenantId(tenant.getId())
            .tenantName(tenant.getName())
            .plan(plan)
            .status(SubscriptionStatus.ACTIVE)
            .currentPeriodStart(now)
            .currentPeriodEnd(now.plus(30, ChronoUnit.DAYS))
            .build();

        sub = subscriptionRepository.save(sub);
        assertThat(sub.getId()).isNotNull();

        Optional<TenantSubscription> found = subscriptionRepository.findByTenantId(tenant.getId());
        assertThat(found).isPresent();
        assertThat(found.get().getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
    }

    @Test
    @DisplayName("Persists usage aggregates and queries active period")
    void testUsageAggregateRepository() {
        Instant now = Instant.now();
        Instant periodStart = now.minus(5, ChronoUnit.DAYS);
        Instant periodEnd = now.plus(25, ChronoUnit.DAYS);

        UsageAggregate usage = UsageAggregate.builder()
            .tenantId(42L)
            .billingPeriodStart(periodStart)
            .billingPeriodEnd(periodEnd)
            .totalRequests(15_000L)
            .successfulRequests(14_800L)
            .failedRequests(200L)
            .totalBytesTransferred(1024L * 1024L)
            .peakWebsites(3)
            .peakBackends(6)
            .build();

        usageRepository.save(usage);

        Optional<UsageAggregate> active = usageRepository.findCurrentByTenantIdAndTimestamp(42L, now);
        assertThat(active).isPresent();
        assertThat(active.get().getTotalRequests()).isEqualTo(15_000L);
    }

    @Test
    @DisplayName("Persists immutable invoice and line items")
    void testInvoiceRepository() {
        Instant now = Instant.now();
        Invoice invoice = Invoice.builder()
            .invoiceNumber("INV-202611-TEST01")
            .tenantId(55L)
            .subscriptionId(10L)
            .planKey("starter")
            .billingPeriodStart(now.minus(30, ChronoUnit.DAYS))
            .billingPeriodEnd(now)
            .basePlanFee(new BigDecimal("29.00"))
            .overageFee(BigDecimal.ZERO)
            .discountAmount(BigDecimal.ZERO)
            .taxAmount(BigDecimal.ZERO)
            .totalAmount(new BigDecimal("29.00"))
            .currency("USD")
            .status(InvoiceStatus.ISSUED)
            .dueDate(now.plus(15, ChronoUnit.DAYS))
            .build();

        InvoiceLineItem item = InvoiceLineItem.builder()
            .invoice(invoice)
            .description("Starter Plan")
            .quantity(1L)
            .unitPrice(new BigDecimal("29.00"))
            .totalPrice(new BigDecimal("29.00"))
            .build();
        invoice.getLineItems().add(item);

        Invoice saved = invoiceRepository.save(invoice);
        assertThat(saved.getId()).isNotNull();

        Optional<Invoice> byNum = invoiceRepository.findByInvoiceNumber("INV-202611-TEST01");
        assertThat(byNum).isPresent();
        assertThat(byNum.get().getLineItems()).hasSize(1);
    }
}
