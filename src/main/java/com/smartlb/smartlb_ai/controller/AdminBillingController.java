package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.PageResponse;
import com.smartlb.smartlb_ai.dto.billing.AdminBillingOverviewResponse;
import com.smartlb.smartlb_ai.dto.billing.SubscriptionPlanRequest;
import com.smartlb.smartlb_ai.dto.billing.SubscriptionPlanResponse;
import com.smartlb.smartlb_ai.dto.billing.TenantSubscriptionResponse;
import com.smartlb.smartlb_ai.entity.Invoice;
import com.smartlb.smartlb_ai.entity.TenantSubscription;
import com.smartlb.smartlb_ai.enums.InvoiceStatus;
import com.smartlb.smartlb_ai.enums.SubscriptionStatus;
import com.smartlb.smartlb_ai.repository.InvoiceRepository;
import com.smartlb.smartlb_ai.repository.TenantRepository;
import com.smartlb.smartlb_ai.repository.TenantSubscriptionRepository;
import com.smartlb.smartlb_ai.service.billing.SubscriptionLifecycleService;
import com.smartlb.smartlb_ai.service.billing.SubscriptionPlanService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminBillingController {

    private final SubscriptionPlanService planService;
    private final SubscriptionLifecycleService lifecycleService;
    private final TenantSubscriptionRepository subscriptionRepository;
    private final TenantRepository tenantRepository;
    private final InvoiceRepository invoiceRepository;

    @GetMapping("/plans")
    public ResponseEntity<List<SubscriptionPlanResponse>> getAllPlans() {
        return ResponseEntity.ok(planService.getAllPlans());
    }

    @PostMapping("/plans")
    public ResponseEntity<SubscriptionPlanResponse> createPlan(@Valid @RequestBody SubscriptionPlanRequest request) {
        return ResponseEntity.ok(planService.createPlan(request));
    }

    @PutMapping("/plans/{id}")
    public ResponseEntity<SubscriptionPlanResponse> updatePlan(
        @PathVariable Long id,
        @Valid @RequestBody SubscriptionPlanRequest request
    ) {
        return ResponseEntity.ok(planService.updatePlan(id, request));
    }

    @GetMapping("/subscriptions")
    public ResponseEntity<PageResponse<TenantSubscriptionResponse>> getAllSubscriptions(
        @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        Page<TenantSubscriptionResponse> page = lifecycleService.getAllSubscriptions(pageable);
        return ResponseEntity.ok(new PageResponse<>(
            page.getContent(),
            page.getNumber(),
            page.getSize(),
            page.getTotalElements(),
            page.getTotalPages(),
            page.isLast()
        ));
    }

    @PostMapping("/subscriptions/{id}/suspend")
    public ResponseEntity<TenantSubscriptionResponse> suspendSubscription(
        @PathVariable Long id,
        @RequestParam(defaultValue = "Suspended by administrator") String reason,
        Authentication authentication
    ) {
        String admin = authentication != null ? authentication.getName() : "ADMIN";
        return ResponseEntity.ok(lifecycleService.suspendSubscription(id, reason, admin));
    }

    @PostMapping("/subscriptions/{id}/reactivate")
    public ResponseEntity<TenantSubscriptionResponse> reactivateSubscription(
        @PathVariable Long id,
        Authentication authentication
    ) {
        String admin = authentication != null ? authentication.getName() : "ADMIN";
        return ResponseEntity.ok(lifecycleService.reactivateSubscription(id, admin));
    }

    @GetMapping("/billing/overview")
    public ResponseEntity<AdminBillingOverviewResponse> getBillingOverview() {
        long totalTenants = tenantRepository.count();

        List<TenantSubscription> allSubs = subscriptionRepository.findAll();
        long activeCount = 0;
        long trialCount = 0;
        long suspendedCount = 0;
        long cancelledCount = 0;
        BigDecimal mrr = BigDecimal.ZERO;
        Map<String, Long> planDistribution = new HashMap<>();

        for (TenantSubscription sub : allSubs) {
            String planKey = sub.getPlan().getPlanKey();
            planDistribution.put(planKey, planDistribution.getOrDefault(planKey, 0L) + 1);

            if (sub.getStatus() == SubscriptionStatus.ACTIVE) {
                activeCount++;
                mrr = mrr.add(sub.getPlan().getPriceMonthly());
            } else if (sub.getStatus() == SubscriptionStatus.TRIAL) {
                trialCount++;
            } else if (sub.getStatus() == SubscriptionStatus.SUSPENDED) {
                suspendedCount++;
            } else if (sub.getStatus() == SubscriptionStatus.CANCELLED) {
                cancelledCount++;
            }
        }

        List<Invoice> allInvoices = invoiceRepository.findAll();
        BigDecimal totalCollected = BigDecimal.ZERO;
        BigDecimal totalOutstanding = BigDecimal.ZERO;
        long unpaidCount = 0;

        for (Invoice inv : allInvoices) {
            if (inv.getStatus() == InvoiceStatus.PAID) {
                totalCollected = totalCollected.add(inv.getTotalAmount());
            } else if (inv.getStatus() == InvoiceStatus.ISSUED || inv.getStatus() == InvoiceStatus.OVERDUE) {
                totalOutstanding = totalOutstanding.add(inv.getTotalAmount());
                unpaidCount++;
            }
        }

        return ResponseEntity.ok(new AdminBillingOverviewResponse(
            totalTenants,
            activeCount,
            trialCount,
            suspendedCount,
            cancelledCount,
            mrr,
            totalCollected,
            totalOutstanding,
            unpaidCount,
            planDistribution
        ));
    }
}

