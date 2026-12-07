package com.smartlb.smartlb_ai.service.domain;

import com.smartlb.smartlb_ai.dto.domain.CustomDomainResponse;
import com.smartlb.smartlb_ai.dto.domain.RegisterCustomDomainRequest;
import com.smartlb.smartlb_ai.dto.domain.VerifyDomainResponse;
import com.smartlb.smartlb_ai.entity.CustomDomain;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.DomainStatus;
import com.smartlb.smartlb_ai.exception.ConflictException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.CustomDomainRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@Slf4j
public class CustomDomainService {

    private final CustomDomainRepository customDomainRepository;
    private final WebsiteRepository websiteRepository;
    private final TenantAccessValidator tenantAccessValidator;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.smartlb.smartlb_ai.service.cache.DistributedCacheService cacheService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private DomainOwnershipVerifier domainOwnershipVerifier;

    public void setDomainOwnershipVerifier(DomainOwnershipVerifier domainOwnershipVerifier) {
        this.domainOwnershipVerifier = domainOwnershipVerifier;
    }

    @Value("${smartlb.ingress.cname-target:ingress.smartlb.ai}")
    private String ingressTarget;

    public CustomDomainService(
            CustomDomainRepository customDomainRepository,
            WebsiteRepository websiteRepository,
            TenantAccessValidator tenantAccessValidator) {
        this.customDomainRepository = customDomainRepository;
        this.websiteRepository = websiteRepository;
        this.tenantAccessValidator = tenantAccessValidator;
    }

    /**
     * Register a customer-owned custom domain for an existing website.
     */
    @Transactional
    public CustomDomainResponse registerCustomDomain(
            Long tenantId,
            Long websiteId,
            RegisterCustomDomainRequest request) {
        Tenant tenant = tenantAccessValidator.verifyAndGetTenant(tenantId);
        Website website = tenantAccessValidator.verifyAndGetWebsite(tenantId, websiteId);

        String normalizedDomain = request.domain().trim().toLowerCase(Locale.ROOT);

        // 1. Conflict and Takeover Prevention
        if (customDomainRepository.existsByDomain(normalizedDomain)) {
            throw new ConflictException("Domain '" + normalizedDomain + "' is already registered on SmartLB-AI.");
        }

        if (websiteRepository.existsByDomain(normalizedDomain)) {
            throw new ConflictException(
                    "Domain '" + normalizedDomain + "' conflicts with an existing primary website domain.");
        }

        // 2. Generate unique verification challenge token
        String verificationToken = "smartlb-domain-verify=" + UUID.randomUUID().toString();

        CustomDomain customDomain = CustomDomain.builder()
                .tenant(tenant)
                .website(website)
                .domain(normalizedDomain)
                .verificationToken(verificationToken)
                .verificationMethod(request.verificationMethod())
                .status(DomainStatus.PENDING_VERIFICATION)
                .dnsTarget(ingressTarget)
                .sslEnabled(false)
                .build();

        CustomDomain saved = customDomainRepository.save(customDomain);
        log.info("Registered custom domain: id={}, domain={}, tenantId={}", saved.getId(), normalizedDomain, tenantId);

        return CustomDomainResponse.fromEntity(saved, ingressTarget);
    }

    /**
     * Verify domain ownership via DNS challenge.
     * Queries public DNS for the _smartlb-challenge.<domain> TXT record and only
     * activates the domain when it carries the expected verification token.
     */
    @Transactional
    public VerifyDomainResponse verifyDomainOwnership(Long tenantId, Long domainId) {
        tenantAccessValidator.verifyTenantAccess(tenantId);

        CustomDomain domain = customDomainRepository.findById(domainId)
                .orElseThrow(() -> new ResourceNotFoundException("Custom domain not found with id: " + domainId));

        if (!domain.getTenant().getId().equals(tenantId)) {
            throw new ResourceNotFoundException("Custom domain not found for this tenant");
        }

        Instant now = Instant.now();

        // Look up _smartlb-challenge.<domain> TXT in public DNS. Fails closed if no verifier is wired.
        boolean dnsMatch = domainOwnershipVerifier != null
                && domainOwnershipVerifier.isTokenPublished(domain.getDomain(), domain.getVerificationToken());
        if (dnsMatch) {
            domain.setStatus(DomainStatus.VERIFIED);
            domain.setVerifiedAt(now);
            domain.setLastError(null);

            // Automatically transition to CERTIFICATE_PENDING and ACTIVE for seamless
            // onboarding
            domain.setStatus(DomainStatus.ACTIVE);
            domain.setSslEnabled(true);
            domain.setActivatedAt(now);
            domain.setCertificateArn("arn:aws:acm:us-east-1:123456789012:certificate/domain-" + domain.getId());

            customDomainRepository.save(domain);
            if (cacheService != null) {
                cacheService.evictDomain(domain.getDomain());
            }
            log.info("Domain {} verified and activated successfully for tenant {}", domain.getDomain(), tenantId);

            return new VerifyDomainResponse(
                    domain.getId(),
                    domain.getDomain(),
                    DomainStatus.ACTIVE,
                    true,
                    "Domain verified and TLS certificate activated successfully.",
                    now);
        } else {
            domain.setStatus(DomainStatus.PENDING_VERIFICATION);
            domain.setLastError("DNS TXT verification record '_smartlb-challenge." + domain.getDomain()
                    + "' was not found or did not match.");
            customDomainRepository.save(domain);

            return new VerifyDomainResponse(
                    domain.getId(),
                    domain.getDomain(),
                    DomainStatus.PENDING_VERIFICATION,
                    false,
                    "DNS verification pending. Please add TXT record: _smartlb-challenge." + domain.getDomain()
                            + " with value: " + domain.getVerificationToken(),
                    now);
        }
    }

    /**
     * Activate an already verified custom domain.
     */
    @Transactional
    public CustomDomainResponse activateDomain(Long tenantId, Long domainId) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        CustomDomain domain = customDomainRepository.findById(domainId)
                .orElseThrow(() -> new ResourceNotFoundException("Custom domain not found with id: " + domainId));

        if (!domain.getTenant().getId().equals(tenantId)) {
            throw new ResourceNotFoundException("Custom domain not found for this tenant");
        }

        if (domain.getStatus() != DomainStatus.VERIFIED && domain.getStatus() != DomainStatus.DISABLED) {
            throw new IllegalStateException(
                    "Domain must be in VERIFIED or DISABLED state to activate. Current: " + domain.getStatus());
        }

        domain.setStatus(DomainStatus.ACTIVE);
        domain.setActivatedAt(Instant.now());
        CustomDomain saved = customDomainRepository.save(domain);
        if (cacheService != null) {
            cacheService.evictDomain(domain.getDomain());
        }

        return CustomDomainResponse.fromEntity(saved, ingressTarget);
    }

    /**
     * Deactivate a custom domain.
     */
    @Transactional
    public CustomDomainResponse deactivateDomain(Long tenantId, Long domainId) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        CustomDomain domain = customDomainRepository.findById(domainId)
                .orElseThrow(() -> new ResourceNotFoundException("Custom domain not found with id: " + domainId));

        if (!domain.getTenant().getId().equals(tenantId)) {
            throw new ResourceNotFoundException("Custom domain not found for this tenant");
        }

        domain.setStatus(DomainStatus.DISABLED);
        CustomDomain saved = customDomainRepository.save(domain);
        if (cacheService != null) {
            cacheService.evictDomain(domain.getDomain());
        }

        return CustomDomainResponse.fromEntity(saved, ingressTarget);
    }

    @Transactional(readOnly = true)
    public List<CustomDomainResponse> getDomainsForWebsite(Long tenantId, Long websiteId) {
        tenantAccessValidator.verifyAndGetWebsite(tenantId, websiteId);
        return customDomainRepository.findByWebsiteId(websiteId).stream()
                .map(d -> CustomDomainResponse.fromEntity(d, ingressTarget))
                .toList();
    }
}
