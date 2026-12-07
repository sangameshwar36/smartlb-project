package com.smartlb.smartlb_ai.service.developer;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;

@Service
@Slf4j
public class WebhookSignatureService {

    private static final String HMAC_SHA256 = "HmacSHA256";

    /**
     * Generate an HMAC-SHA256 signature header for a webhook payload.
     * Format: t={timestamp},v1={hex_signature}
     *
     * @param payload the raw JSON payload
     * @param secret  the webhook subscription HMAC secret
     * @return header string formatted for X-SmartLB-Signature
     */
    public String generateSignatureHeader(String payload, String secret) {
        long timestamp = Instant.now().getEpochSecond();
        String signature = computeHmacSha256(timestamp + "." + payload, secret);
        return "t=" + timestamp + ",v1=" + signature;
    }

    /**
     * Compute raw HMAC-SHA256 hex string.
     */
    public String computeHmacSha256(String data, String secret) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            SecretKeySpec secretKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256);
            mac.init(secretKey);
            byte[] rawHmac = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(rawHmac);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("Failed to calculate HMAC-SHA256 signature", e);
        }
    }

    /**
     * Verify an incoming signature header against the payload and secret.
     * Prevents replay attacks by checking timestamp within tolerance.
     *
     * @param payload the raw JSON payload
     * @param signatureHeader the value of X-SmartLB-Signature (t=...,v1=...)
     * @param secret the webhook secret
     * @param toleranceSeconds allowed timestamp drift (e.g. 300 seconds)
     * @return true if valid and fresh
     */
    public boolean verifySignature(String payload, String signatureHeader, String secret, long toleranceSeconds) {
        if (payload == null || signatureHeader == null || secret == null) {
            return false;
        }

        long timestamp = -1;
        String expectedSignature = null;

        String[] parts = signatureHeader.split(",");
        for (String part : parts) {
            String[] kv = part.split("=", 2);
            if (kv.length == 2) {
                if ("t".equalsIgnoreCase(kv[0].trim())) {
                    try {
                        timestamp = Long.parseLong(kv[1].trim());
                    } catch (NumberFormatException e) {
                        return false;
                    }
                } else if ("v1".equalsIgnoreCase(kv[0].trim())) {
                    expectedSignature = kv[1].trim();
                }
            }
        }

        if (timestamp <= 0 || expectedSignature == null) {
            return false;
        }

        // Check timestamp freshness
        long now = Instant.now().getEpochSecond();
        if (Math.abs(now - timestamp) > toleranceSeconds) {
            log.warn("Webhook signature rejected: timestamp drift exceeds {} seconds", toleranceSeconds);
            return false;
        }

        // Compute actual signature and constant-time compare
        String actualSignature = computeHmacSha256(timestamp + "." + payload, secret);
        return MessageDigest.isEqual(
            actualSignature.getBytes(StandardCharsets.UTF_8),
            expectedSignature.getBytes(StandardCharsets.UTF_8)
        );
    }
}

