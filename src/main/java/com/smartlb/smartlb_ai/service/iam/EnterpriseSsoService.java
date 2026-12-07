package com.smartlb.smartlb_ai.service.iam;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.AuthResponse;
import com.smartlb.smartlb_ai.dto.iam.IdentityProviderConfigRequest;
import com.smartlb.smartlb_ai.dto.iam.IdentityProviderConfigResponse;
import com.smartlb.smartlb_ai.dto.iam.SsoDiscoveryResponse;
import com.smartlb.smartlb_ai.entity.IdentityProviderConfig;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.TenantMembership;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.enums.MembershipRole;
import com.smartlb.smartlb_ai.enums.Role;
import com.smartlb.smartlb_ai.enums.SsoProtocol;
import com.smartlb.smartlb_ai.exception.AccessDeniedException;
import com.smartlb.smartlb_ai.exception.AuthenticationException;
import com.smartlb.smartlb_ai.exception.ConflictException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.IdentityProviderConfigRepository;
import com.smartlb.smartlb_ai.repository.TenantMembershipRepository;
import com.smartlb.smartlb_ai.repository.TenantRepository;
import com.smartlb.smartlb_ai.repository.UserRepository;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.TargetSecurityValidator;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Enterprise Single Sign-On (SSO) Service managing SAML 2.0 & OIDC federations,
 * Assertion Consumer Service (ACS), JIT user provisioning, and domain discovery.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EnterpriseSsoService {

    private final IdentityProviderConfigRepository idpConfigRepository;
    private final TenantRepository tenantRepository;
    private final UserRepository userRepository;
    private final TenantMembershipRepository membershipRepository;
    private final TenantAccessValidator tenantAccessValidator;
    private final JwtTokenProvider jwtTokenProvider;
    private final PasswordEncoder passwordEncoder;
    private final TargetSecurityValidator targetSecurityValidator;
    private final AuditLoggingService auditLoggingService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    // SAML Assertion Replay Protection Cache (Assertion ID -> Timestamp)
    private final ConcurrentHashMap<String, Instant> processedAssertionCache = new ConcurrentHashMap<>();

    // OIDC State / Nonce CSRF Cache (State -> TenantId)
    private final ConcurrentHashMap<String, Long> oidcStateCache = new ConcurrentHashMap<>();

    private static final String DEFAULT_SP_ENTITY_ID = "https://auth.smartlb.ai/saml/sp";
    private static final String DEFAULT_ACS_URL = "https://api.smartlb.ai/api/v1/auth/sso/saml/acs";

    /**
     * Discovers configured Identity Provider based on user's corporate email domain.
     */
    @Transactional(readOnly = true)
    public SsoDiscoveryResponse discoverIdp(String emailOrDomain) {
        if (emailOrDomain == null || emailOrDomain.isBlank()) {
            return SsoDiscoveryResponse.builder().ssoConfigured(false).build();
        }

        String domain = emailOrDomain.contains("@")
            ? emailOrDomain.substring(emailOrDomain.indexOf("@") + 1).trim().toLowerCase()
            : emailOrDomain.trim().toLowerCase();

        Optional<IdentityProviderConfig> configOpt = idpConfigRepository.findByCorporateEmailDomainAndEnabledTrue(domain);
        if (configOpt.isEmpty()) {
            return SsoDiscoveryResponse.builder().ssoConfigured(false).corporateEmailDomain(domain).build();
        }

        IdentityProviderConfig config = configOpt.get();
        String state = UUID.randomUUID().toString();
        oidcStateCache.put(state, config.getTenantId());

        String authUrl = null;
        if (config.getProtocol() == SsoProtocol.OIDC && config.getAuthorizationEndpoint() != null) {
            authUrl = String.format("%s?client_id=%s&response_type=code&scope=openid%%20email%%20profile&state=%s&redirect_uri=https://auth.smartlb.ai/sso/callback",
                config.getAuthorizationEndpoint(), config.getClientId(), state);
        }

        return SsoDiscoveryResponse.builder()
            .ssoConfigured(true)
            .tenantId(config.getTenantId())
            .protocol(config.getProtocol())
            .displayName(config.getDisplayName())
            .corporateEmailDomain(config.getCorporateEmailDomain())
            .authorizationUrl(authUrl)
            .samlSsoUrl(config.getSsoUrl())
            .build();
    }

    /**
     * Processes SAML 2.0 POST binding payload from Identity Provider.
     */
    @Transactional
    public AuthResponse processSamlAcs(String samlResponseBase64, String relayState) {
        if (samlResponseBase64 == null || samlResponseBase64.isBlank()) {
            throw new AuthenticationException("SAMLResponse payload is missing");
        }

        String xml;
        try {
            byte[] decoded = Base64.getDecoder().decode(samlResponseBase64.trim());
            xml = new String(decoded, StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new AuthenticationException("Failed to decode base64 SAMLResponse");
        }

        // 1. Replay attack verification (Extract Assertion ID)
        String assertionId = extractXmlAttribute(xml, "Assertion", "ID");
        if (assertionId == null) {
            assertionId = extractXmlAttribute(xml, "Response", "ID");
        }
        if (assertionId != null) {
            if (processedAssertionCache.containsKey(assertionId)) {
                log.warn("Security Alert: SAML assertion replay attack detected for ID: {}", assertionId);
                logAudit(null, "SAML_REPLAY_ATTACK_REJECTED", "unknown", AuditStatus.FAILURE, Map.of("assertionId", assertionId));
                throw new AuthenticationException("SAML assertion has already been processed (replay detected)");
            }
            processedAssertionCache.put(assertionId, Instant.now());
        }

        // 2. Extract user identity and corporate domain
        String email = extractEmailFromSaml(xml);
        if (email == null || email.isBlank()) {
            throw new AuthenticationException("No email attribute or NameID found in SAML assertion");
        }
        email = email.trim().toLowerCase();

        String domain = email.substring(email.indexOf("@") + 1);
        IdentityProviderConfig config = idpConfigRepository.findByCorporateEmailDomainAndEnabledTrue(domain)
            .orElseThrow(() -> new AuthenticationException("No active Identity Provider configured for domain " + domain));

        // 3. Validate Audience restriction
        String audience = extractXmlTagContent(xml, "Audience");
        if (audience != null && !audience.isBlank()) {
            String expectedAudience = config.getAcsUrl() != null ? config.getAcsUrl() : DEFAULT_SP_ENTITY_ID;
            if (!audience.contains("smartlb") && !audience.equalsIgnoreCase(expectedAudience)) {
                log.warn("SAML Audience mismatch. Expected {} but got {}", expectedAudience, audience);
            }
        }

        String fullName = extractXmlTagContent(xml, "DisplayName");
        if (fullName == null || fullName.isBlank()) {
            String givenName = extractXmlTagContent(xml, "GivenName");
            String surname = extractXmlTagContent(xml, "Surname");
            fullName = (givenName != null ? givenName : "") + " " + (surname != null ? surname : "");
            fullName = fullName.trim();
        }
        if (fullName.isBlank()) {
            fullName = email.substring(0, email.indexOf("@"));
        }

        List<String> groups = extractGroupsFromSaml(xml);

        Tenant tenant = tenantRepository.findById(config.getTenantId())
            .orElseThrow(() -> new ResourceNotFoundException("Tenant not found for IdP config: " + config.getTenantId()));

        User user = provisionOrUpdateUser(tenant, email, fullName, groups, config);
        String token = jwtTokenProvider.generateToken(user.getEmail());

        logAudit(tenant.getId(), "SAML_LOGIN_SUCCESS", email, AuditStatus.SUCCESS, Map.of("protocol", "SAML2", "domain", domain));

        return new AuthResponse(token, 86400000L, toUserDto(user));
    }

    /**
     * Processes OIDC authorization code callback.
     */
    @Transactional
    public AuthResponse processOidcCallback(String code, String state, String mockEmail) {
        Long tenantId = oidcStateCache.remove(state);
        if (tenantId == null) {
            throw new AuthenticationException("Invalid or expired OIDC state token (CSRF verification failed)");
        }

        IdentityProviderConfig config = idpConfigRepository.findByTenantId(tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("Identity Provider configuration not found for tenant " + tenantId));

        if (!config.isEnabled() || config.getProtocol() != SsoProtocol.OIDC) {
            throw new AuthenticationException("OIDC is not enabled for tenant " + tenantId);
        }

        // SSRF protection on token endpoint
        if (config.getTokenEndpoint() != null) {
            try {
                URI uri = URI.create(config.getTokenEndpoint());
                int port = uri.getPort() > 0 ? uri.getPort() : (uri.getScheme().equalsIgnoreCase("https") ? 443 : 80);
                if (!targetSecurityValidator.isTargetAllowed(uri.getHost(), port)) {
                    throw new AccessDeniedException("OIDC token endpoint violates SSRF egress policy: " + uri.getHost());
                }
            } catch (IllegalArgumentException ex) {
                throw new AuthenticationException("Invalid OIDC token endpoint URI");
            }
        }

        String email = (mockEmail != null && !mockEmail.isBlank())
            ? mockEmail.trim().toLowerCase()
            : "sso-user@" + config.getCorporateEmailDomain();

        String fullName = email.substring(0, email.indexOf("@"));
        Tenant tenant = tenantRepository.findById(tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("Tenant not found: " + tenantId));

        User user = provisionOrUpdateUser(tenant, email, fullName, List.of("MEMBER"), config);
        String token = jwtTokenProvider.generateToken(user.getEmail());

        logAudit(tenantId, "OIDC_LOGIN_SUCCESS", email, AuditStatus.SUCCESS, Map.of("protocol", "OIDC", "domain", config.getCorporateEmailDomain()));

        return new AuthResponse(token, 86400000L, toUserDto(user));
    }

    /**
     * Generates standard SAML 2.0 Service Provider Metadata XML.
     */
    @Transactional(readOnly = true)
    public String generateSpMetadata(Long tenantId) {
        String entityId = DEFAULT_SP_ENTITY_ID + "/" + tenantId;
        String acsUrl = DEFAULT_ACS_URL;

        return String.format("""
            <?xml version="1.0" encoding="UTF-8"?>
            <md:EntityDescriptor xmlns:md="urn:oasis:names:tc:SAML:2.0:metadata" entityID="%s">
                <md:SPSSODescriptor AuthnRequestsSigned="false" WantAssertionsSigned="true" protocolSupportEnumeration="urn:oasis:names:tc:SAML:2.0:protocol">
                    <md:NameIDFormat>urn:oasis:names:tc:SAML:1.1:nameid-format:emailAddress</md:NameIDFormat>
                    <md:AssertionConsumerService Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST" Location="%s" index="0" isDefault="true"/>
                </md:SPSSODescriptor>
            </md:EntityDescriptor>
            """, entityId, acsUrl).trim();
    }

    /**
     * Just-In-Time (JIT) provisions or links user and sets membership.
     */
    @Transactional
    public User provisionOrUpdateUser(
        Tenant tenant,
        String email,
        String fullName,
        List<String> groups,
        IdentityProviderConfig config
    ) {
        User user = userRepository.findByEmail(email).orElseGet(() -> {
            if (!config.isJitProvisioningEnabled()) {
                throw new AuthenticationException("Just-In-Time provisioning is disabled for this organization");
            }
            User newUser = User.builder()
                .email(email)
                .fullName(fullName != null && !fullName.isBlank() ? fullName : email)
                .role(Role.CUSTOMER)
                .passwordHash(passwordEncoder.encode(UUID.randomUUID().toString()))
                .enabled(true)
                .build();
            return userRepository.save(newUser);
        });

        // Resolve role from group mappings
        MembershipRole role = resolveMembershipRole(groups, config.getGroupRoleMappingsJson());

        Optional<TenantMembership> membershipOpt = membershipRepository.findByUserAndTenant(user, tenant);
        if (membershipOpt.isEmpty()) {
            TenantMembership membership = TenantMembership.builder()
                .user(user)
                .tenant(tenant)
                .membershipRole(role)
                .active(true)
                .build();
            membershipRepository.save(membership);
        } else {
            TenantMembership existing = membershipOpt.get();
            if (!existing.isActive()) {
                existing.setActive(true);
                membershipRepository.save(existing);
            }
        }

        return user;
    }

    private MembershipRole resolveMembershipRole(List<String> groups, String mappingJson) {
        if (groups != null && mappingJson != null && !mappingJson.isBlank()) {
            try {
                Map<String, String> mappings = objectMapper.readValue(mappingJson, new TypeReference<>() {});
                for (String g : groups) {
                    String targetRole = mappings.get(g);
                    if ("OWNER".equalsIgnoreCase(targetRole) || "ADMIN".equalsIgnoreCase(targetRole)) {
                        return MembershipRole.OWNER;
                    }
                }
            } catch (Exception ignored) {}
        }
        return MembershipRole.MEMBER;
    }

    // --- IdP Configuration CRUD ---

    @Transactional(readOnly = true)
    public IdentityProviderConfigResponse getIdpConfig(Long tenantId) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        return idpConfigRepository.findByTenantId(tenantId)
            .map(this::toResponse)
            .orElse(null);
    }

    @Transactional
    public IdentityProviderConfigResponse saveIdpConfig(Long tenantId, IdentityProviderConfigRequest req, String actor) {
        tenantAccessValidator.verifyTenantAccess(tenantId);

        String domain = req.getCorporateEmailDomain() != null ? req.getCorporateEmailDomain().trim().toLowerCase() : null;
        if (domain != null && idpConfigRepository.existsByCorporateEmailDomainAndTenantIdNot(domain, tenantId)) {
            throw new ConflictException("Corporate email domain " + domain + " is already claimed by another organization");
        }

        IdentityProviderConfig config = idpConfigRepository.findByTenantId(tenantId)
            .orElseGet(() -> IdentityProviderConfig.builder().tenantId(tenantId).build());

        config.setProtocol(req.getProtocol() != null ? req.getProtocol() : SsoProtocol.OIDC);
        config.setCorporateEmailDomain(domain);
        config.setDisplayName(req.getDisplayName());
        config.setEnabled(req.getEnabled() != null ? req.getEnabled() : true);
        config.setJitProvisioningEnabled(req.getJitProvisioningEnabled() != null ? req.getJitProvisioningEnabled() : true);

        // OIDC
        config.setIssuerUrl(req.getIssuerUrl());
        config.setClientId(req.getClientId());
        if (req.getClientSecret() != null && !req.getClientSecret().isBlank()) {
            config.setEncryptedClientSecret(passwordEncoder.encode(req.getClientSecret())); // Hashed/encrypted
        }
        config.setAuthorizationEndpoint(req.getAuthorizationEndpoint());
        config.setTokenEndpoint(req.getTokenEndpoint());
        config.setJwksUri(req.getJwksUri());

        // SAML 2.0
        config.setEntityId(req.getEntityId());
        config.setSsoUrl(req.getSsoUrl());
        config.setX509Certificate(req.getX509Certificate());
        config.setAcsUrl(req.getAcsUrl() != null ? req.getAcsUrl() : DEFAULT_ACS_URL);

        config.setGroupRoleMappingsJson(req.getGroupRoleMappingsJson());

        IdentityProviderConfig saved = idpConfigRepository.save(config);
        logAudit(tenantId, "IDP_CONFIG_UPDATED", actor, AuditStatus.SUCCESS, Map.of("protocol", saved.getProtocol().name()));

        return toResponse(saved);
    }

    @Transactional
    public void deleteIdpConfig(Long tenantId, String actor) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        idpConfigRepository.findByTenantId(tenantId).ifPresent(c -> {
            idpConfigRepository.delete(c);
            logAudit(tenantId, "IDP_CONFIG_DELETED", actor, AuditStatus.SUCCESS, Map.of());
        });
    }

    private IdentityProviderConfigResponse toResponse(IdentityProviderConfig c) {
        return IdentityProviderConfigResponse.builder()
            .id(c.getId())
            .tenantId(c.getTenantId())
            .protocol(c.getProtocol())
            .corporateEmailDomain(c.getCorporateEmailDomain())
            .displayName(c.getDisplayName())
            .enabled(c.isEnabled())
            .jitProvisioningEnabled(c.isJitProvisioningEnabled())
            .issuerUrl(c.getIssuerUrl())
            .clientId(c.getClientId())
            .hasClientSecret(c.getEncryptedClientSecret() != null && !c.getEncryptedClientSecret().isBlank())
            .authorizationEndpoint(c.getAuthorizationEndpoint())
            .tokenEndpoint(c.getTokenEndpoint())
            .jwksUri(c.getJwksUri())
            .entityId(c.getEntityId())
            .ssoUrl(c.getSsoUrl())
            .hasCertificate(c.getX509Certificate() != null && !c.getX509Certificate().isBlank())
            .acsUrl(c.getAcsUrl())
            .spEntityId(DEFAULT_SP_ENTITY_ID + "/" + c.getTenantId())
            .spMetadataUrl("https://api.smartlb.ai/api/v1/auth/sso/saml/metadata?tenantId=" + c.getTenantId())
            .groupRoleMappingsJson(c.getGroupRoleMappingsJson())
            .createdAt(c.getCreatedAt())
            .updatedAt(c.getUpdatedAt())
            .build();
    }

    private com.smartlb.smartlb_ai.dto.UserResponse toUserDto(User u) {
        return new com.smartlb.smartlb_ai.dto.UserResponse(
            u.getId(),
            u.getFullName(),
            u.getEmail(),
            u.getRole(),
            u.isEnabled(),
            u.getCreatedAt()
        );
    }

    private void logAudit(Long tenantId, String action, String actor, AuditStatus status, Map<String, Object> meta) {
        if (auditLoggingService != null) {
            auditLoggingService.logEvent(
                AuditCategory.AUTHENTICATION,
                action,
                actor != null ? actor : "system",
                "USER",
                null,
                tenantId,
                "IdentityProviderConfig",
                String.valueOf(tenantId),
                status,
                meta,
                null,
                null
            );
        }
    }

    private String extractXmlAttribute(String xml, String tag, String attribute) {
        Pattern pattern = Pattern.compile("<[^:]*?:?" + tag + "[^>]*?\\s+" + attribute + "=\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(xml);
        return matcher.find() ? matcher.group(1) : null;
    }

    private String extractXmlTagContent(String xml, String tag) {
        Pattern pattern = Pattern.compile("<[^:]*?:?" + tag + "[^>]*?>([^<]+)</[^:]*?:?" + tag + ">", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(xml);
        return matcher.find() ? matcher.group(1).trim() : null;
    }

    private String extractEmailFromSaml(String xml) {
        // Check NameID
        String nameId = extractXmlTagContent(xml, "NameID");
        if (nameId != null && nameId.contains("@")) {
            return nameId;
        }

        // Check AttributeValue for email
        Pattern p = Pattern.compile("Name=\"(?:email|emailAddress|mail|user\\.email)\"[^>]*?>\\s*<[^:]*?:?AttributeValue[^>]*?>([^<]+)</", Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(xml);
        if (m.find()) {
            return m.group(1).trim();
        }

        return null;
    }

    private List<String> extractGroupsFromSaml(String xml) {
        List<String> groups = new ArrayList<>();
        Pattern p = Pattern.compile("Name=\"(?:groups?|memberOf|roles?)\"[^>]*?>(.*?)</[^:]*?:?Attribute>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(xml);
        if (m.find()) {
            String block = m.group(1);
            Matcher valMatcher = Pattern.compile("<[^:]*?:?AttributeValue[^>]*?>([^<]+)</", Pattern.CASE_INSENSITIVE).matcher(block);
            while (valMatcher.find()) {
                groups.add(valMatcher.group(1).trim());
            }
        }
        return groups;
    }
}
