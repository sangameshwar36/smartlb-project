package com.smartlb.smartlb_ai.service;

import com.smartlb.smartlb_ai.dto.CreateWebsiteRequest;
import com.smartlb.smartlb_ai.dto.PageResponse;
import com.smartlb.smartlb_ai.dto.UpdateWebsiteRequest;
import com.smartlb.smartlb_ai.dto.WebsiteResponse;
import com.smartlb.smartlb_ai.entity.RoutingPolicy;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import com.smartlb.smartlb_ai.exception.ConflictException;
import com.smartlb.smartlb_ai.repository.RoutingPolicyRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service managing website lifecycle operations with strict tenant isolation.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class WebsiteService {

    private final WebsiteRepository websiteRepository;
    private final RoutingPolicyRepository routingPolicyRepository;
    private final TenantAccessValidator accessValidator;
    private final com.smartlb.smartlb_ai.service.billing.QuotaEnforcementService quotaEnforcementService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.smartlb.smartlb_ai.service.cache.DistributedCacheService cacheService;

    /**
     * Create a new website under the authorized tenant.
     * Automatically initializes a default ROUND_ROBIN routing policy.
     */
    @Transactional
    public WebsiteResponse createWebsite(Long tenantId, CreateWebsiteRequest request) {
        Tenant tenant = accessValidator.verifyAndGetTenant(tenantId);

        // Validate plan website quota
        if (quotaEnforcementService != null) {
            quotaEnforcementService.validateWebsiteCreationQuota(tenantId);
        }

        String normalizedDomain = request.domain().trim().toLowerCase();
        if (websiteRepository.existsByDomain(normalizedDomain)) {
            throw new ConflictException("Domain '" + normalizedDomain + "' is already registered on SmartLB-AI.");
        }

        Website website = Website.builder()
            .tenant(tenant)
            .name(request.name().trim())
            .domain(normalizedDomain)
            .description(request.description() != null ? request.description().trim() : null)
            .status(WebsiteStatus.ACTIVE)
            .build();

        website = websiteRepository.save(website);

        // Attach default active ROUND_ROBIN routing policy
        RoutingPolicy defaultPolicy = RoutingPolicy.builder()
            .website(website)
            .strategy(RoutingStrategy.ROUND_ROBIN)
            .enabled(true)
            .build();
        routingPolicyRepository.save(defaultPolicy);
        website.setRoutingPolicy(defaultPolicy);

        log.info("Website created: id={}, domain={}, tenantId={}", website.getId(), normalizedDomain, tenantId);
        return toWebsiteResponse(website);
    }

    /**
     * Return paginated list of websites belonging to the authorized tenant.
     */
    @Transactional(readOnly = true)
    public PageResponse<WebsiteResponse> getWebsites(Long tenantId, Pageable pageable) {
        Tenant tenant = accessValidator.verifyAndGetTenant(tenantId);
        Page<WebsiteResponse> page = websiteRepository.findByTenant(tenant, pageable)
            .map(this::toWebsiteResponse);
        return PageResponse.of(page);
    }

    /**
     * Retrieve details for a specific website within the authorized tenant.
     */
    @Transactional(readOnly = true)
    public WebsiteResponse getWebsiteById(Long tenantId, Long websiteId) {
        Website website = accessValidator.verifyAndGetWebsite(tenantId, websiteId);
        return toWebsiteResponse(website);
    }

    /**
     * Update mutable attributes of a website.
     */
    @Transactional
    public WebsiteResponse updateWebsite(Long tenantId, Long websiteId, UpdateWebsiteRequest request) {
        Website website = accessValidator.verifyAndGetWebsite(tenantId, websiteId);

        website.setName(request.name().trim());
        if (request.description() != null) {
            website.setDescription(request.description().trim());
        }
        if (request.status() != null) {
            website.setStatus(request.status());
        }

        website = websiteRepository.save(website);
        if (cacheService != null) {
            cacheService.evictDomain(website.getDomain());
            cacheService.evictBackendPool(websiteId);
        }
        log.info("Website updated: id={}, tenantId={}", websiteId, tenantId);
        return toWebsiteResponse(website);
    }

    /**
     * Delete a website and all its dependent backend servers and routing policies.
     */
    @Transactional
    public void deleteWebsite(Long tenantId, Long websiteId) {
        Website website = accessValidator.verifyAndGetWebsite(tenantId, websiteId);
        websiteRepository.delete(website);
        if (cacheService != null) {
            cacheService.evictDomain(website.getDomain());
            cacheService.evictBackendPool(websiteId);
        }
        log.info("Website deleted: id={}, tenantId={}", websiteId, tenantId);
    }

    public WebsiteResponse toWebsiteResponse(Website website) {
        int serverCount = website.getServers() != null ? website.getServers().size() : 0;
        RoutingStrategy strategy = website.getRoutingPolicy() != null
            ? website.getRoutingPolicy().getStrategy()
            : RoutingStrategy.ROUND_ROBIN;

        return new WebsiteResponse(
            website.getId(),
            website.getTenant().getId(),
            website.getName(),
            website.getDomain(),
            website.getDescription(),
            website.getStatus(),
            serverCount,
            strategy,
            website.getCreatedAt(),
            website.getUpdatedAt()
        );
    }
}
