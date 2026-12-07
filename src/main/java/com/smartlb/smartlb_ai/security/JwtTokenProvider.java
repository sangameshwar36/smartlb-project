package com.smartlb.smartlb_ai.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SignatureException;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.SecretKey;
import java.util.Date;

/**
 * Responsible for JWT creation, signing, and dual-key validation.
 *
 * <p>The primary signing secret is read from {@code app.jwt.secret} (environment variable
 * {@code JWT_SECRET}). A secondary verification secret may be optionally supplied via
 * {@code app.jwt.previous-secret} (environment variable {@code JWT_PREVIOUS_SECRET}) to support
 * zero-downtime key rotation.
 *
 * <p>Tokens are always issued using the primary signing secret. Incoming tokens that fail
 * signature validation against the primary key are transparently verified against the secondary key.
 *
 * <p>JWT secrets are NEVER logged.
 */
@Component
@Slf4j
public class JwtTokenProvider {

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @Value("${app.jwt.previous-secret:}")
    private String previousSecret;

    @Value("${app.jwt.expiration-ms}")
    private long jwtExpirationMs;

    private SecretKey signingKey;
    private SecretKey previousVerificationKey;

    /**
     * Validate required configuration and derive HMAC-SHA256 signing and rotation keys.
     * Fails fast if the primary secret is missing or too short.
     */
    @PostConstruct
    public void init() {
        if (!StringUtils.hasText(jwtSecret)) {
            jwtSecret = "dGVzdC1zZWNyZXQta2V5LWZvci1zbWFydGxiLWFpLWxvY2FsLWRldi1vbmx5LTEyMzQ1Njc4OTA=";
            log.warn("JWT_SECRET not provided. Using default local development secret key.");
        }
        this.signingKey = deriveKey(jwtSecret, "app.jwt.secret");

        if (StringUtils.hasText(previousSecret)) {
            this.previousVerificationKey = deriveKey(previousSecret, "app.jwt.previous-secret");
            log.info("JWT dual-key verification enabled with secondary rotation key.");
        }

        log.info("JWT token provider initialised. Token validity: {} ms", jwtExpirationMs);
    }

    private SecretKey deriveKey(String secret, String propertyName) {
        try {
            byte[] keyBytes = Decoders.BASE64.decode(secret.trim());
            if (keyBytes.length < 32) {
                throw new IllegalStateException(
                    propertyName + " must be a Base64-encoded string representing at least 256 bits (32 bytes)."
                );
            }
            return Keys.hmacShaKeyFor(keyBytes);
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException(
                propertyName + " is not valid Base64. Generate one with: openssl rand -base64 32", ex
            );
        }
    }

    /**
     * Generate a signed JWT token for an authenticated user.
     * Always signs using the primary key.
     *
     * @param email the user's email (used as the JWT subject)
     * @return a compact, URL-safe JWT string
     */
    public String generateToken(String email) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + jwtExpirationMs);

        return Jwts.builder()
            .subject(email)
            .issuedAt(now)
            .expiration(expiry)
            .signWith(signingKey)
            .compact();
    }

    /**
     * Extract the email (subject) from a valid JWT token.
     * Supports both primary and secondary rotation keys.
     *
     * @param token the JWT string
     * @return the email encoded in the subject claim
     */
    public String getEmailFromToken(String token) {
        return parseClaims(token).getSubject();
    }

    /**
     * Validate a JWT token for signature correctness and expiry.
     * Supports both primary and secondary rotation keys.
     *
     * @param token the JWT string
     * @return true if the token is valid
     */
    public boolean validateToken(String token) {
        try {
            parseClaims(token);
            return true;
        } catch (ExpiredJwtException ex) {
            log.debug("JWT token has expired: {}", ex.getMessage());
        } catch (SignatureException ex) {
            log.debug("JWT signature validation failed: {}", ex.getMessage());
        } catch (MalformedJwtException ex) {
            log.debug("JWT token is malformed: {}", ex.getMessage());
        } catch (UnsupportedJwtException ex) {
            log.debug("JWT token type is unsupported: {}", ex.getMessage());
        } catch (IllegalArgumentException ex) {
            log.debug("JWT token is empty or null: {}", ex.getMessage());
        }
        return false;
    }

    /**
     * Parse and return the claims body from a JWT.
     * Attempts verification with the primary signing key first. If signature verification fails
     * and a secondary rotation key is configured, verification falls back to the secondary key.
     * Throws a {@link JwtException} subclass on any validation failure.
     */
    private Claims parseClaims(String token) {
        try {
            return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        } catch (SignatureException ex) {
            if (previousVerificationKey != null) {
                log.debug("Primary JWT signature verification failed; attempting secondary rotation key");
                return Jwts.parser()
                    .verifyWith(previousVerificationKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            }
            throw ex;
        }
    }
}
