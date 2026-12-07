package com.smartlb.smartlb_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.PageResponse;
import com.smartlb.smartlb_ai.dto.billing.InvoiceResponse;
import com.smartlb.smartlb_ai.dto.billing.QuotaStatusResponse;
import com.smartlb.smartlb_ai.dto.billing.UsageSummaryResponse;
import com.smartlb.smartlb_ai.enums.InvoiceStatus;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.billing.InvoiceService;
import com.smartlb.smartlb_ai.service.billing.QuotaEnforcementService;
import com.smartlb.smartlb_ai.service.billing.UsageMeteringService;
import com.smartlb.smartlb_ai.service.billing.payment.PaymentGatewayService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = TenantBillingController.class,
    excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE,
        classes = {JwtAuthenticationFilter.class, JwtTokenProvider.class, JwtAuthenticationEntryPoint.class}
    )
)
@Import(TenantBillingControllerTest.TestSecurityConfig.class)
@DisplayName("TenantBillingController REST API Tests")
class TenantBillingControllerTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {}

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @MockitoBean private UsageMeteringService usageMeteringService;
    @MockitoBean private QuotaEnforcementService quotaEnforcementService;
    @MockitoBean private InvoiceService invoiceService;
    @MockitoBean private PaymentGatewayService paymentGatewayService;
    @MockitoBean private TenantAccessValidator accessValidator;

    @Test
    @WithMockUser(username = "customer@test.com", roles = "CUSTOMER")
    @DisplayName("GET /api/v1/tenants/{tenantId}/billing/usage returns current usage summary")
    void testGetCurrentUsage() throws Exception {
        Instant now = Instant.now();
        UsageSummaryResponse res = new UsageSummaryResponse(
            1L, now, now.plusSeconds(86400), 5000L, 4950L, 50L,
            1048576L, 10L, 2L, 1L, 2, 4, 2, 4, now
        );

        when(usageMeteringService.getCurrentUsage(1L)).thenReturn(res);

        mockMvc.perform(get("/api/v1/tenants/1/billing/usage"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tenantId").value(1))
            .andExpect(jsonPath("$.totalRequests").value(5000));
    }

    @Test
    @WithMockUser(username = "customer@test.com", roles = "CUSTOMER")
    @DisplayName("GET /api/v1/tenants/{tenantId}/billing/quotas returns quota status")
    void testGetQuotaStatus() throws Exception {
        QuotaStatusResponse res = new QuotaStatusResponse(
            1L, "starter", "Starter", 2, 5, 40.0, false,
            4, 10, 40.0, false, 5000L, 1_000_000L, 0.5, false,
            1048576L, 107374182400L, 0.001, false, false, true, false, false
        );

        when(quotaEnforcementService.getQuotaStatus(1L)).thenReturn(res);

        mockMvc.perform(get("/api/v1/tenants/1/billing/quotas"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.planKey").value("starter"))
            .andExpect(jsonPath("$.websiteLimit").value(5))
            .andExpect(jsonPath("$.websiteLimitExceeded").value(false));
    }

    @Test
    @WithMockUser(username = "customer@test.com", roles = "CUSTOMER")
    @DisplayName("GET /api/v1/tenants/{tenantId}/billing/invoices returns paginated invoices")
    void testGetInvoices() throws Exception {
        Instant now = Instant.now();
        InvoiceResponse invoiceRes = new InvoiceResponse(
            10L, "INV-202611-0001", 1L, 100L, "starter",
            now.minusSeconds(86400 * 30), now,
            new BigDecimal("29.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
            new BigDecimal("29.00"), "USD", InvoiceStatus.PAID,
            now, now.plusSeconds(86400 * 15), now, List.of()
        );

        PageResponse<InvoiceResponse> pageResponse = new PageResponse<>(
            List.of(invoiceRes), 0, 20, 1L, 1, true
        );

        when(invoiceService.getTenantInvoices(eq(1L), any())).thenReturn(pageResponse);

        mockMvc.perform(get("/api/v1/tenants/1/billing/invoices"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].invoiceNumber").value("INV-202611-0001"))
            .andExpect(jsonPath("$.content[0].totalAmount").value(29.00))
            .andExpect(jsonPath("$.content[0].status").value("PAID"));
    }
}
