package com.smartlb.smartlb_ai.config;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Base64;

/**
 * Startup validator to ensure that production environments never launch with
 * hardcoded default development secrets, insecure JWT keys, empty database credentials,
 * or missing payment webhook secrets.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ProductionSecurityValidator {

    public static final String DEFAULT_DEV_JWT_SECRET = "OzHB2bWuPu1slCm2VJEsIq9nHN43wUZXaY6y0H9UElc=";

    private final Environment environment;

    @Value("${app.jwt.secret:}")
    private String jwtSecret;

    @Value("${app.jwt.previous-secret:}")
    private String previousJwtSecret;

    @Value("${spring.datasource.password:}")
    private String dbPassword;

    @Value("${smartlb.security.strict-secret-validation:true}")
    private boolean strictValidation;

    @Value("${smartlb.billing.enabled:false}")
    private boolean billingEnabled;

    @Value("${smartlb.billing.payment-provider:MOCK}")
    private String paymentProvider;

    @Value("${smartlb.billing.stripe-webhook-secret:}")
    private String stripeWebhookSecret;

    @Value("${smartlb.billing.razorpay-key-secret:}")
    private String razorpayKeySecret;

    @PostConstruct
    public void validateProductionConfiguration() {
        boolean isProd = Arrays.asList(environment.getActiveProfiles()).contains("prod");
        if (!isProd) {
            log.info("Non-production profile active. Skipping strict production secret validation.");
            return;
        }

        log.info("Production profile detected. Validating mandatory environment secrets and security boundaries...");

        // 1. Validate Primary JWT Secret
        validateKeySecret("JWT_SECRET", jwtSecret, true);

        // 2. Validate Secondary JWT Secret if present (during key rotation)
        if (previousJwtSecret != null && !previousJwtSecret.isBlank()) {
            validateKeySecret("JWT_PREVIOUS_SECRET", previousJwtSecret, false);
        }

        // 3. Validate Database Password and Reject H2 in Production
        String datasourceUrl = environment.getProperty("spring.datasource.url");
        if (datasourceUrl != null && datasourceUrl.contains("jdbc:h2:")) {
            throw new IllegalStateException(
                "CRITICAL DATABASE CONFIGURATION ERROR: Embedded H2 database cannot be used in production profile."
            );
        }
        if (dbPassword == null || dbPassword.isBlank()) {
            throw new IllegalStateException(
                "CRITICAL DATABASE CONFIGURATION ERROR: Database password is empty in production profile."
            );
        }

        // 4. Validate Billing Webhook Secrets if Billing is enabled with external providers
        if (billingEnabled) {
            if ("STRIPE".equalsIgnoreCase(paymentProvider)) {
                if (stripeWebhookSecret == null || stripeWebhookSecret.isBlank()) {
                    throw new IllegalStateException(
                        "CRITICAL BILLING CONFIGURATION ERROR: Stripe webhook secret is missing in production profile."
                    );
                }
            } else if ("RAZORPAY".equalsIgnoreCase(paymentProvider)) {
                if (razorpayKeySecret == null || razorpayKeySecret.isBlank()) {
                    throw new IllegalStateException(
                        "CRITICAL BILLING CONFIGURATION ERROR: Razorpay key secret is missing in production profile."
                    );
                }
            }
        }

        log.info("Production security and secret validation passed successfully.");
    }

    private void validateKeySecret(String name, String secret, boolean mandatory) {
        if (secret == null || secret.isBlank()) {
            if (mandatory) {
                throw new IllegalStateException(
                    "CRITICAL SECURITY CONFIGURATION ERROR: " + name + " environment variable is missing in production profile."
                );
            }
            return;
        }

        if (DEFAULT_DEV_JWT_SECRET.equals(secret.trim())) {
            String msg = "CRITICAL SECURITY ALERT: The default development JWT signing secret is currently in use for " + name +
                         " under the production profile. Please set a dedicated, unique 256-bit secret.";
            if (strictValidation) {
                log.error(msg);
                throw new IllegalStateException(msg);
            } else {
                log.warn(msg);
            }
        }

        try {
            byte[] decoded = Base64.getDecoder().decode(secret.trim());
            if (decoded.length < 32) {
                throw new IllegalStateException(
                    name + " is insufficiently strong: required at least 256 bits (32 bytes), found " + decoded.length + " bytes."
                );
            }
        } catch (IllegalArgumentException e) {
            if (secret.trim().getBytes().length < 32) {
                throw new IllegalStateException(
                    name + " must be at least 32 characters or a valid Base64-encoded 256-bit key."
                );
            }
        }
    }
}
