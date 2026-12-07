package com.smartlb.smartlb_ai.service.iam;

import com.smartlb.smartlb_ai.dto.iam.*;
import com.smartlb.smartlb_ai.entity.*;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.enums.MembershipRole;
import com.smartlb.smartlb_ai.enums.Role;
import com.smartlb.smartlb_ai.exception.AccessDeniedException;
import com.smartlb.smartlb_ai.exception.BadRequestException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.*;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ScimProvisioningService {

    private final ScimTokenRepository scimTokenRepository;
    private final TenantRepository tenantRepository;
    private final UserRepository userRepository;
    private final TenantMembershipRepository membershipRepository;
    private final CustomRoleRepository customRoleRepository;
    private final TenantAccessValidator tenantAccessValidator;
    private final AuditLoggingService auditLoggingService;
    private final PasswordEncoder passwordEncoder;

    private final SecureRandom secureRandom = new SecureRandom();

    // ==========================================
    // SCIM Bearer Token Management (Admin Facing)
    // ==========================================

    @Transactional
    public ScimTokenCreatedResponse createToken(Long tenantId, ScimTokenCreateRequest req) {
        tenantAccessValidator.verifyPermission(tenantId, "iam:manage");

        byte[] randomBytes = new byte[24];
        secureRandom.nextBytes(randomBytes);
        String rawHex = HexFormat.of().formatHex(randomBytes);
        String rawToken = "scim_live_" + rawHex;
        String prefix = rawToken.substring(0, 16);
        String hash = sha256Hex(rawToken);

        ScimToken token = ScimToken.builder()
            .tenantId(tenantId)
            .name(req.getName().trim())
            .tokenPrefix(prefix)
            .tokenHash(hash)
            .active(true)
            .expiresAt(req.getExpiresAt())
            .build();

        ScimToken saved = scimTokenRepository.save(token);

        User actor = tenantAccessValidator.getCurrentUser();
        auditLoggingService.logEvent(
            AuditCategory.AUTHENTICATION,
            "SCIM_TOKEN_CREATED",
            actor.getEmail(),
            actor.getRole().name(),
            actor.getId(),
            tenantId,
            "ScimToken",
            String.valueOf(saved.getId()),
            AuditStatus.SUCCESS,
            Map.of("tokenName", saved.getName(), "prefix", prefix),
            null,
            null
        );

        return ScimTokenCreatedResponse.builder()
            .id(saved.getId())
            .tenantId(saved.getTenantId())
            .name(saved.getName())
            .tokenPrefix(saved.getTokenPrefix())
            .rawToken(rawToken)
            .active(saved.isActive())
            .createdAt(saved.getCreatedAt())
            .expiresAt(saved.getExpiresAt())
            .build();
    }

    @Transactional(readOnly = true)
    public List<ScimTokenResponse> listTokens(Long tenantId) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        return scimTokenRepository.findByTenantId(tenantId).stream()
            .map(t -> ScimTokenResponse.builder()
                .id(t.getId())
                .tenantId(t.getTenantId())
                .name(t.getName())
                .tokenPrefix(t.getTokenPrefix())
                .active(t.isActive())
                .createdAt(t.getCreatedAt())
                .expiresAt(t.getExpiresAt())
                .lastUsedAt(t.getLastUsedAt())
                .build())
            .collect(Collectors.toList());
    }

    @Transactional
    public void revokeToken(Long tenantId, Long tokenId) {
        tenantAccessValidator.verifyPermission(tenantId, "iam:manage");
        ScimToken token = scimTokenRepository.findByIdAndTenantId(tokenId, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("SCIM token not found: " + tokenId));

        token.setActive(false);
        scimTokenRepository.save(token);

        User actor = tenantAccessValidator.getCurrentUser();
        auditLoggingService.logEvent(
            AuditCategory.AUTHENTICATION,
            "SCIM_TOKEN_REVOKED",
            actor.getEmail(),
            actor.getRole().name(),
            actor.getId(),
            tenantId,
            "ScimToken",
            String.valueOf(token.getId()),
            AuditStatus.SUCCESS,
            Map.of("tokenName", token.getName()),
            null,
            null
        );
    }

    // ==========================================
    // SCIM 2.0 Inbound Authentication & Endpoints
    // ==========================================

    @Transactional
    public Tenant authenticateScimRequest(String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            throw new AccessDeniedException("Missing or invalid SCIM Bearer token header");
        }

        String rawToken = authHeader.substring(7).trim();
        String hash = sha256Hex(rawToken);

        ScimToken token = scimTokenRepository.findByTokenHashAndActiveTrue(hash)
            .orElseThrow(() -> new AccessDeniedException("Invalid or revoked SCIM token"));

        if (token.getExpiresAt() != null && token.getExpiresAt().isBefore(Instant.now())) {
            token.setActive(false);
            scimTokenRepository.save(token);
            throw new AccessDeniedException("SCIM token has expired");
        }

        token.setLastUsedAt(Instant.now());
        scimTokenRepository.save(token);

        return tenantRepository.findById(token.getTenantId())
            .orElseThrow(() -> new ResourceNotFoundException("Tenant not found for SCIM token"));
    }

    @Transactional(readOnly = true)
    public ScimListResponse<ScimUserResponse> getUsers(Tenant tenant, int startIndex, int count, String filter) {
        List<TenantMembership> memberships = membershipRepository.findByTenant(tenant);
        List<ScimUserResponse> users = memberships.stream()
            .map(this::mapToScimUserResponse)
            .collect(Collectors.toList());

        return ScimListResponse.<ScimUserResponse>builder()
            .totalResults(users.size())
            .startIndex(startIndex > 0 ? startIndex : 1)
            .itemsPerPage(count > 0 ? Math.min(count, users.size()) : users.size())
            .resources(users)
            .build();
    }

    @Transactional(readOnly = true)
    public ScimUserResponse getUser(Tenant tenant, Long userId) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("SCIM User not found: " + userId));

        TenantMembership membership = membershipRepository.findByUserAndTenant(user, tenant)
            .orElseThrow(() -> new ResourceNotFoundException("SCIM User not found in tenant: " + userId));

        return mapToScimUserResponse(membership);
    }

    @Transactional
    public ScimUserResponse createUser(Tenant tenant, ScimUserRequest req) {
        String email = extractEmail(req);
        if (email == null || email.isBlank()) {
            throw new BadRequestException("SCIM User must have a valid userName or email");
        }

        String fullName = "SCIM User";
        if (req.getName() != null) {
            if (req.getName().getFormatted() != null && !req.getName().getFormatted().isBlank()) {
                fullName = req.getName().getFormatted();
            } else if (req.getName().getGivenName() != null || req.getName().getFamilyName() != null) {
                String first = req.getName().getGivenName() != null ? req.getName().getGivenName() : "";
                String last = req.getName().getFamilyName() != null ? req.getName().getFamilyName() : "";
                fullName = (first + " " + last).trim();
            }
        } else if (email.contains("@")) {
            fullName = email.substring(0, email.indexOf("@"));
        }

        final String userFullName = fullName;
        User user = userRepository.findByEmail(email).orElseGet(() -> {
            User newUser = User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(UUID.randomUUID().toString()))
                .fullName(userFullName)
                .role(Role.CUSTOMER)
                .build();
            return userRepository.save(newUser);
        });

        TenantMembership membership = membershipRepository.findByUserAndTenant(user, tenant)
            .orElseGet(() -> TenantMembership.builder()
                .user(user)
                .tenant(tenant)
                .membershipRole(MembershipRole.MEMBER)
                .active(true)
                .build());

        membership.setActive(req.isActive());

        // Check if group/role assigned
        if (req.getGroups() != null && !req.getGroups().isEmpty()) {
            String groupName = req.getGroups().get(0).getDisplay();
            if (groupName != null) {
                customRoleRepository.findByTenantIdAndName(tenant.getId(), groupName)
                    .ifPresent(membership::setCustomRole);
            }
        }

        TenantMembership savedMembership = membershipRepository.save(membership);

        auditLoggingService.logEvent(
            AuditCategory.AUTHENTICATION,
            "SCIM_USER_PROVISIONED",
            "SCIM_AGENT",
            "SCIM",
            user.getId(),
            tenant.getId(),
            "TenantMembership",
            String.valueOf(savedMembership.getId()),
            AuditStatus.SUCCESS,
            Map.of("email", email, "active", savedMembership.isActive()),
            null,
            null
        );

        return mapToScimUserResponse(savedMembership);
    }

    @Transactional
    public ScimUserResponse updateUser(Tenant tenant, Long userId, ScimUserRequest req) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("SCIM User not found: " + userId));

        TenantMembership membership = membershipRepository.findByUserAndTenant(user, tenant)
            .orElseThrow(() -> new ResourceNotFoundException("SCIM User not found in tenant: " + userId));

        membership.setActive(req.isActive());
        if (req.getName() != null) {
            if (req.getName().getFormatted() != null && !req.getName().getFormatted().isBlank()) {
                user.setFullName(req.getName().getFormatted());
            } else if (req.getName().getGivenName() != null || req.getName().getFamilyName() != null) {
                String first = req.getName().getGivenName() != null ? req.getName().getGivenName() : "";
                String last = req.getName().getFamilyName() != null ? req.getName().getFamilyName() : "";
                user.setFullName((first + " " + last).trim());
            }
            userRepository.save(user);
        }

        TenantMembership saved = membershipRepository.save(membership);

        auditLoggingService.logEvent(
            AuditCategory.AUTHENTICATION,
            "SCIM_USER_UPDATED",
            "SCIM_AGENT",
            "SCIM",
            user.getId(),
            tenant.getId(),
            "TenantMembership",
            String.valueOf(saved.getId()),
            AuditStatus.SUCCESS,
            Map.of("email", user.getEmail(), "active", saved.isActive()),
            null,
            null
        );

        return mapToScimUserResponse(saved);
    }

    @Transactional
    public ScimUserResponse patchUser(Tenant tenant, Long userId, ScimPatchRequest patchRequest) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("SCIM User not found: " + userId));

        TenantMembership membership = membershipRepository.findByUserAndTenant(user, tenant)
            .orElseThrow(() -> new ResourceNotFoundException("SCIM User not found in tenant: " + userId));

        if (patchRequest.getOperations() != null) {
            for (ScimPatchRequest.Operation op : patchRequest.getOperations()) {
                if ("replace".equalsIgnoreCase(op.getOp()) || "add".equalsIgnoreCase(op.getOp())) {
                    if ("active".equalsIgnoreCase(op.getPath())) {
                        boolean active = Boolean.parseBoolean(String.valueOf(op.getValue()));
                        membership.setActive(active);
                    } else if (op.getValue() instanceof Map<?, ?> map) {
                        if (map.containsKey("active")) {
                            boolean active = Boolean.parseBoolean(String.valueOf(map.get("active")));
                            membership.setActive(active);
                        }
                    }
                }
            }
        }

        TenantMembership saved = membershipRepository.save(membership);

        auditLoggingService.logEvent(
            AuditCategory.AUTHENTICATION,
            "SCIM_USER_PATCHED",
            "SCIM_AGENT",
            "SCIM",
            user.getId(),
            tenant.getId(),
            "TenantMembership",
            String.valueOf(saved.getId()),
            AuditStatus.SUCCESS,
            Map.of("email", user.getEmail(), "active", saved.isActive()),
            null,
            null
        );

        return mapToScimUserResponse(saved);
    }

    @Transactional
    public void deprovisionUser(Tenant tenant, Long userId) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("SCIM User not found: " + userId));

        TenantMembership membership = membershipRepository.findByUserAndTenant(user, tenant)
            .orElseThrow(() -> new ResourceNotFoundException("SCIM User not found in tenant: " + userId));

        membership.setActive(false);
        membershipRepository.save(membership);

        auditLoggingService.logEvent(
            AuditCategory.AUTHENTICATION,
            "SCIM_USER_DEPROVISIONED",
            "SCIM_AGENT",
            "SCIM",
            user.getId(),
            tenant.getId(),
            "TenantMembership",
            String.valueOf(membership.getId()),
            AuditStatus.SUCCESS,
            Map.of("email", user.getEmail(), "active", false),
            null,
            null
        );
    }

    @Transactional(readOnly = true)
    public ScimListResponse<ScimGroupResponse> getGroups(Tenant tenant) {
        List<CustomRole> roles = customRoleRepository.findByTenantId(tenant.getId());
        List<ScimGroupResponse> groups = roles.stream()
            .map(r -> ScimGroupResponse.builder()
                .id(r.getId().toString())
                .displayName(r.getName())
                .members(Collections.emptyList())
                .meta(ScimGroupResponse.Meta.builder()
                    .resourceType("Group")
                    .created(r.getCreatedAt() != null ? r.getCreatedAt().toString() : Instant.now().toString())
                    .location("/scim/v2/Groups/" + r.getId())
                    .build())
                .build())
            .collect(Collectors.toList());

        return ScimListResponse.<ScimGroupResponse>builder()
            .totalResults(groups.size())
            .startIndex(1)
            .itemsPerPage(groups.size())
            .resources(groups)
            .build();
    }

    private ScimUserResponse mapToScimUserResponse(TenantMembership membership) {
        User u = membership.getUser();
        String nameStr = u.getFullName() != null ? u.getFullName() : u.getEmail();
        String[] parts = nameStr.split(" ", 2);
        String givenName = parts[0];
        String familyName = parts.length > 1 ? parts[1] : "";

        return ScimUserResponse.builder()
            .id(u.getId().toString())
            .userName(u.getEmail())
            .active(membership.isActive())
            .name(ScimUserResponse.Name.builder()
                .givenName(givenName)
                .familyName(familyName)
                .formatted(nameStr)
                .build())
            .emails(Collections.singletonList(ScimUserResponse.Email.builder()
                .value(u.getEmail())
                .type("work")
                .primary(true)
                .build()))
            .meta(ScimUserResponse.Meta.builder()
                .resourceType("User")
                .created(membership.getCreatedAt() != null ? membership.getCreatedAt().toString() : Instant.now().toString())
                .location("/scim/v2/Users/" + u.getId())
                .build())
            .build();
    }

    private String extractEmail(ScimUserRequest req) {
        if (req.getUserName() != null && req.getUserName().contains("@")) {
            return req.getUserName().trim().toLowerCase();
        }
        if (req.getEmails() != null && !req.getEmails().isEmpty()) {
            return req.getEmails().get(0).getValue().trim().toLowerCase();
        }
        return req.getUserName();
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }
}
