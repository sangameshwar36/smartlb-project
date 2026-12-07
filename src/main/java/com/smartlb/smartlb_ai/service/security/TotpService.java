package com.smartlb.smartlb_ai.service.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

/**
 * Standard RFC 6238 Time-Based One-Time Password (TOTP) and RFC 4226 HMAC-Based
 * One-Time Password (HOTP) implementation with Base32 encoding.
 * Compatible with Google Authenticator, Microsoft Authenticator, and 1Password.
 */
@Service
@Slf4j
public class TotpService {

    private static final String HMAC_ALGO = "HmacSHA1";
    private static final int TIME_STEP_SECONDS = 30;
    private static final int DIGITS = 6;
    private static final int MODULUS = 1_000_000;
    private static final String BASE32_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /**
     * Generate a new 160-bit random Base32 TOTP secret.
     */
    public String generateSecret() {
        byte[] buffer = new byte[20]; // 160 bits
        SECURE_RANDOM.nextBytes(buffer);
        return encodeBase32(buffer);
    }

    /**
     * Generate random alphanumeric backup recovery codes.
     */
    public List<String> generateBackupCodes(int count) {
        List<String> codes = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            StringBuilder sb = new StringBuilder();
            for (int j = 0; j < 8; j++) {
                sb.append(BASE32_CHARS.charAt(SECURE_RANDOM.nextInt(BASE32_CHARS.length())));
            }
            codes.add(sb.substring(0, 4) + "-" + sb.substring(4));
        }
        return codes;
    }

    /**
     * Construct standard otpauth:// URL for QR code generation.
     */
    public String getOtpAuthUri(String secretBase32, String accountEmail, String issuer) {
        String cleanIssuer = issuer != null ? issuer.strip() : "SmartLB-AI";
        String encodedAccount = URLEncoder.encode(accountEmail.strip(), StandardCharsets.UTF_8);
        String encodedIssuer = URLEncoder.encode(cleanIssuer, StandardCharsets.UTF_8);

        return String.format(
            "otpauth://totp/%s:%s?secret=%s&issuer=%s&algorithm=SHA1&digits=%d&period=%d",
            encodedIssuer,
            encodedAccount,
            secretBase32.strip(),
            encodedIssuer,
            DIGITS,
            TIME_STEP_SECONDS
        );
    }

    /**
     * Verify a 6-digit TOTP code against the secret within a sliding time window.
     *
     * @param secretBase32 secret key in Base32
     * @param inputCode user-provided code
     * @param windowTolerance number of adjacent 30s steps to tolerate (e.g. 1 allows +/- 30s clock drift)
     * @return true if valid
     */
    public boolean verifyCode(String secretBase32, String inputCode, int windowTolerance) {
        if (secretBase32 == null || inputCode == null || inputCode.strip().length() != DIGITS) {
            return false;
        }

        try {
            byte[] keyBytes = decodeBase32(secretBase32.strip());
            long currentStep = System.currentTimeMillis() / 1000L / TIME_STEP_SECONDS;

            for (int i = -windowTolerance; i <= windowTolerance; i++) {
                String expected = generateOtp(keyBytes, currentStep + i);
                if (expected.equals(inputCode.strip())) {
                    return true;
                }
            }
        } catch (Exception ex) {
            log.warn("Error during TOTP verification: {}", ex.getMessage());
        }
        return false;
    }

    /**
     * Calculate 6-digit OTP for a given time step using RFC 4226 HMAC truncation.
     */
    public String generateOtp(byte[] key, long timeStep) throws GeneralSecurityException {
        ByteBuffer buffer = ByteBuffer.allocate(8);
        buffer.putLong(timeStep);
        byte[] timeBytes = buffer.array();

        Mac mac = Mac.getInstance(HMAC_ALGO);
        mac.init(new SecretKeySpec(key, HMAC_ALGO));
        byte[] hash = mac.doFinal(timeBytes);

        int offset = hash[hash.length - 1] & 0x0F;
        long truncatedHash = ((hash[offset] & 0x7F) << 24)
            | ((hash[offset + 1] & 0xFF) << 16)
            | ((hash[offset + 2] & 0xFF) << 8)
            | (hash[offset + 3] & 0xFF);

        long pinValue = truncatedHash % MODULUS;
        return String.format("%0" + DIGITS + "d", pinValue);
    }

    // ---------- Standard RFC 4648 Base32 Encoding / Decoding ----------

    public static String encodeBase32(byte[] data) {
        StringBuilder result = new StringBuilder();
        int buffer = 0;
        int bitsLeft = 0;

        for (byte b : data) {
            buffer = (buffer << 8) | (b & 0xFF);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                bitsLeft -= 5;
                int index = (buffer >> bitsLeft) & 0x1F;
                result.append(BASE32_CHARS.charAt(index));
            }
        }

        if (bitsLeft > 0) {
            buffer <<= (5 - bitsLeft);
            int index = buffer & 0x1F;
            result.append(BASE32_CHARS.charAt(index));
        }

        return result.toString();
    }

    public static byte[] decodeBase32(String base32) {
        String clean = base32.toUpperCase().replaceAll("[^A-Z2-7]", "");
        int buffer = 0;
        int bitsLeft = 0;
        List<Byte> byteList = new ArrayList<>();

        for (int i = 0; i < clean.length(); i++) {
            char c = clean.charAt(i);
            int val = BASE32_CHARS.indexOf(c);
            if (val < 0) continue;

            buffer = (buffer << 5) | val;
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                bitsLeft -= 8;
                byteList.add((byte) ((buffer >> bitsLeft) & 0xFF));
            }
        }

        byte[] result = new byte[byteList.size()];
        for (int i = 0; i < byteList.size(); i++) {
            result[i] = byteList.get(i);
        }
        return result;
    }
}

