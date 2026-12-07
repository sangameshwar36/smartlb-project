package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.billing.SelectPlanRequest;
import com.smartlb.smartlb_ai.dto.billing.TenantSubscriptionResponse;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.billing.SubscriptionLifecycleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/subscription")
@RequiredArgsConstructor
public class TenantSubscriptionController {

    private final SubscriptionLifecycleService lifecycleService;
    private final TenantAccessValidator accessValidator;

    @GetMapping
    public ResponseEntity<TenantSubscriptionResponse> getSubscription(@PathVariable Long tenantId) {
        accessValidator.verifyTenantAccess(tenantId);
        return ResponseEntity.ok(lifecycleService.getTenantSubscriptionResponse(tenantId));
    }

    @PostMapping("/select")
    public ResponseEntity<TenantSubscriptionResponse> selectPlan(
        @PathVariable Long tenantId,
        @Valid @RequestBody SelectPlanRequest request,
        Authentication authentication
    ) {
        accessValidator.verifyTenantAccess(tenantId);
        String username = authentication != null ? authentication.getName() : "USER";
        return ResponseEntity.ok(lifecycleService.selectPlan(tenantId, request.planKey(), username));
    }

    @PostMapping("/cancel")
    public ResponseEntity<TenantSubscriptionResponse> cancelSubscription(
        @PathVariable Long tenantId,
        @RequestParam(required = false) String reason,
        Authentication authentication
    ) {
        accessValidator.verifyTenantAccess(tenantId);
        String username = authentication != null ? authentication.getName() : "USER";
        return ResponseEntity.ok(lifecycleService.cancelSubscription(tenantId, reason, username));
    }
}

