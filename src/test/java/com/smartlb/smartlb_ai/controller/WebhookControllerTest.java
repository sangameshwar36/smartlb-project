package com.smartlb.smartlb_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.developer.WebhookDeliveryResponse;
import com.smartlb.smartlb_ai.dto.developer.WebhookSubscriptionCreateResult;
import com.smartlb.smartlb_ai.dto.developer.WebhookSubscriptionRequest;
import com.smartlb.smartlb_ai.dto.developer.WebhookSubscriptionResponse;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.enums.WebhookDeliveryStatus;
import com.smartlb.smartlb_ai.enums.WebhookEventType;
import com.smartlb.smartlb_ai.security.ApiKeyAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.developer.WebhookDispatcherService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = WebhookController.class,
    excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE,
        classes = {
            JwtAuthenticationFilter.class,
            JwtTokenProvider.class,
            JwtAuthenticationEntryPoint.class,
            ApiKeyAuthenticationFilter.class
        }
    )
)
@Import(WebhookControllerTest.TestSecurityConfig.class)
@DisplayName("WebhookController REST API Tests")
class WebhookControllerTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {}

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @MockitoBean private WebhookDispatcherService webhookService;
    @MockitoBean private TenantAccessValidator accessValidator;

    @Test
    @WithMockUser(username = "customer@smartlb.ai", roles = "CUSTOMER")
    @DisplayName("GET /api/v1/tenants/1/webhooks returns subscriptions list")
    void testGetSubscriptions() throws Exception {
        WebhookSubscriptionResponse sub = new WebhookSubscriptionResponse(
            1L, 1L, "https://api.acme.com/webhook", "Incident alerts",
            Set.of(WebhookEventType.BACKEND_FAILED), true, 0, null, Instant.now(), "whsec_123456..."
        );
        when(webhookService.getSubscriptions(1L)).thenReturn(List.of(sub));

        mockMvc.perform(get("/api/v1/tenants/1/webhooks"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].url").value("https://api.acme.com/webhook"))
            .andExpect(jsonPath("$[0].isActive").value(true));
    }

    @Test
    @WithMockUser(username = "customer@smartlb.ai", roles = "CUSTOMER")
    @DisplayName("POST /api/v1/tenants/1/webhooks creates subscription and returns signing secret once")
    void testCreateSubscription() throws Exception {
        User user = User.builder().id(5L).email("customer@smartlb.ai").build();
        when(accessValidator.getCurrentUser()).thenReturn(user);

        WebhookSubscriptionResponse sub = new WebhookSubscriptionResponse(
            2L, 1L, "https://api.acme.com/events", "Scaling alerts",
            Set.of(WebhookEventType.SCALING_STARTED), true, 0, null, Instant.now(), "whsec_abcdef..."
        );
        WebhookSubscriptionCreateResult result = new WebhookSubscriptionCreateResult(sub, "whsec_abcdef1234567890abcdef1234567890");

        when(webhookService.createSubscription(eq(1L), eq("customer@smartlb.ai"), any()))
            .thenReturn(result);

        WebhookSubscriptionRequest req = new WebhookSubscriptionRequest(
            "https://api.acme.com/events",
            "Scaling alerts",
            Set.of(WebhookEventType.SCALING_STARTED)
        );

        mockMvc.perform(post("/api/v1/tenants/1/webhooks")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.rawSecret").value("whsec_abcdef1234567890abcdef1234567890"))
            .andExpect(jsonPath("$.subscription.url").value("https://api.acme.com/events"));
    }

    @Test
    @WithMockUser(username = "customer@smartlb.ai", roles = "CUSTOMER")
    @DisplayName("POST /api/v1/tenants/1/webhooks/1/test sends ping event")
    void testSendTestPing() throws Exception {
        WebhookDeliveryResponse delivery = new WebhookDeliveryResponse(
            100L, 1L, 1L, "evt_test_123", WebhookEventType.BACKEND_HEALTH_CHANGED,
            "{}", WebhookDeliveryStatus.SUCCESS, 200, "{\"received\":true}", 1, Instant.now(), Instant.now()
        );
        when(webhookService.sendTestPing(1L, 1L)).thenReturn(delivery);

        mockMvc.perform(post("/api/v1/tenants/1/webhooks/1/test"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("SUCCESS"))
            .andExpect(jsonPath("$.httpStatusCode").value(200));
    }
}

