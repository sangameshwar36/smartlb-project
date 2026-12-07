package com.smartlb.smartlb_ai.service.iam;

import com.smartlb.smartlb_ai.dto.AuthResponse;
import com.smartlb.smartlb_ai.dto.iam.IdentityProviderConfigRequest;
import com.smartlb.smartlb_ai.dto.iam.IdentityProviderConfigResponse;
import com.smartlb.smartlb_ai.dto.iam.SsoDiscoveryResponse;
import com.smartlb.smartlb_ai.entity.IdentityProviderConfig;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.TenantMembership;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.enums.MembershipRole;
import com.smartlb.smartlb_ai.enums.Role;
import com.smartlb.smartlb_ai.enums.SsoProtocol;
import com.smartlb.smartlb_ai.exception.AuthenticationException;
import com.smartlb.smartlb_ai.repository.IdentityProviderConfigRepository;
import com.smartlb.smartlb_ai.repository.TenantMembershipRepository;
import com.smartlb.smartlb_ai.repository.TenantRepository;
import com.smartlb.smartlb_ai.repository.UserRepository;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.TargetSecurityValidator;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EnterpriseSsoServiceTest {

    @Mock
    private IdentityProviderConfigRepository idpConfigRepository;
    @Mock
    private TenantRepository tenantRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private TenantMembershipRepository membershipRepository;
    @Mock
    private JwtTokenProvider jwtTokenProvider;
    @Mock
    private TenantAccessValidator tenantAccessValidator;
    @Mock
    private AuditLoggingService auditLoggingService;
    @Mock
    private TargetSecurityValidator targetSecurityValidator;
    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private EnterpriseSsoService ssoService;

    private Tenant tenant;
    private IdentityProviderConfig samlConfig;
    private User user;

    @BeforeEach
    void setUp() {
        tenant = Tenant.builder().id(100L).name("Acme Corp").slug("acme").build();

        samlConfig = IdentityProviderConfig.builder()
            .id(1L)
            .tenantId(100L)
            .corporateEmailDomain("acme.corp")
            .protocol(SsoProtocol.SAML2)
            .enabled(true)
            .jitProvisioningEnabled(true)
            .entityId("https://idp.acme.corp")
            .ssoUrl("https://idp.acme.corp/sso")
            .x509Certificate("MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEA...")
            .build();

        user = User.builder()
            .id(50L)
            .email("alice@acme.corp")
            .fullName("Alice Smith")
            .role(Role.CUSTOMER)
            .enabled(true)
            .createdAt(Instant.now())
            .build();
    }

    @Test
    @DisplayName("SSO Discovery returns configured IdP for matched email domain")
    void testDiscoverIdp_Success() {
        when(idpConfigRepository.findByCorporateEmailDomainAndEnabledTrue("acme.corp"))
            .thenReturn(Optional.of(samlConfig));

        SsoDiscoveryResponse response = ssoService.discoverIdp("alice@acme.corp");

        assertThat(response.isSsoConfigured()).isTrue();
        assertThat(response.getCorporateEmailDomain()).isEqualTo("acme.corp");
        assertThat(response.getProtocol()).isEqualTo(SsoProtocol.SAML2);
        assertThat(response.getSamlSsoUrl()).contains("https://idp.acme.corp/sso");
    }

    @Test
    @DisplayName("SSO Discovery returns not configured for unconfigured domain")
    void testDiscoverIdp_NotFound() {
        when(idpConfigRepository.findByCorporateEmailDomainAndEnabledTrue("unknown.com"))
            .thenReturn(Optional.empty());

        SsoDiscoveryResponse response = ssoService.discoverIdp("bob@unknown.com");

        assertThat(response.isSsoConfigured()).isFalse();
        assertThat(response.getCorporateEmailDomain()).isEqualTo("unknown.com");
    }

    @Test
    @DisplayName("Generate SAML SP Metadata XML returns compliant descriptor")
    void testGenerateSpMetadata() {
        String metadata = ssoService.generateSpMetadata(100L);

        assertThat(metadata).contains("EntityDescriptor");
        assertThat(metadata).contains("AssertionConsumerService");
        assertThat(metadata).contains("/api/v1/auth/sso/saml/acs");
    }

    @Test
    @DisplayName("Process SAML ACS parses assertion and authenticates user")
    void testProcessSamlAcs_Success() {
        String mockXml = """
            <samlp:Response xmlns:samlp="urn:oasis:names:tc:SAML:2.0:protocol" ID="_resp_123">
                <saml:Assertion xmlns:saml="urn:oasis:names:tc:SAML:2.0:assertion" ID="_assert_999">
                    <saml:Subject>
                        <saml:NameID>alice@acme.corp</saml:NameID>
                    </saml:Subject>
                    <saml:AttributeStatement>
                        <saml:Attribute Name="displayName">
                            <saml:AttributeValue>Alice Smith</saml:AttributeValue>
                        </saml:Attribute>
                    </saml:AttributeStatement>
                </saml:Assertion>
            </samlp:Response>
            """;
        String base64 = Base64.getEncoder().encodeToString(mockXml.getBytes(StandardCharsets.UTF_8));

        when(idpConfigRepository.findByCorporateEmailDomainAndEnabledTrue("acme.corp"))
            .thenReturn(Optional.of(samlConfig));
        when(tenantRepository.findById(100L)).thenReturn(Optional.of(tenant));
        when(userRepository.findByEmail("alice@acme.corp")).thenReturn(Optional.of(user));
        when(membershipRepository.findByUserAndTenant(user, tenant))
            .thenReturn(Optional.of(TenantMembership.builder().user(user).tenant(tenant).membershipRole(MembershipRole.MEMBER).active(true).build()));
        when(jwtTokenProvider.generateToken("alice@acme.corp")).thenReturn("mock-jwt-token");

        AuthResponse authResponse = ssoService.processSamlAcs(base64, null);

        assertThat(authResponse).isNotNull();
        assertThat(authResponse.accessToken()).isEqualTo("mock-jwt-token");
        assertThat(authResponse.user().email()).isEqualTo("alice@acme.corp");
    }

    @Test
    @DisplayName("Process SAML ACS rejects replayed assertion ID")
    void testProcessSamlAcs_ReplayAttackRejected() {
        String mockXml = """
            <samlp:Response xmlns:samlp="urn:oasis:names:tc:SAML:2.0:protocol" ID="_resp_replay">
                <saml:Assertion xmlns:saml="urn:oasis:names:tc:SAML:2.0:assertion" ID="_assert_replay_100">
                    <saml:Subject>
                        <saml:NameID>alice@acme.corp</saml:NameID>
                    </saml:Subject>
                </saml:Assertion>
            </samlp:Response>
            """;
        String base64 = Base64.getEncoder().encodeToString(mockXml.getBytes(StandardCharsets.UTF_8));

        when(idpConfigRepository.findByCorporateEmailDomainAndEnabledTrue("acme.corp"))
            .thenReturn(Optional.of(samlConfig));
        when(tenantRepository.findById(100L)).thenReturn(Optional.of(tenant));
        when(userRepository.findByEmail("alice@acme.corp")).thenReturn(Optional.of(user));
        when(membershipRepository.findByUserAndTenant(user, tenant))
            .thenReturn(Optional.of(TenantMembership.builder().user(user).tenant(tenant).membershipRole(MembershipRole.MEMBER).active(true).build()));
        when(jwtTokenProvider.generateToken("alice@acme.corp")).thenReturn("mock-jwt-token");

        // First call succeeds
        ssoService.processSamlAcs(base64, null);

        // Second call with same assertion ID MUST fail
        assertThatThrownBy(() -> ssoService.processSamlAcs(base64, null))
            .isInstanceOf(AuthenticationException.class)
            .hasMessageContaining("replay detected");
    }

    @Test
    @DisplayName("Process SAML ACS rejects login when JIT provisioning is disabled and user does not exist")
    void testProcessSamlAcs_JitDisabledThrows() {
        samlConfig.setJitProvisioningEnabled(false);
        String mockXml = """
            <samlp:Response xmlns:samlp="urn:oasis:names:tc:SAML:2.0:protocol" ID="_resp_nojit">
                <saml:Assertion xmlns:saml="urn:oasis:names:tc:SAML:2.0:assertion" ID="_assert_nojit_1">
                    <saml:Subject>
                        <saml:NameID>newuser@acme.corp</saml:NameID>
                    </saml:Subject>
                </saml:Assertion>
            </samlp:Response>
            """;
        String base64 = Base64.getEncoder().encodeToString(mockXml.getBytes(StandardCharsets.UTF_8));

        when(idpConfigRepository.findByCorporateEmailDomainAndEnabledTrue("acme.corp"))
            .thenReturn(Optional.of(samlConfig));
        when(tenantRepository.findById(100L)).thenReturn(Optional.of(tenant));
        when(userRepository.findByEmail("newuser@acme.corp")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> ssoService.processSamlAcs(base64, null))
            .isInstanceOf(AuthenticationException.class)
            .hasMessageContaining("Just-In-Time provisioning is disabled");
    }

    @Test
    @DisplayName("Process OIDC Callback rejects invalid or expired state token")
    void testProcessOidcCallback_InvalidState() {
        assertThatThrownBy(() -> ssoService.processOidcCallback("mock-code", "invalid-state-token", null))
            .isInstanceOf(AuthenticationException.class)
            .hasMessageContaining("CSRF verification failed");
    }
}
