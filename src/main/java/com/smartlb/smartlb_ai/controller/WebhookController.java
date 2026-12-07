package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.developer.WebhookDeliveryResponse;
import com.smartlb.smartlb_ai.dto.developer.WebhookSubscriptionCreateResult;
import com.smartlb.smartlb_ai.dto.developer.WebhookSubscriptionRequest;
import com.smartlb.smartlb_ai.dto.developer.WebhookSubscriptionResponse;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.developer.WebhookDispatcherService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/webhooks")
@RequiredArgsConstructor
@Slf4j
public class WebhookController {

    private final WebhookDispatcherService webhookService;
    private final TenantAccessValidator accessValidator;

    @GetMapping
    public ResponseEntity<List<WebhookSubscriptionResponse>> getSubscriptions(@PathVariable Long tenantId) {
        accessValidator.verifyTenantAccess(tenantId);
        return ResponseEntity.ok(webhookService.getSubscriptions(tenantId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<WebhookSubscriptionResponse> getSubscriptionById(
        @PathVariable Long tenantId,
        @PathVariable Long id
    ) {
        accessValidator.verifyTenantAccess(tenantId);
        return ResponseEntity.ok(webhookService.getSubscriptionById(id, tenantId));
    }

    @PostMapping
    public ResponseEntity<WebhookSubscriptionCreateResult> createSubscription(
        @PathVariable Long tenantId,
        @Valid @RequestBody WebhookSubscriptionRequest req
    ) {
        accessValidator.verifyTenantAccess(tenantId);
        User currentUser = accessValidator.getCurrentUser();
        WebhookSubscriptionCreateResult result = webhookService.createSubscription(tenantId, currentUser.getEmail(), req);
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    @PutMapping("/{id}")
    public ResponseEntity<WebhookSubscriptionResponse> updateSubscription(
        @PathVariable Long tenantId,
        @PathVariable Long id,
        @Valid @RequestBody WebhookSubscriptionRequest req
    ) {
        accessValidator.verifyTenantAccess(tenantId);
        return ResponseEntity.ok(webhookService.updateSubscription(id, tenantId, req));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteSubscription(
        @PathVariable Long tenantId,
        @PathVariable Long id
    ) {
        accessValidator.verifyTenantAccess(tenantId);
        webhookService.deleteSubscription(id, tenantId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/test")
    public ResponseEntity<WebhookDeliveryResponse> sendTestPing(
        @PathVariable Long tenantId,
        @PathVariable Long id
    ) {
        accessValidator.verifyTenantAccess(tenantId);
        return ResponseEntity.ok(webhookService.sendTestPing(id, tenantId));
    }

    @GetMapping("/deliveries")
    public ResponseEntity<Page<WebhookDeliveryResponse>> getDeliveries(
        @PathVariable Long tenantId,
        @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        accessValidator.verifyTenantAccess(tenantId);
        return ResponseEntity.ok(webhookService.getDeliveries(tenantId, pageable));
    }

    @PostMapping("/deliveries/{deliveryId}/retry")
    public ResponseEntity<WebhookDeliveryResponse> retryDelivery(
        @PathVariable Long tenantId,
        @PathVariable Long deliveryId
    ) {
        accessValidator.verifyTenantAccess(tenantId);
        return ResponseEntity.ok(webhookService.manualRetry(deliveryId, tenantId));
    }
}

