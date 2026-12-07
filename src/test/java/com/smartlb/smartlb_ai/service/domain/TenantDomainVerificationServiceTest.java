package com.smartlb.smartlb_ai.service.domain;

import com.smartlb.smartlb_ai.dto.domain.DomainVerificationResult;
import com.smartlb.smartlb_ai.entity.CustomDomain;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.DomainStatus;
import com.smartlb.smartlb_ai.exception.AccessDeniedException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.CustomDomainRepository;
import com.smartlb.smartlb_ai.service.TargetSecurityValidator;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.cache.DistributedCacheService;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("TenantDomainVerificationService Unit Tests")
class TenantDomainVerificationServiceTest {

    @Mock
    private CustomDomainRepository customDomainRepository;
    @Mock
    private TenantAccessValidator tenantAccessValidator;
    @Mock
    private TargetSecurityValidator targetSecurityValidator;
    @Mock
    private AuditLoggingService auditLoggingService;
    @Mock
    private DistributedCacheService cacheService;
    @Mock
    private DomainOwnershipVerifier domainOwnershipVerifier;

    private TenantDomainVerificationService verificationService;

    private Tenant tenantA;
    private Tenant tenantB;
    private Website websiteA;
    private CustomDomain validDomain;

    @BeforeEach
    void setUp() {
        verificationService = new TenantDomainVerificationService(
                customDomainRepository,
                tenantAccessValidator,
                targetSecurityValidator,
                auditLoggingService,
                cacheService
        );
        verificationService.setDomainOwnershipVerifier(domainOwnershipVerifier);

        tenantA = Tenant.builder().id(1L).name("Acme Corp").build();
        tenantB = Tenant.builder().id(2L).name("Evil Corp").build();
        websiteA = Website.builder().id(10L).tenant(tenantA).domain("acme.smartlb.ai").build();

        validDomain = CustomDomain.builder()
                .id(100L)
                .tenant(tenantA)
                .website(websiteA)
                .domain("shop.acmecorp.com")
                .verificationToken("token-xyz-12345")
                .status(DomainStatus.PENDING_DNS)
                .build();
    }

    @Test
    @DisplayName("Successful DNS challenge match transitions status from PENDING_DNS -> VERIFIED -> ACTIVE")
    void testVerifyDomainSuccess() {
        when(customDomainRepository.findById(100L)).thenReturn(Optional.of(validDomain));
        when(targetSecurityValidator.isTargetAllowed(eq("shop.acmecorp.com"), eq(443), eq(false))).thenReturn(true);
        when(customDomainRepository.save(any(CustomDomain.class))).thenAnswer(inv -> inv.getArgument(0));

        when(domainOwnershipVerifier.isTokenPublished("shop.acmecorp.com", "token-xyz-12345")).thenReturn(true);

        DomainVerificationResult result = verificationService.verifyTenantDomain(1L, 100L);

        assertThat(result.verified()).isTrue();
        assertThat(result.status()).isEqualTo(DomainStatus.ACTIVE);
        assertThat(result.challengeRecord()).isEqualTo("_smartlb-challenge.shop.acmecorp.com");
        assertThat(result.expectedValue()).isEqualTo("token-xyz-12345");
        assertThat(validDomain.getStatus()).isEqualTo(DomainStatus.ACTIVE);
        assertThat(validDomain.isSslEnabled()).isTrue();

        verify(cacheService).evictDomain("shop.acmecorp.com");
        verify(customDomainRepository).save(validDomain);
    }

    @Test
    @DisplayName("Without a DNS verifier wired, verification fails closed and stays PENDING_DNS")
    void testVerifyDomainFailsClosedWithoutVerifier() {
        verificationService.setDomainOwnershipVerifier(null);
        when(customDomainRepository.findById(100L)).thenReturn(Optional.of(validDomain));
        when(targetSecurityValidator.isTargetAllowed(eq("shop.acmecorp.com"), eq(443), eq(false))).thenReturn(true);
        when(customDomainRepository.save(any(CustomDomain.class))).thenAnswer(inv -> inv.getArgument(0));

        DomainVerificationResult result = verificationService.verifyTenantDomain(1L, 100L);

        assertThat(result.verified()).isFalse();
        assertThat(validDomain.getStatus()).isEqualTo(DomainStatus.PENDING_DNS);
    }

    @Test
    @DisplayName("Failed DNS challenge match retains PENDING_DNS status with detailed instructions")
    void testVerifyDomainPendingDns() {
        when(customDomainRepository.findById(100L)).thenReturn(Optional.of(validDomain));
        when(targetSecurityValidator.isTargetAllowed(eq("shop.acmecorp.com"), eq(443), eq(false))).thenReturn(true);
        when(customDomainRepository.save(any(CustomDomain.class))).thenAnswer(inv -> inv.getArgument(0));

        when(domainOwnershipVerifier.isTokenPublished("shop.acmecorp.com", "token-xyz-12345")).thenReturn(false);

        DomainVerificationResult result = verificationService.verifyTenantDomain(1L, 100L);

        assertThat(result.verified()).isFalse();
        assertThat(result.status()).isEqualTo(DomainStatus.PENDING_DNS);
        assertThat(validDomain.getStatus()).isEqualTo(DomainStatus.PENDING_DNS);
        assertThat(result.message()).contains("_smartlb-challenge.shop.acmecorp.com");
    }

    @Test
    @DisplayName("TargetSecurityValidator SSRF check rejects cloud metadata/link-local domain names")
    void testRejectsSsrfMetadataDomain() {
        CustomDomain metadataDomain = CustomDomain.builder()
                .id(101L)
                .tenant(tenantA)
                .website(websiteA)
                .domain("169.254.169.254")
                .verificationToken("token-ssrf")
                .status(DomainStatus.PENDING_DNS)
                .build();

        when(customDomainRepository.findById(101L)).thenReturn(Optional.of(metadataDomain));
        when(targetSecurityValidator.isTargetAllowed(eq("169.254.169.254"), eq(443), eq(false))).thenReturn(false);

        assertThatThrownBy(() -> verificationService.verifyTenantDomain(1L, 101L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cannot target loopback, private RFC 1918, or cloud metadata");

        assertThat(metadataDomain.getStatus()).isEqualTo(DomainStatus.ERROR);
    }

    @Test
    @DisplayName("Rejects internal and reserved TLDs (e.g. cluster.local, corp.internal)")
    void testRejectsInternalTlds() {
        CustomDomain internalDomain = CustomDomain.builder()
                .id(102L)
                .tenant(tenantA)
                .website(websiteA)
                .domain("api.cluster.local")
                .verificationToken("token-internal")
                .status(DomainStatus.PENDING_DNS)
                .build();

        when(customDomainRepository.findById(102L)).thenReturn(Optional.of(internalDomain));
        when(targetSecurityValidator.isTargetAllowed(eq("api.cluster.local"), eq(443), eq(false))).thenReturn(true);

        assertThatThrownBy(() -> verificationService.verifyTenantDomain(1L, 102L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("internal, local, or cluster TLDs are not permitted");

        assertThat(internalDomain.getStatus()).isEqualTo(DomainStatus.ERROR);
    }

    @Test
    @DisplayName("Cross-tenant verification attempt triggers IDOR defense and throws AccessDeniedException")
    void testIdorCrossTenantVerificationRejected() {
        when(customDomainRepository.findById(100L)).thenReturn(Optional.of(validDomain));

        // Tenant B attempts to verify domain belonging to Tenant A
        assertThatThrownBy(() -> verificationService.verifyTenantDomain(2L, 100L))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Custom domain does not belong to this tenant");
    }

    @Test
    @DisplayName("Non-existent custom domain throws ResourceNotFoundException")
    void testNonExistentDomainThrowsNotFound() {
        when(customDomainRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> verificationService.verifyTenantDomain(1L, 999L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Custom domain not found with id: 999");
    }
}
