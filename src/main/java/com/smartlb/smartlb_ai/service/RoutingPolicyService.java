package com.smartlb.smartlb_ai.service;

import com.smartlb.smartlb_ai.dto.RoutingPolicyResponse;
import com.smartlb.smartlb_ai.dto.UpdateRoutingPolicyRequest;
import com.smartlb.smartlb_ai.dto.UpdateRoutingPolicyStatusRequest;
import com.smartlb.smartlb_ai.entity.RoutingPolicy;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.repository.RoutingPolicyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service managing routing policy configurations for websites.
 *
 * <p>Persists strategy configurations (ROUND_ROBIN, LEAST_CONNECTIONS, WEIGHTED_ROUND_ROBIN).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RoutingPolicyService {

    private final RoutingPolicyRepository routingPolicyRepository;
    private final TenantAccessValidator accessValidator;

    /**
     * Retrieve the active routing policy for a website.
     */
    @Transactional(readOnly = true)
    public RoutingPolicyResponse getRoutingPolicy(Long tenantId, Long websiteId) {
        RoutingPolicy policy = accessValidator.verifyAndGetRoutingPolicy(tenantId, websiteId);
        return toRoutingPolicyResponse(policy);
    }

    /**
     * Create or update the routing policy configuration for a website.
     */
    @Transactional
    public RoutingPolicyResponse createOrUpdatePolicy(
        Long tenantId, Long websiteId, UpdateRoutingPolicyRequest request
    ) {
        Website website = accessValidator.verifyAndGetWebsite(tenantId, websiteId);

        RoutingPolicy policy = routingPolicyRepository.findByWebsite(website)
            .orElseGet(() -> RoutingPolicy.builder()
                .website(website)
                .build());

        policy.setStrategy(request.strategy());
        if (request.enabled() != null) {
            policy.setEnabled(request.enabled());
        }

        policy = routingPolicyRepository.save(policy);
        log.info("Routing policy updated: websiteId={}, strategy={}, enabled={}", websiteId, policy.getStrategy(), policy.isEnabled());
        return toRoutingPolicyResponse(policy);
    }

    /**
     * Administratively enable or disable a routing policy.
     */
    @Transactional
    public RoutingPolicyResponse updatePolicyStatus(
        Long tenantId, Long websiteId, UpdateRoutingPolicyStatusRequest request
    ) {
        RoutingPolicy policy = accessValidator.verifyAndGetRoutingPolicy(tenantId, websiteId);
        policy.setEnabled(request.enabled());
        policy = routingPolicyRepository.save(policy);
        log.info("Routing policy status toggled: websiteId={}, enabled={}", websiteId, request.enabled());
        return toRoutingPolicyResponse(policy);
    }

    public RoutingPolicyResponse toRoutingPolicyResponse(RoutingPolicy policy) {
        return new RoutingPolicyResponse(
            policy.getId(),
            policy.getWebsite().getId(),
            policy.getStrategy(),
            policy.isEnabled(),
            policy.getCreatedAt(),
            policy.getUpdatedAt()
        );
    }
}
