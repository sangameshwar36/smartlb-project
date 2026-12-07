package com.smartlb.smartlb_ai.service.billing;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.dto.billing.SubscriptionPlanResponse;
import com.smartlb.smartlb_ai.dto.billing.TenantSubscriptionResponse;
import com.smartlb.smartlb_ai.entity.SubscriptionHistory;
import com.smartlb.smartlb_ai.entity.SubscriptionPlan;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.TenantSubscription;
import com.smartlb.smartlb_ai.enums.PlanTier;
import com.smartlb.smartlb_ai.enums.SubscriptionAction;
import com.smartlb.smartlb_ai.enums.SubscriptionStatus;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.SubscriptionHistoryRepository;
import com.smartlb.smartlb_ai.repository.SubscriptionPlanRepository;
import com.smartlb.smartlb_ai.repository.TenantRepository;
import com.smartlb.smartlb_ai.repository.TenantSubscriptionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class SubscriptionLifecycleService {

    private final TenantSubscriptionRepository subscriptionRepository;
    private final SubscriptionPlanRepository planRepository;
    private final SubscriptionHistoryRepository historyRepository;
    private final TenantRepository tenantRepository;
    private final SubscriptionPlanService planService;
    private final SmartLbProperties properties;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.smartlb.smartlb_ai.service.region.DistributedCoordinationService distributedCoordinationService;

    public void setDistributedCoordinationService(com.smartlb.smartlb_ai.service.region.DistributedCoordinationService distributedCoordinationService) {
        this.distributedCoordinationService = distributedCoordinationService;
    }

    @Transactional
    public TenantSubscription getOrCreateTenantSubscription(Long tenantId) {
        return subscriptionRepository.findByTenantId(tenantId)
            .orElseGet(() -> {
                Tenant tenant = tenantRepository.findById(tenantId)
                    .orElseThrow(() -> new ResourceNotFoundException("Tenant", "id", tenantId));

                SubscriptionPlan freePlan = planRepository.findByTierAndIsActiveTrue(PlanTier.FREE)
                    .orElseGet(() -> {
                        planService.bootstrapDefaultPlans();
                        return planRepository.findByPlanKey("free")
                            .orElseThrow(() -> new ResourceNotFoundException("SubscriptionPlan", "planKey", "free"));
                    });

                Instant now = Instant.now();
                TenantSubscription subscription = TenantSubscription.builder()
                    .tenantId(tenant.getId())
                    .tenantName(tenant.getName())
                    .plan(freePlan)
                    .status(SubscriptionStatus.ACTIVE)
                    .currentPeriodStart(now)
                    .currentPeriodEnd(now.plus(30, ChronoUnit.DAYS))
                    .cancelAtPeriodEnd(false)
                    .build();

                subscription = subscriptionRepository.save(subscription);

                recordHistory(
                    tenantId,
                    null,
                    freePlan.getId(),
                    null,
                    SubscriptionStatus.ACTIVE,
                    SubscriptionAction.SUBSCRIBE,
                    "Initial default plan assignment",
                    "SYSTEM"
                );

                log.info("Initialized default subscription for tenant {}: plan={}", tenantId, freePlan.getPlanKey());
                return subscription;
            });
    }

    @Transactional(readOnly = true)
    public TenantSubscriptionResponse getTenantSubscriptionResponse(Long tenantId) {
        TenantSubscription sub = getOrCreateTenantSubscription(tenantId);
        return toResponse(sub);
    }

    @Transactional
    public TenantSubscriptionResponse selectPlan(Long tenantId, String planKey, String changedBy) {
        TenantSubscription sub = getOrCreateTenantSubscription(tenantId);
        SubscriptionPlan targetPlan = planService.getPlanEntityByKey(planKey);

        SubscriptionPlan currentPlan = sub.getPlan();
        if (currentPlan.getId().equals(targetPlan.getId())) {
            log.info("Tenant {} already on plan {}", tenantId, planKey);
            return toResponse(sub);
        }

        SubscriptionAction action = targetPlan.getPriceMonthly().compareTo(currentPlan.getPriceMonthly()) >= 0
            ? SubscriptionAction.UPGRADE
            : SubscriptionAction.DOWNGRADE;

        Long prevPlanId = currentPlan.getId();
        SubscriptionStatus prevStatus = sub.getStatus();

        sub.setPlan(targetPlan);
        sub.setStatus(SubscriptionStatus.ACTIVE);
        sub.setCancelAtPeriodEnd(false);
        sub.setCancelledAt(null);

        TenantSubscription saved = subscriptionRepository.save(sub);

        recordHistory(
            tenantId,
            prevPlanId,
            targetPlan.getId(),
            prevStatus,
            SubscriptionStatus.ACTIVE,
            action,
            "Plan changed to " + targetPlan.getName(),
            changedBy != null ? changedBy : "TENANT"
        );

        log.info("Tenant {} {} to plan {}", tenantId, action, targetPlan.getPlanKey());
        return toResponse(saved);
    }

    @Transactional
    public TenantSubscriptionResponse cancelSubscription(Long tenantId, String reason, String changedBy) {
        TenantSubscription sub = getOrCreateTenantSubscription(tenantId);

        if (sub.isCancelAtPeriodEnd()) {
            return toResponse(sub);
        }

        sub.setCancelAtPeriodEnd(true);
        sub.setCancelledAt(Instant.now());

        TenantSubscription saved = subscriptionRepository.save(sub);

        recordHistory(
            tenantId,
            sub.getPlan().getId(),
            sub.getPlan().getId(),
            sub.getStatus(),
            sub.getStatus(),
            SubscriptionAction.CANCEL,
            reason != null ? reason : "Tenant initiated cancellation",
            changedBy != null ? changedBy : "TENANT"
        );

        log.info("Tenant {} scheduled subscription cancellation at period end", tenantId);
        return toResponse(saved);
    }

    @Transactional
    public TenantSubscriptionResponse suspendSubscription(Long subscriptionId, String reason, String adminUsername) {
        TenantSubscription sub = subscriptionRepository.findById(subscriptionId)
            .orElseThrow(() -> new ResourceNotFoundException("TenantSubscription", "id", subscriptionId));

        SubscriptionStatus prevStatus = sub.getStatus();
        sub.setStatus(SubscriptionStatus.SUSPENDED);

        TenantSubscription saved = subscriptionRepository.save(sub);

        recordHistory(
            sub.getTenantId(),
            sub.getPlan().getId(),
            sub.getPlan().getId(),
            prevStatus,
            SubscriptionStatus.SUSPENDED,
            SubscriptionAction.SUSPEND,
            reason,
            adminUsername
        );

        log.warn("Subscription {} suspended by admin {}: {}", subscriptionId, adminUsername, reason);
        return toResponse(saved);
    }

    @Transactional
    public TenantSubscriptionResponse reactivateSubscription(Long subscriptionId, String adminUsername) {
        TenantSubscription sub = subscriptionRepository.findById(subscriptionId)
            .orElseThrow(() -> new ResourceNotFoundException("TenantSubscription", "id", subscriptionId));

        SubscriptionStatus prevStatus = sub.getStatus();
        sub.setStatus(SubscriptionStatus.ACTIVE);
        sub.setCancelAtPeriodEnd(false);

        TenantSubscription saved = subscriptionRepository.save(sub);

        recordHistory(
            sub.getTenantId(),
            sub.getPlan().getId(),
            sub.getPlan().getId(),
            prevStatus,
            SubscriptionStatus.ACTIVE,
            SubscriptionAction.REACTIVATE,
            "Reactivated by administrator",
            adminUsername
        );

        log.info("Subscription {} reactivated by admin {}", subscriptionId, adminUsername);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public Page<TenantSubscriptionResponse> getAllSubscriptions(Pageable pageable) {
        return subscriptionRepository.findAll(pageable)
            .map(this::toResponse);
    }

    @Scheduled(cron = "0 0 1 * * ?") // Daily at 01:00 UTC
    @Transactional
    public void processPeriodRenewals() {
        if (distributedCoordinationService != null) {
            String podId = "pod-" + System.getenv().getOrDefault("HOSTNAME", "local");
            boolean executed = distributedCoordinationService.executeRunnableWithLock(
                "BILLING_DAILY_RENEWAL_JOB",
                podId,
                Duration.ofMinutes(10),
                this::doProcessPeriodRenewals
            );
            if (!executed) {
                log.info("Scheduled billing renewal skipped: cluster leader lock held by another instance");
            }
        } else {
            doProcessPeriodRenewals();
        }
    }

    public void doProcessPeriodRenewals() {
        Instant now = Instant.now();
        List<TenantSubscription> expiredSubs = subscriptionRepository.findByCurrentPeriodEndBeforeAndStatus(
            now, SubscriptionStatus.ACTIVE
        );

        for (TenantSubscription sub : expiredSubs) {
            try {
                if (sub.isCancelAtPeriodEnd()) {
                    SubscriptionPlan freePlan = planRepository.findByTierAndIsActiveTrue(PlanTier.FREE).orElse(null);
                    if (freePlan != null) {
                        sub.setPlan(freePlan);
                        sub.setStatus(SubscriptionStatus.CANCELLED);
                        sub.setCancelAtPeriodEnd(false);
                        subscriptionRepository.save(sub);
                        recordHistory(sub.getTenantId(), sub.getPlan().getId(), freePlan.getId(),
                            SubscriptionStatus.ACTIVE, SubscriptionStatus.CANCELLED,
                            SubscriptionAction.CANCEL, "Period ended; downgraded to Free", "SYSTEM");
                    }
                } else {
                    // Normal rollover
                    sub.setCurrentPeriodStart(now);
                    sub.setCurrentPeriodEnd(now.plus(30, ChronoUnit.DAYS));
                    subscriptionRepository.save(sub);
                    recordHistory(sub.getTenantId(), sub.getPlan().getId(), sub.getPlan().getId(),
                        SubscriptionStatus.ACTIVE, SubscriptionStatus.ACTIVE,
                        SubscriptionAction.RENEW, "Automated monthly rollover", "SYSTEM");
                }
            } catch (Exception e) {
                log.error("Failed to process renewal for subscription {}: {}", sub.getId(), e.getMessage());
            }
        }
    }

    private void recordHistory(
        Long tenantId,
        Long previousPlanId,
        Long newPlanId,
        SubscriptionStatus previousStatus,
        SubscriptionStatus newStatus,
        SubscriptionAction action,
        String reason,
        String changedBy
    ) {
        SubscriptionHistory history = SubscriptionHistory.builder()
            .tenantId(tenantId)
            .previousPlanId(previousPlanId)
            .newPlanId(newPlanId)
            .previousStatus(previousStatus)
            .newStatus(newStatus)
            .action(action)
            .reason(reason)
            .changedBy(changedBy)
            .timestamp(Instant.now())
            .build();
        historyRepository.save(history);
    }

    public TenantSubscriptionResponse toResponse(TenantSubscription sub) {
        return new TenantSubscriptionResponse(
            sub.getId(),
            sub.getTenantId(),
            sub.getTenantName() != null ? sub.getTenantName() : "Tenant " + sub.getTenantId(),
            planService.toResponse(sub.getPlan()),
            sub.getStatus(),
            sub.getCurrentPeriodStart(),
            sub.getCurrentPeriodEnd(),
            sub.getTrialEnd(),
            sub.getGracePeriodEnd(),
            sub.isCancelAtPeriodEnd(),
            sub.getCancelledAt(),
            sub.getCreatedAt(),
            sub.getUpdatedAt()
        );
    }
}
