package com.smartlb.smartlb_ai.service.developer;

import com.smartlb.smartlb_ai.dto.developer.ApiKeyCreateRequest;
import com.smartlb.smartlb_ai.dto.developer.ApiKeyCreateResult;
import com.smartlb.smartlb_ai.dto.developer.ApiKeyResponse;
import com.smartlb.smartlb_ai.entity.ApiKey;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.ApiKeyRepository;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;

@Service
@Slf4j
public class ApiKeyService {

    private static final String KEY_PREFIX = "slb_live_";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final ApiKeyRepository apiKeyRepository;
    private final AuditLoggingService auditLoggingService;

    @Autowired
    public ApiKeyService(
        ApiKeyRepository apiKeyRepository,
        @Autowired(required = false) AuditLoggingService auditLoggingService
    ) {
        this.apiKeyRepository = apiKeyRepository;
        this.auditLoggingService = auditLoggingService;
    }

    @Transactional
    public ApiKeyCreateResult createApiKey(Long tenantId, Long userId, String userEmail, ApiKeyCreateRequest req) {
        // Generate 32 bytes of cryptographic randomness
        byte[] randomBytes = new byte[32];
        SECURE_RANDOM.nextBytes(randomBytes);
        String randomHex = HexFormat.of().formatHex(randomBytes);
        String rawKey = KEY_PREFIX + randomHex;

        // Prefix for safe display (e.g. "slb_live_a1b2c3d4...")
        String prefix = rawKey.substring(0, 16) + "...";
        String hash = sha256Hex(rawKey);

        Instant expiresAt = null;
        if (req.expiresInDays() != null && req.expiresInDays() > 0) {
            expiresAt = Instant.now().plus(Duration.ofDays(req.expiresInDays()));
        }

        ApiKey apiKey = ApiKey.builder()
            .tenantId(tenantId)
            .userId(userId)
            .name(req.name())
            .description(req.description())
            .keyPrefix(prefix)
            .keyHash(hash)
            .rateLimitRps(req.rateLimitRps())
            .expiresAt(expiresAt)
            .revoked(false)
            .build();

        apiKey.setScopeSet(req.scopes());

        ApiKey saved = apiKeyRepository.save(apiKey);
        log.info("[API KEY CREATED] id={} tenantId={} prefix={}", saved.getId(), tenantId, saved.getKeyPrefix());

        if (auditLoggingService != null) {
            auditLoggingService.logEvent(
                AuditCategory.SECURITY,
                "API_KEY_CREATED",
                userEmail != null ? userEmail : "SYSTEM",
                "USER",
                userId,
                tenantId,
                "ApiKey",
                String.valueOf(saved.getId()),
                AuditStatus.SUCCESS,
                Map.of("keyName", saved.getName(), "keyPrefix", saved.getKeyPrefix(), "scopes", saved.getScopes()),
                null,
                null
            );
        }

        return new ApiKeyCreateResult(toResponse(saved), rawKey);
    }

    @Transactional
    public Optional<ApiKey> authenticateKey(String rawKey) {
        if (rawKey == null || !rawKey.startsWith(KEY_PREFIX)) {
            return Optional.empty();
        }

        String hash = sha256Hex(rawKey.trim());
        Optional<ApiKey> keyOpt = apiKeyRepository.findByKeyHash(hash);

        if (keyOpt.isEmpty()) {
            return Optional.empty();
        }

        ApiKey key = keyOpt.get();
        if (!key.isValid()) {
            return Optional.empty();
        }

        // Record last used timestamp
        key.setLastUsedAt(Instant.now());
        apiKeyRepository.save(key);

        return Optional.of(key);
    }

    @Transactional
    public ApiKeyResponse revokeKey(Long id, Long tenantId, String userEmail) {
        ApiKey apiKey = apiKeyRepository.findByIdAndTenantId(id, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("API key not found with id: " + id + " for tenant: " + tenantId));

        apiKey.setRevoked(true);
        apiKey.setRevokedAt(Instant.now());
        ApiKey saved = apiKeyRepository.save(apiKey);

        log.info("[API KEY REVOKED] id={} tenantId={}", saved.getId(), tenantId);

        if (auditLoggingService != null) {
            auditLoggingService.logEvent(
                AuditCategory.SECURITY,
                "API_KEY_REVOKED",
                userEmail != null ? userEmail : "SYSTEM",
                "USER",
                null,
                tenantId,
                "ApiKey",
                String.valueOf(saved.getId()),
                AuditStatus.SUCCESS,
                Map.of("keyName", saved.getName(), "keyPrefix", saved.getKeyPrefix()),
                null,
                null
            );
        }

        return toResponse(saved);
    }

    @Transactional
    public ApiKeyCreateResult rotateKey(Long id, Long tenantId, Long userId, String userEmail) {
        ApiKey existing = apiKeyRepository.findByIdAndTenantId(id, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("API key not found with id: " + id + " for tenant: " + tenantId));

        // Revoke the old key
        existing.setRevoked(true);
        existing.setRevokedAt(Instant.now());
        apiKeyRepository.save(existing);

        // Issue new key with same name and scopes
        ApiKeyCreateRequest newReq = new ApiKeyCreateRequest(
            existing.getName() + " (Rotated)",
            existing.getDescription(),
            existing.getScopeSet(),
            existing.getExpiresAt() != null ? 90 : null,
            existing.getRateLimitRps()
        );

        return createApiKey(tenantId, userId, userEmail, newReq);
    }

    public Page<ApiKeyResponse> getTenantKeys(Long tenantId, Pageable pageable) {
        return apiKeyRepository.findByTenantId(tenantId, pageable).map(this::toResponse);
    }

    public ApiKeyResponse getKeyById(Long id, Long tenantId) {
        return apiKeyRepository.findByIdAndTenantId(id, tenantId)
            .map(this::toResponse)
            .orElseThrow(() -> new ResourceNotFoundException("API key not found with id: " + id));
    }

    public ApiKeyResponse toResponse(ApiKey k) {
        return new ApiKeyResponse(
            k.getId(),
            k.getTenantId(),
            k.getName(),
            k.getDescription(),
            k.getKeyPrefix(),
            k.getScopeSet(),
            k.getRateLimitRps(),
            k.getExpiresAt(),
            k.isRevoked(),
            k.getLastUsedAt(),
            k.getCreatedAt()
        );
    }

    public static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }
}

