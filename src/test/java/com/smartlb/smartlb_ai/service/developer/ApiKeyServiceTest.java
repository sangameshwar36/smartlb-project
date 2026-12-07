package com.smartlb.smartlb_ai.service.developer;

import com.smartlb.smartlb_ai.dto.developer.ApiKeyCreateRequest;
import com.smartlb.smartlb_ai.dto.developer.ApiKeyCreateResult;
import com.smartlb.smartlb_ai.dto.developer.ApiKeyResponse;
import com.smartlb.smartlb_ai.entity.ApiKey;
import com.smartlb.smartlb_ai.enums.ApiKeyScope;
import com.smartlb.smartlb_ai.repository.ApiKeyRepository;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ApiKeyService Unit Tests")
class ApiKeyServiceTest {

    @Mock
    private ApiKeyRepository apiKeyRepository;

    @Mock
    private AuditLoggingService auditLoggingService;

    private ApiKeyService apiKeyService;

    @BeforeEach
    void setUp() {
        apiKeyService = new ApiKeyService(apiKeyRepository, auditLoggingService);
    }

    @Test
    @DisplayName("createApiKey generates slb_live_ raw key, stores SHA-256 hash, and assigns scopes")
    void createApiKey_Success() {
        when(apiKeyRepository.save(any(ApiKey.class))).thenAnswer(i -> {
            ApiKey k = i.getArgument(0);
            k.setId(10L);
            return k;
        });

        ApiKeyCreateRequest req = new ApiKeyCreateRequest(
            "CI/CD Pipeline Key",
            "Key for automated deployments",
            Set.of(ApiKeyScope.WEBSITE_READ, ApiKeyScope.WEBSITE_WRITE),
            30,
            100.0
        );

        ApiKeyCreateResult result = apiKeyService.createApiKey(1L, 5L, "dev@smartlb.ai", req);

        assertThat(result.rawApiKey()).startsWith("slb_live_");
        assertThat(result.apiKey().id()).isEqualTo(10L);
        assertThat(result.apiKey().keyPrefix()).startsWith("slb_live_");
        assertThat(result.apiKey().scopes()).contains(ApiKeyScope.WEBSITE_READ, ApiKeyScope.WEBSITE_WRITE);
        assertThat(result.apiKey().revoked()).isFalse();

        verify(apiKeyRepository).save(argThat(k ->
            k.getKeyHash().length() == 64 &&
            k.hasScope(ApiKeyScope.WEBSITE_READ) &&
            k.hasScope(ApiKeyScope.WEBSITE_WRITE)
        ));
    }

    @Test
    @DisplayName("authenticateKey returns ApiKey when raw key hash matches and key is valid")
    void authenticateKey_ValidKey_ReturnsApiKey() {
        String rawKey = "slb_live_0123456789abcdef0123456789abcdef";
        String hash = ApiKeyService.sha256Hex(rawKey);

        ApiKey key = ApiKey.builder()
            .id(20L)
            .tenantId(2L)
            .userId(10L)
            .name("Production Bot")
            .keyPrefix("slb_live_01234567...")
            .keyHash(hash)
            .scopes("WEBSITE_READ,BACKEND_READ")
            .revoked(false)
            .build();

        when(apiKeyRepository.findByKeyHash(hash)).thenReturn(Optional.of(key));
        when(apiKeyRepository.save(any(ApiKey.class))).thenAnswer(i -> i.getArgument(0));

        Optional<ApiKey> authenticated = apiKeyService.authenticateKey(rawKey);

        assertThat(authenticated).isPresent();
        assertThat(authenticated.get().getId()).isEqualTo(20L);
        assertThat(authenticated.get().getLastUsedAt()).isNotNull();
    }

    @Test
    @DisplayName("authenticateKey rejects revoked or expired API keys")
    void authenticateKey_RevokedOrExpired_ReturnsEmpty() {
        String rawKey = "slb_live_revokedkey0000000000000000000";
        String hash = ApiKeyService.sha256Hex(rawKey);

        ApiKey revokedKey = ApiKey.builder()
            .id(30L)
            .keyHash(hash)
            .revoked(true) // Revoked!
            .build();

        when(apiKeyRepository.findByKeyHash(hash)).thenReturn(Optional.of(revokedKey));

        Optional<ApiKey> result = apiKeyService.authenticateKey(rawKey);
        assertThat(result).isEmpty();

        // Expired key
        String rawExpired = "slb_live_expiredkey0000000000000000000";
        String expiredHash = ApiKeyService.sha256Hex(rawExpired);
        ApiKey expiredKey = ApiKey.builder()
            .id(31L)
            .keyHash(expiredHash)
            .revoked(false)
            .expiresAt(Instant.now().minus(1, ChronoUnit.DAYS)) // Expired!
            .build();

        when(apiKeyRepository.findByKeyHash(expiredHash)).thenReturn(Optional.of(expiredKey));

        Optional<ApiKey> expiredResult = apiKeyService.authenticateKey(rawExpired);
        assertThat(expiredResult).isEmpty();
    }

    @Test
    @DisplayName("revokeKey marks key as revoked with timestamp")
    void revokeKey_Success() {
        ApiKey key = ApiKey.builder()
            .id(40L)
            .tenantId(1L)
            .name("Old Key")
            .keyPrefix("slb_live_old...")
            .revoked(false)
            .build();

        when(apiKeyRepository.findByIdAndTenantId(40L, 1L)).thenReturn(Optional.of(key));
        when(apiKeyRepository.save(any(ApiKey.class))).thenAnswer(i -> i.getArgument(0));

        ApiKeyResponse response = apiKeyService.revokeKey(40L, 1L, "admin@smartlb.ai");

        assertThat(response.revoked()).isTrue();
        assertThat(key.isRevoked()).isTrue();
        assertThat(key.getRevokedAt()).isNotNull();
    }
}
