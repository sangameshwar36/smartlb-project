package com.smartlb.smartlb_ai.service;

import com.smartlb.smartlb_ai.dto.RoutingPolicyResponse;
import com.smartlb.smartlb_ai.dto.UpdateRoutingPolicyRequest;
import com.smartlb.smartlb_ai.dto.UpdateRoutingPolicyStatusRequest;
import com.smartlb.smartlb_ai.entity.RoutingPolicy;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import com.smartlb.smartlb_ai.repository.RoutingPolicyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("RoutingPolicyService Unit Tests")
class RoutingPolicyServiceTest {

    @Mock private RoutingPolicyRepository policyRepository;
    @Mock private TenantAccessValidator accessValidator;

    @InjectMocks
    private RoutingPolicyService policyService;

    private Tenant tenant;
    private Website website;
    private RoutingPolicy policy;

    @BeforeEach
    void setUp() {
        tenant = Tenant.builder().id(10L).name("Acme Corp").slug("acme-corp").build();
        website = Website.builder().id(100L).tenant(tenant).name("App").domain("app.acme.com").status(WebsiteStatus.ACTIVE).build();
        policy = RoutingPolicy.builder()
            .id(300L)
            .website(website)
            .strategy(RoutingStrategy.ROUND_ROBIN)
            .enabled(true)
            .createdAt(Instant.now())
            .updatedAt(Instant.now())
            .build();
    }

    @Test
    @DisplayName("getRoutingPolicy returns active policy")
    void getRoutingPolicy_succeeds() {
        when(accessValidator.verifyAndGetRoutingPolicy(10L, 100L)).thenReturn(policy);

        RoutingPolicyResponse response = policyService.getRoutingPolicy(10L, 100L);

        assertThat(response.id()).isEqualTo(300L);
        assertThat(response.strategy()).isEqualTo(RoutingStrategy.ROUND_ROBIN);
        assertThat(response.enabled()).isTrue();
    }

    @Test
    @DisplayName("createOrUpdatePolicy persists supported strategy")
    void createOrUpdatePolicy_succeeds() {
        when(accessValidator.verifyAndGetWebsite(10L, 100L)).thenReturn(website);
        when(policyRepository.findByWebsite(website)).thenReturn(Optional.of(policy));
        when(policyRepository.save(any(RoutingPolicy.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UpdateRoutingPolicyRequest request = new UpdateRoutingPolicyRequest(RoutingStrategy.LEAST_CONNECTIONS, true);
        RoutingPolicyResponse response = policyService.createOrUpdatePolicy(10L, 100L, request);

        assertThat(response.strategy()).isEqualTo(RoutingStrategy.LEAST_CONNECTIONS);
        assertThat(response.enabled()).isTrue();
    }

    @Test
    @DisplayName("updatePolicyStatus toggles enabled state")
    void updatePolicyStatus_succeeds() {
        when(accessValidator.verifyAndGetRoutingPolicy(10L, 100L)).thenReturn(policy);
        when(policyRepository.save(any(RoutingPolicy.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UpdateRoutingPolicyStatusRequest request = new UpdateRoutingPolicyStatusRequest(false);
        RoutingPolicyResponse response = policyService.updatePolicyStatus(10L, 100L, request);

        assertThat(response.enabled()).isFalse();
    }
}
