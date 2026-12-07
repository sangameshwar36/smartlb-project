package com.smartlb.smartlb_ai.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.env.Environment;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("ProductionSecurityValidator Unit Tests")
class ProductionSecurityValidatorTest {

    @Mock
    private Environment environment;

    private static final String STRONG_KEY_1 = "YWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWE=";
    private static final String STRONG_KEY_2 = "YmJiYmJiYmJiYmJiYmJiYmJiYmJiYmJiYmJiYmJiYmI=";

    @Test
    @DisplayName("Non-production profile passes validation regardless of secrets")
    void testNonProductionProfileSkipsValidation() {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"dev"});

        ProductionSecurityValidator validator = new ProductionSecurityValidator(environment);
        ReflectionTestUtils.setField(validator, "jwtSecret", "short");
        ReflectionTestUtils.setField(validator, "dbPassword", "");

        assertThatCode(validator::validateProductionConfiguration).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Production profile with valid custom secrets passes validation")
    void testProductionProfileWithValidSecrets() {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"prod"});

        ProductionSecurityValidator validator = new ProductionSecurityValidator(environment);
        ReflectionTestUtils.setField(validator, "jwtSecret", STRONG_KEY_1);
        ReflectionTestUtils.setField(validator, "dbPassword", "super-secret-db-pwd-12345");
        ReflectionTestUtils.setField(validator, "strictValidation", true);

        assertThatCode(validator::validateProductionConfiguration).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Production profile with valid rotation keys passes validation")
    void testProductionProfileWithValidRotationKeys() {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"prod"});

        ProductionSecurityValidator validator = new ProductionSecurityValidator(environment);
        ReflectionTestUtils.setField(validator, "jwtSecret", STRONG_KEY_1);
        ReflectionTestUtils.setField(validator, "previousJwtSecret", STRONG_KEY_2);
        ReflectionTestUtils.setField(validator, "dbPassword", "super-secret-db-pwd-12345");
        ReflectionTestUtils.setField(validator, "strictValidation", true);

        assertThatCode(validator::validateProductionConfiguration).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Production profile rejects default development secret when strictValidation is true")
    void testProductionProfileRejectsDevSecret() {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"prod"});

        ProductionSecurityValidator validator = new ProductionSecurityValidator(environment);
        ReflectionTestUtils.setField(validator, "jwtSecret", ProductionSecurityValidator.DEFAULT_DEV_JWT_SECRET);
        ReflectionTestUtils.setField(validator, "dbPassword", "prod-db-password");
        ReflectionTestUtils.setField(validator, "strictValidation", true);

        assertThatThrownBy(validator::validateProductionConfiguration)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("CRITICAL SECURITY ALERT");
    }

    @Test
    @DisplayName("Production profile rejects missing database password")
    void testProductionProfileRejectsMissingDbPassword() {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"prod"});

        ProductionSecurityValidator validator = new ProductionSecurityValidator(environment);
        ReflectionTestUtils.setField(validator, "jwtSecret", STRONG_KEY_1);
        ReflectionTestUtils.setField(validator, "dbPassword", "   ");
        ReflectionTestUtils.setField(validator, "strictValidation", true);

        assertThatThrownBy(validator::validateProductionConfiguration)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("CRITICAL DATABASE CONFIGURATION ERROR");
    }

    @Test
    @DisplayName("Production profile rejects weak previous rotation secret")
    void testProductionProfileRejectsWeakPreviousSecret() {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"prod"});

        ProductionSecurityValidator validator = new ProductionSecurityValidator(environment);
        ReflectionTestUtils.setField(validator, "jwtSecret", STRONG_KEY_1);
        ReflectionTestUtils.setField(validator, "previousJwtSecret", "too-short");
        ReflectionTestUtils.setField(validator, "dbPassword", "prod-db-pwd");
        ReflectionTestUtils.setField(validator, "strictValidation", true);

        assertThatThrownBy(validator::validateProductionConfiguration)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("JWT_PREVIOUS_SECRET");
    }

    @Test
    @DisplayName("Production profile rejects missing Stripe webhook secret when Stripe billing is enabled")
    void testProductionProfileRejectsMissingStripeWebhookSecret() {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"prod"});

        ProductionSecurityValidator validator = new ProductionSecurityValidator(environment);
        ReflectionTestUtils.setField(validator, "jwtSecret", STRONG_KEY_1);
        ReflectionTestUtils.setField(validator, "dbPassword", "prod-db-pwd");
        ReflectionTestUtils.setField(validator, "billingEnabled", true);
        ReflectionTestUtils.setField(validator, "paymentProvider", "STRIPE");
        ReflectionTestUtils.setField(validator, "stripeWebhookSecret", "");

        assertThatThrownBy(validator::validateProductionConfiguration)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("CRITICAL BILLING CONFIGURATION ERROR: Stripe webhook secret is missing");
    }

    @Test
    @DisplayName("Production profile rejects missing Razorpay key secret when Razorpay billing is enabled")
    void testProductionProfileRejectsMissingRazorpayKeySecret() {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"prod"});

        ProductionSecurityValidator validator = new ProductionSecurityValidator(environment);
        ReflectionTestUtils.setField(validator, "jwtSecret", STRONG_KEY_1);
        ReflectionTestUtils.setField(validator, "dbPassword", "prod-db-pwd");
        ReflectionTestUtils.setField(validator, "billingEnabled", true);
        ReflectionTestUtils.setField(validator, "paymentProvider", "RAZORPAY");
        ReflectionTestUtils.setField(validator, "razorpayKeySecret", "");

        assertThatThrownBy(validator::validateProductionConfiguration)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("CRITICAL BILLING CONFIGURATION ERROR: Razorpay key secret is missing");
    }

    @Test
    @DisplayName("Production profile rejects embedded H2 database URL")
    void testProductionProfileRejectsH2Database() {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"prod"});
        when(environment.getProperty("spring.datasource.url")).thenReturn("jdbc:h2:file:./data/smartlb_local");

        ProductionSecurityValidator validator = new ProductionSecurityValidator(environment);
        ReflectionTestUtils.setField(validator, "jwtSecret", STRONG_KEY_1);
        ReflectionTestUtils.setField(validator, "dbPassword", "prod-db-pwd");

        assertThatThrownBy(validator::validateProductionConfiguration)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Embedded H2 database cannot be used in production profile");
    }
}
