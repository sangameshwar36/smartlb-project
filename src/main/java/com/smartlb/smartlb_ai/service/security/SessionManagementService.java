package com.smartlb.smartlb_ai.service.security;

import com.smartlb.smartlb_ai.dto.security.AuthTokenPairResponse;
import com.smartlb.smartlb_ai.dto.security.UserSessionResponse;
import com.smartlb.smartlb_ai.entity.RefreshToken;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.entity.UserSession;
import com.smartlb.smartlb_ai.enums.SessionStatus;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.RefreshTokenRepository;
import com.smartlb.smartlb_ai.repository.UserRepository;
import com.smartlb.smartlb_ai.repository.UserSessionRepository;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

/**
 * Enterprise session management, short-lived JWT generation, and refresh-token rotation.
 * Stores only cryptographic SHA-256 hashes of refresh tokens to eliminate plaintext database theft risk.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SessionManagementService {

    private final UserSessionRepository sessionRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final UserRepository userRepository;
    private final JwtTokenProvider jwtTokenProvider;

    @Value("${app.jwt.expiration-ms:900000}") // Default 15 minutes for access tokens in Zero-Trust
    private long accessTokenValidityMs;

    private static final Duration REFRESH_TOKEN_VALIDITY = Duration.ofDays(7);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /**
     * Creates an authenticated user session and returns a dual access/refresh token pair.
     */
    @Transactional
    public AuthTokenPairResponse createSession(Long userId, String email, String clientIp, String userAgent, boolean mfaRequired) {
        String sessionUuid = "sess_" + UUID.randomUUID().toString().replace("-", "");
        Instant now = Instant.now();
        Instant expiresAt = now.plus(REFRESH_TOKEN_VALIDITY);

        UserSession session = UserSession.builder()
            .sessionUuid(sessionUuid)
            .userId(userId)
            .userEmail(email)
            .clientIp(clientIp != null ? clientIp : "127.0.0.1")
            .userAgent(userAgent != null ? (userAgent.length() > 500 ? userAgent.substring(0, 500) : userAgent) : "Unknown")
            .deviceInfo(parseDeviceInfo(userAgent))
            .status(SessionStatus.ACTIVE)
            .createdAt(now)
            .lastActivityAt(now)
            .expiresAt(expiresAt)
            .build();

        sessionRepository.save(session);

        // Generate raw refresh token and store SHA-256 hash
        String rawRefreshToken = generateRawToken();
        String tokenHash = hashToken(rawRefreshToken);

        RefreshToken refreshToken = RefreshToken.builder()
            .tokenHash(tokenHash)
            .userId(userId)
            .sessionUuid(sessionUuid)
            .createdAt(now)
            .expiresAt(expiresAt)
            .revoked(false)
            .build();

        refreshTokenRepository.save(refreshToken);

        // Access token
        String accessToken = jwtTokenProvider.generateToken(email);

        return AuthTokenPairResponse.builder()
            .accessToken(accessToken)
            .refreshToken(rawRefreshToken)
            .tokenType("Bearer")
            .expiresInMs(accessTokenValidityMs)
            .sessionUuid(sessionUuid)
            .mfaRequired(mfaRequired)
            .build();
    }

    /**
     * Performs strict refresh token rotation.
     * Prevents replay attacks by invalidating the token family if an already-rotated token is presented.
     */
    @Transactional
    public AuthTokenPairResponse rotateRefreshToken(String rawRefreshToken, String clientIp) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new IllegalArgumentException("Refresh token is required");
        }

        String presentedHash = hashToken(rawRefreshToken.strip());
        RefreshToken token = refreshTokenRepository.findByTokenHash(presentedHash)
            .orElseThrow(() -> new IllegalArgumentException("Invalid refresh token"));

        UserSession session = sessionRepository.findBySessionUuid(token.getSessionUuid())
            .orElseThrow(() -> new IllegalArgumentException("Associated session not found"));

        // Replay detection: if already revoked, compromise detected -> revoke whole session
        if (token.isRevoked() || session.getStatus() != SessionStatus.ACTIVE) {
            log.warn("SECURITY ALERT: Replay detected on refresh token for user {}. Invalidating session {}",
                token.getUserId(), session.getSessionUuid());
            session.setStatus(SessionStatus.REVOKED);
            session.setRevokedAt(Instant.now());
            session.setRevocationReason("Refresh token replay detected");
            sessionRepository.save(session);
            throw new SecurityException("Refresh token replay detected. Session terminated for security.");
        }

        // Check expiration
        if (token.getExpiresAt().isBefore(Instant.now())) {
            session.setStatus(SessionStatus.EXPIRED);
            sessionRepository.save(session);
            throw new IllegalArgumentException("Refresh token has expired. Please log in again.");
        }

        // Generate new token pair
        String newRawRefreshToken = generateRawToken();
        String newTokenHash = hashToken(newRawRefreshToken);

        token.setRevoked(true);
        token.setRevokedAt(Instant.now());
        token.setReplacedByTokenHash(newTokenHash);
        refreshTokenRepository.save(token);

        RefreshToken newToken = RefreshToken.builder()
            .tokenHash(newTokenHash)
            .userId(token.getUserId())
            .sessionUuid(token.getSessionUuid())
            .createdAt(Instant.now())
            .expiresAt(Instant.now().plus(REFRESH_TOKEN_VALIDITY))
            .revoked(false)
            .build();
        refreshTokenRepository.save(newToken);

        // Update session activity
        session.setLastActivityAt(Instant.now());
        if (clientIp != null && !clientIp.isBlank()) {
            session.setClientIp(clientIp);
        }
        sessionRepository.save(session);

        User user = userRepository.findById(token.getUserId())
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        String newAccessToken = jwtTokenProvider.generateToken(user.getEmail());

        return AuthTokenPairResponse.builder()
            .accessToken(newAccessToken)
            .refreshToken(newRawRefreshToken)
            .tokenType("Bearer")
            .expiresInMs(accessTokenValidityMs)
            .sessionUuid(session.getSessionUuid())
            .mfaRequired(false)
            .build();
    }

    /**
     * Terminate an individual session.
     */
    @Transactional
    public void revokeSession(String sessionUuid, String reason) {
        UserSession session = sessionRepository.findBySessionUuid(sessionUuid)
            .orElseThrow(() -> new ResourceNotFoundException("Session not found: " + sessionUuid));

        session.setStatus(SessionStatus.REVOKED);
        session.setRevokedAt(Instant.now());
        session.setRevocationReason(reason != null ? reason : "Explicit revocation");
        sessionRepository.save(session);

        refreshTokenRepository.deleteBySessionUuid(sessionUuid);
    }

    /**
     * Remote logout: Terminate all active sessions for a user across all devices.
     */
    @Transactional
    public void revokeAllUserSessions(Long userId, String reason) {
        List<UserSession> activeSessions = sessionRepository.findByUserIdAndStatus(userId, SessionStatus.ACTIVE);
        Instant now = Instant.now();
        for (UserSession s : activeSessions) {
            s.setStatus(SessionStatus.REVOKED);
            s.setRevokedAt(now);
            s.setRevocationReason(reason != null ? reason : "Revoke all sessions requested");
            sessionRepository.save(s);
        }
        refreshTokenRepository.deleteByUserId(userId);
    }

    @Transactional(readOnly = true)
    public List<UserSessionResponse> getUserSessions(Long userId) {
        return sessionRepository.findByUserId(userId).stream()
            .map(s -> UserSessionResponse.builder()
                .sessionUuid(s.getSessionUuid())
                .userId(s.getUserId())
                .userEmail(s.getUserEmail())
                .clientIp(s.getClientIp())
                .userAgent(s.getUserAgent())
                .deviceInfo(s.getDeviceInfo())
                .status(s.getStatus())
                .createdAt(s.getCreatedAt())
                .lastActivityAt(s.getLastActivityAt())
                .expiresAt(s.getExpiresAt())
                .build())
            .toList();
    }

    // ---------- Crypto Helpers ----------

    private String generateRawToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private String parseDeviceInfo(String userAgent) {
        if (userAgent == null) return "Unknown Device";
        if (userAgent.contains("Postman")) return "Postman Runtime";
        if (userAgent.contains("curl")) return "cURL CLI";
        if (userAgent.contains("Windows")) return "Windows Desktop";
        if (userAgent.contains("Macintosh")) return "macOS Client";
        if (userAgent.contains("Linux")) return "Linux Client";
        if (userAgent.contains("iPhone") || userAgent.contains("iPad")) return "iOS Mobile";
        if (userAgent.contains("Android")) return "Android Mobile";
        return "Web Browser";
    }
}

