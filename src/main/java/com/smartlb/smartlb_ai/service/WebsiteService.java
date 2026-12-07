package com.smartlb.smartlb_ai.service;

import com.smartlb.smartlb_ai.dto.CreateWebsiteRequest;
import com.smartlb.smartlb_ai.dto.PageResponse;
import com.smartlb.smartlb_ai.dto.UpdateWebsiteRequest;
import com.smartlb.smartlb_ai.dto.WebsiteDomainVerificationResponse;
import com.smartlb.smartlb_ai.dto.WebsiteResponse;
import com.smartlb.smartlb_ai.entity.RoutingPolicy;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import com.smartlb.smartlb_ai.exception.ConflictException;
import com.smartlb.smartlb_ai.repository.RoutingPolicyRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.domain.DomainOwnershipVerifier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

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
    private final DomainOwnershipVerifier domainOwnershipVerifier;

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

        // Ownership check: unless the domain is exempt (reserved test/local names), traffic is
        // not routed for it until the tenant proves control via a DNS TXT challenge.
        boolean verificationRequired = domainOwnershipVerifier.requiresVerification(normalizedDomain);

        Website website = Website.builder()
            .tenant(tenant)
            .name(request.name().trim())
            .domain(normalizedDomain)
            .description(request.description() != null ? request.description().trim() : null)
            .status(WebsiteStatus.ACTIVE)
            .domainVerified(!verificationRequired)
            .verificationToken(verificationRequired ? domainOwnershipVerifier.newToken() : null)
            .domainVerifiedAt(verificationRequired ? null : Instant.now())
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

        log.info("Website created: id={}, domain={}, tenantId={}, domainVerified={}",
            website.getId(), normalizedDomain, tenantId, website.isDomainVerified());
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
     * Check public DNS for the website's ownership challenge and mark the domain verified
     * when the expected TXT record is present. Idempotent once verified.
     */
    @Transactional
    public WebsiteDomainVerificationResponse verifyDomain(Long tenantId, Long websiteId) {
        Website website = accessValidator.verifyAndGetWebsite(tenantId, websiteId);
        Instant now = Instant.now();

        if (website.isDomainVerified()) {
            return new WebsiteDomainVerificationResponse(
                website.getId(), website.getDomain(), true, null, null,
                "Domain ownership is already verified.", now);
        }

        if (website.getVerificationToken() == null || website.getVerificationToken().isBlank()) {
            website.setVerificationToken(domainOwnershipVerifier.newToken());
        }

        String recordName = domainOwnershipVerifier.challengeRecordName(website.getDomain());
        boolean published = domainOwnershipVerifier.isTokenPublished(website.getDomain(), website.getVerificationToken());

        if (!published) {
            websiteRepository.save(website);
            log.info("Domain verification pending: websiteId={}, domain={}, tenantId={}",
                websiteId, website.getDomain(), tenantId);
            return new WebsiteDomainVerificationResponse(
                website.getId(), website.getDomain(), false, recordName, website.getVerificationToken(),
                "TXT record not found yet. Add a TXT record named " + recordName
                    + " with value " + website.getVerificationToken()
                    + ", wait for DNS to propagate, then verify again.",
                now);
        }

        website.setDomainVerified(true);
        website.setDomainVerifiedAt(now);
        website.setVerificationToken(null);
        websiteRepository.save(website);
        if (cacheService != null) {
            cacheService.evictDomain(website.getDomain());
        }
        log.info("Domain verified: websiteId={}, domain={}, tenantId={}", websiteId, website.getDomain(), tenantId);
        return new WebsiteDomainVerificationResponse(
            website.getId(), website.getDomain(), true, null, null,
            "Domain ownership verified. The load balancer now routes traffic for this domain.", now);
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
            website.getUpdatedAt(),
            website.isDomainVerified(),
            website.isDomainVerified() ? null : domainOwnershipVerifier.challengeRecordName(website.getDomain()),
            website.isDomainVerified() ? null : website.getVerificationToken()
        );
    }
}
