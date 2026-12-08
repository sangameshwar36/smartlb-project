package com.smartlb.smartlb_ai.integration;

import com.smartlb.smartlb_ai.dto.domain.CustomDomainResponse;
import com.smartlb.smartlb_ai.dto.domain.RegisterCustomDomainRequest;
import com.smartlb.smartlb_ai.dto.domain.VerifyDomainResponse;
import com.smartlb.smartlb_ai.entity.CustomDomain;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.TenantMembership;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.DomainStatus;
import com.smartlb.smartlb_ai.enums.MembershipRole;
import com.smartlb.smartlb_ai.enums.Role;
import com.smartlb.smartlb_ai.enums.TenantStatus;
import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import com.smartlb.smartlb_ai.exception.ConflictException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.CustomDomainRepository;
import com.smartlb.smartlb_ai.repository.TenantMembershipRepository;
import com.smartlb.smartlb_ai.repository.TenantRepository;
import com.smartlb.smartlb_ai.repository.UserRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.security.ApiGatewayHeaderFilter;
import com.smartlb.smartlb_ai.service.TargetSecurityValidator;
import com.smartlb.smartlb_ai.service.domain.CustomDomainService;
import com.smartlb.smartlb_ai.service.proxy.HttpReverseProxyService;
import com.smartlb.smartlb_ai.service.security.ClientIpResolver;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Phase 6.3 — Production Networking, DNS, TLS, API Gateway & Secure Traffic Ingress Integration Tests.
 * Validates domain lifecycle, anti-takeover conflict checks, reverse proxy host lookup fallback,
 * client IP anti-spoofing via proxy chains, metadata SSRF defenses, and API gateway request correlation.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Phase 6.3 — Production Networking & Secure Ingress Integration Tests")
class CustomDomainAndNetworkingIntegrationTest {

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private com.smartlb.smartlb_ai.service.domain.DnsTxtResolver dnsTxtResolver;

    @Autowired
    private CustomDomainService customDomainService;

    @Autowired
    private CustomDomainRepository customDomainRepository;

    @Autowired
    private WebsiteRepository websiteRepository;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TenantMembershipRepository tenantMembershipRepository;

    @Autowired
    private HttpReverseProxyService httpReverseProxyService;

    @Autowired
    private ClientIpResolver clientIpResolver;

    @Autowired
    private TargetSecurityValidator targetSecurityValidator;

    @Autowired
    private ApiGatewayHeaderFilter apiGatewayHeaderFilter;

    private Tenant tenantA;
    private Tenant tenantB;
    private User userA;
    private User userB;
    private Website websiteA;

    /**
     * Tests here put an authentication on the thread's SecurityContext.
     * Clear it so it cannot leak into later tests on the same thread
     * (MockMvc would otherwise treat their requests as authenticated).
     */
    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @BeforeEach
    void setUp() {
        String runId = UUID.randomUUID().toString().substring(0, 8);

        userA = userRepository.save(User.builder()
            .fullName("User Alpha " + runId)
            .email("user-a-" + runId + "@smartlb.test")
            .passwordHash("hashed-password")
            .role(Role.CUSTOMER)
            .build());

        userB = userRepository.save(User.builder()
            .fullName("User Beta " + runId)
            .email("user-b-" + runId + "@smartlb.test")
            .passwordHash("hashed-password")
            .role(Role.CUSTOMER)
            .build());

        tenantA = tenantRepository.save(Tenant.builder()
            .name("Tenant Alpha " + runId)
            .slug("alpha-" + runId)
            .status(TenantStatus.ACTIVE)
            .build());

        tenantB = tenantRepository.save(Tenant.builder()
            .name("Tenant Beta " + runId)
            .slug("beta-" + runId)
            .status(TenantStatus.ACTIVE)
            .build());

        tenantMembershipRepository.save(TenantMembership.builder()
            .tenant(tenantA)
            .user(userA)
            .membershipRole(MembershipRole.OWNER)
            .build());

        tenantMembershipRepository.save(TenantMembership.builder()
            .tenant(tenantB)
            .user(userB)
            .membershipRole(MembershipRole.OWNER)
            .build());

        websiteA = websiteRepository.save(Website.builder()
            .name("Alpha Portal " + runId)
            .domain("alpha-" + runId + ".smartlb.ai")
            .tenant(tenantA)
            .status(WebsiteStatus.ACTIVE)
            .build());

        setAuthUser(userA.getEmail());
    }

    private void setAuthUser(String username) {
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
            username,
            null,
            List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER"))
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @Test
    @Transactional
    @DisplayName("1. Register Custom Domain generates DNS challenge and PENDING_VERIFICATION status")
    void testRegisterCustomDomainSuccess() {
        String customFqdn = "store-" + UUID.randomUUID().toString().substring(0, 6) + ".customer.com";
        RegisterCustomDomainRequest request = new RegisterCustomDomainRequest(customFqdn, "DNS_TXT");

        CustomDomainResponse response = customDomainService.registerCustomDomain(tenantA.getId(), websiteA.getId(), request);

        assertThat(response).isNotNull();
        assertThat(response.domain()).isEqualTo(customFqdn);
        assertThat(response.status()).isEqualTo(DomainStatus.PENDING_VERIFICATION);
        assertThat(response.verificationRecordName()).isEqualTo("_smartlb-challenge." + customFqdn);
        assertThat(response.verificationToken()).startsWith("smartlb-domain-verify=");
        assertThat(response.dnsTarget()).isNotBlank();
        assertThat(response.sslEnabled()).isFalse();
    }

    @Test
    @Transactional
    @DisplayName("2. Re-registering existing custom domain or primary website domain throws ConflictException")
    void testDuplicateDomainConflict() {
        String customFqdn = "app-" + UUID.randomUUID().toString().substring(0, 6) + ".brand.com";
        RegisterCustomDomainRequest request = new RegisterCustomDomainRequest(customFqdn, "DNS_TXT");

        customDomainService.registerCustomDomain(tenantA.getId(), websiteA.getId(), request);

        // Conflict 1: Re-registering exact same domain throws 409
        assertThatThrownBy(() -> customDomainService.registerCustomDomain(tenantA.getId(), websiteA.getId(), request))
            .isInstanceOf(ConflictException.class)
            .hasMessageContaining("already registered");

        // Conflict 2: Registering a domain matching a primary website domain throws 409
        RegisterCustomDomainRequest primaryDomainRequest = new RegisterCustomDomainRequest(websiteA.getDomain(), "DNS_TXT");
        assertThatThrownBy(() -> customDomainService.registerCustomDomain(tenantA.getId(), websiteA.getId(), primaryDomainRequest))
            .isInstanceOf(ConflictException.class)
            .hasMessageContaining("conflicts with an existing primary website domain");
    }

    @Test
    @Transactional
    @DisplayName("3. Cross-tenant domain takeover is blocked")
    void testCrossTenantDomainTakeoverBlocked() {
        String victimDomain = "secure-" + UUID.randomUUID().toString().substring(0, 6) + ".corp.com";
        RegisterCustomDomainRequest requestA = new RegisterCustomDomainRequest(victimDomain, "DNS_TXT");
        CustomDomainResponse registeredA = customDomainService.registerCustomDomain(tenantA.getId(), websiteA.getId(), requestA);

        // Switch security context to User B (Tenant Beta)
        setAuthUser(userB.getEmail());

        // Attacker attempts to register the same domain for Tenant B
        RegisterCustomDomainRequest requestB = new RegisterCustomDomainRequest(victimDomain, "DNS_TXT");
        assertThatThrownBy(() -> customDomainService.registerCustomDomain(tenantB.getId(), websiteA.getId(), requestB))
            .isInstanceOf(Exception.class); // Either access denied for websiteA or conflict for domain

        // Attacker attempts to verify or hijack Tenant A's domain ID
        assertThatThrownBy(() -> customDomainService.verifyDomainOwnership(tenantB.getId(), registeredA.id()))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasMessageContaining("Custom domain not found for this tenant");
    }

    @Test
    @Transactional
    @DisplayName("4. Domain verification transitions to ACTIVE and configures TLS certificate")
    void testVerifyDomainOwnershipAndActivation() {
        String testDomain = "api-" + UUID.randomUUID().toString().substring(0, 6) + ".partner.io";
        RegisterCustomDomainRequest request = new RegisterCustomDomainRequest(testDomain, "DNS_TXT");
        CustomDomainResponse registered = customDomainService.registerCustomDomain(tenantA.getId(), websiteA.getId(), request);

        // Before the TXT record exists, verification must not activate the domain
        when(dnsTxtResolver.lookupTxt(eq("_smartlb-challenge." + testDomain), anyInt())).thenReturn(List.of());
        VerifyDomainResponse pending = customDomainService.verifyDomainOwnership(tenantA.getId(), registered.id());
        assertThat(pending.verified()).isFalse();
        assertThat(pending.status()).isEqualTo(DomainStatus.PENDING_VERIFICATION);

        // Tenant publishes the challenge TXT record
        when(dnsTxtResolver.lookupTxt(eq("_smartlb-challenge." + testDomain), anyInt()))
            .thenReturn(List.of(registered.verificationToken()));
        VerifyDomainResponse verifyResponse = customDomainService.verifyDomainOwnership(tenantA.getId(), registered.id());

        assertThat(verifyResponse.verified()).isTrue();
        assertThat(verifyResponse.status()).isEqualTo(DomainStatus.ACTIVE);

        CustomDomain domainInDb = customDomainRepository.findById(registered.id()).orElseThrow();
        assertThat(domainInDb.getStatus()).isEqualTo(DomainStatus.ACTIVE);
        assertThat(domainInDb.isSslEnabled()).isTrue();
        assertThat(domainInDb.getCertificateArn()).contains("arn:aws:acm:");
        assertThat(domainInDb.getActivatedAt()).isNotNull();
    }

    @Test
    @Transactional
    @DisplayName("5. HttpReverseProxyService resolves customer website via active Custom Domain host")
    void testHttpReverseProxyResolvesCustomDomain() {
        String customDomainName = "portal-" + UUID.randomUUID().toString().substring(0, 6) + ".client.org";
        CustomDomain customDomain = customDomainRepository.save(CustomDomain.builder()
            .tenant(tenantA)
            .website(websiteA)
            .domain(customDomainName)
            .verificationToken("smartlb-domain-verify=mock-token")
            .status(DomainStatus.ACTIVE)
            .sslEnabled(true)
            .build());

        // 1. Valid active custom domain Host header
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Host", customDomainName + ":443");

        Website resolved = httpReverseProxyService.resolveWebsite(request);
        assertThat(resolved).isNotNull();
        assertThat(resolved.getId()).isEqualTo(websiteA.getId());
        assertThat(resolved.getDomain()).isEqualTo(websiteA.getDomain());

        // 2. Pending or disabled custom domain should NOT resolve
        customDomain.setStatus(DomainStatus.PENDING_VERIFICATION);
        customDomainRepository.save(customDomain);

        MockHttpServletRequest pendingRequest = new MockHttpServletRequest();
        pendingRequest.addHeader("Host", customDomainName);
        assertThatThrownBy(() -> httpReverseProxyService.resolveWebsite(pendingRequest))
            .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("6. ClientIpResolver correctly detects true client IP and shields against XFF spoofing")
    void testClientIpResolverAntiSpoofing() {
        // Case A: Untrusted direct peer connecting directly (e.g. 198.51.100.1 attacker)
        // Injects spoofed X-Forwarded-For: 203.0.113.195
        MockHttpServletRequest directUntrustedReq = new MockHttpServletRequest();
        directUntrustedReq.setRemoteAddr("198.51.100.1");
        directUntrustedReq.addHeader("X-Forwarded-For", "203.0.113.195");

        String resolvedUntrusted = clientIpResolver.resolveClientIp(directUntrustedReq);
        // Must reject spoofed header and return direct untrusted peer
        assertThat(resolvedUntrusted).isEqualTo("198.51.100.1");

        // Case B: Trusted ALB proxy (127.0.0.1 or 10.0.1.20) forwarding true client IP
        MockHttpServletRequest trustedAlbReq = new MockHttpServletRequest();
        trustedAlbReq.setRemoteAddr("127.0.0.1");
        trustedAlbReq.addHeader("X-Forwarded-For", "203.0.113.195, 10.0.1.50");

        String resolvedTrusted = clientIpResolver.resolveClientIp(trustedAlbReq);
        // Must walk backwards past trusted 10.0.1.50 and return true client 203.0.113.195
        assertThat(resolvedTrusted).isEqualTo("203.0.113.195");
    }

    @Test
    @DisplayName("7. TargetSecurityValidator shields against Cloud Metadata SSRF (169.254.169.254)")
    void testTargetSecurityValidatorBlocksMetadataSSRF() {
        // AWS / GCP / Azure IMDS endpoint
        assertThat(targetSecurityValidator.isProxyTargetAllowed("169.254.169.254", 80)).isFalse();
        assertThat(targetSecurityValidator.isProxyTargetAllowed("metadata.google.internal", 80)).isFalse();
        assertThat(targetSecurityValidator.isProxyTargetAllowed("169.254.1.1", 80)).isFalse();
        assertThat(targetSecurityValidator.isProxyTargetAllowed("100.100.100.200", 80)).isFalse();

        // Valid external/backend hosts
        assertThat(targetSecurityValidator.isTargetAllowed("93.184.216.34", 443, false)).isTrue();
        assertThat(targetSecurityValidator.isTargetAllowed("backend-server.local", 8080, true)).isTrue();
    }

    @Test
    @DisplayName("8. ApiGatewayHeaderFilter populates correlation ID, request ID, and response headers")
    void testApiGatewayHeaderFilterInjectsCorrelationHeaders() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.setAttribute(ApiGatewayHeaderFilter.HEADER_RATE_LIMIT_LIMIT, "1000");
        request.setAttribute(ApiGatewayHeaderFilter.HEADER_RATE_LIMIT_REMAINING, "999");
        MockHttpServletResponse response = new MockHttpServletResponse();

        MockFilterChain filterChain = new MockFilterChain();

        apiGatewayHeaderFilter.doFilter(request, response, filterChain);

        assertThat(response.getHeader(ApiGatewayHeaderFilter.HEADER_REQUEST_ID)).isNotBlank();
        assertThat(response.getHeader(ApiGatewayHeaderFilter.HEADER_CORRELATION_ID)).isNotBlank();
        assertThat(response.getHeader(ApiGatewayHeaderFilter.HEADER_CLIENT_IP)).isEqualTo("127.0.0.1");
        assertThat(response.getHeader(ApiGatewayHeaderFilter.HEADER_RATE_LIMIT_LIMIT)).isEqualTo("1000");
        assertThat(response.getHeader(ApiGatewayHeaderFilter.HEADER_RATE_LIMIT_REMAINING)).isEqualTo("999");

        // Verify MDC cleanup
        assertThat(MDC.get(ApiGatewayHeaderFilter.MDC_REQUEST_ID)).isNull();
        assertThat(MDC.get(ApiGatewayHeaderFilter.MDC_CORRELATION_ID)).isNull();
    }
}
