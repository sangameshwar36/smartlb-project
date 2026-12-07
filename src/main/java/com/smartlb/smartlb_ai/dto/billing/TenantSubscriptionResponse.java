package com.smartlb.smartlb_ai.dto.billing;

import com.smartlb.smartlb_ai.enums.SubscriptionStatus;

import java.time.Instant;

public record TenantSubscriptionResponse(
    Long id,
    Long tenantId,
    String tenantName,
    SubscriptionPlanResponse plan,
    SubscriptionStatus status,
    Instant currentPeriodStart,
    Instant currentPeriodEnd,
    Instant trialEnd,
    Instant gracePeriodEnd,
    boolean cancelAtPeriodEnd,
    Instant cancelledAt,
    Instant createdAt,
    Instant updatedAt
) {}

