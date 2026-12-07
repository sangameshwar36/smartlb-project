package com.smartlb.smartlb_ai.service.federation;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.dto.federation.*;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.exception.BadRequestException;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@DisplayName("Phase 8 — MultiClusterFederationService Unit Tests")
class MultiClusterFederationServiceTest {

    private ClusterPeerRegistry peerRegistry;

    @Mock
    private AuditLoggingService auditLoggingService;

    @Mock
    private TenantAccessValidator tenantAccessValidator;

    private MultiClusterFederationService federationService;

    private final String testSecret = "fedsec_smartlb_global_mesh_master_key_998877";

    @BeforeEach
    void setUp() {
        peerRegistry = new ClusterPeerRegistry();
        SmartLbProperties props = new SmartLbProperties();
        props.getRegion().setCurrentRegionId("us-east-1");

        federationService = new MultiClusterFederationService(
            peerRegistry,
            auditLoggingService,
            tenantAccessValidator,
            props,
            null
        );
    }

    @Test
    @DisplayName("Process peer sync: valid HMAC and timestamp merges CRDT state")
    void testProcessPeerSyncValidHmacAndCrdtConvergence() {
        long timestamp = Instant.now().getEpochSecond();
        String sourceCluster = "eu-central-1";
        String canonicalPayload = sourceCluster + ":" + timestamp;
        String sig = federationService.calculateHmacSignature(canonicalPayload, testSecret, timestamp);

        FederationSyncPayload payload = FederationSyncPayload.builder()
            .sourceClusterId(sourceCluster)
            .timestamp(timestamp)
            .vectorClock(Map.of("eu-central-1", 10L, "us-east-1", 5L))
            .rateLimitPositiveIncrements(Map.of("tenant:1:api", Map.of("eu-central-1", 150L)))
            .rateLimitNegativeDecrements(Map.of("tenant:1:api", Map.of("eu-central-1", 20L)))
            .trippedCircuitBreakersAddSet(Map.of("backend-99", 5000L))
            .ipBanListAddSet(Map.of("203.0.113.42", 5000L))
            .build();

        FederationSyncResponse response = federationService.processPeerSync(payload, sig);

        assertThat(response.isAcknowledged()).isTrue();
        assertThat(response.getTargetClusterId()).isEqualTo("us-east-1");
        assertThat(federationService.getRateLimitCount("tenant:1:api")).isEqualTo(130L);
        assertThat(federationService.isCircuitBreakerTripped("backend-99")).isTrue();
        assertThat(federationService.isIpBanned("203.0.113.42")).isTrue();
    }

    @Test
    @DisplayName("Process peer sync: rejects expired timestamp (replay attack prevention)")
    void testProcessPeerSyncRejectsExpiredTimestamp() {
        long oldTimestamp = Instant.now().minusSeconds(120).getEpochSecond();
        String sourceCluster = "ap-south-1";
        String sig = federationService.calculateHmacSignature(sourceCluster + ":" + oldTimestamp, testSecret, oldTimestamp);

        FederationSyncPayload payload = FederationSyncPayload.builder()
            .sourceClusterId(sourceCluster)
            .timestamp(oldTimestamp)
            .build();

        assertThatThrownBy(() -> federationService.processPeerSync(payload, sig))
            .isInstanceOf(BadRequestException.class)
            .hasMessageContaining("replay window");
    }

    @Test
    @DisplayName("Process peer sync: rejects invalid HMAC signature")
    void testProcessPeerSyncRejectsInvalidHmac() {
        long timestamp = Instant.now().getEpochSecond();
        FederationSyncPayload payload = FederationSyncPayload.builder()
            .sourceClusterId("eu-central-1")
            .timestamp(timestamp)
            .build();

        assertThatThrownBy(() -> federationService.processPeerSync(payload, "t=" + timestamp + ",v1=invalid_hex_signature"))
            .isInstanceOf(BadRequestException.class)
            .hasMessageContaining("Invalid peer authentication signature");
    }

    @Test
    @DisplayName("Evacuate cluster: shifts traffic share to peer clusters and emits audit event")
    void testEvacuateClusterTrafficRebalanceAndAuditLog() {
        EvacuationRequest req = EvacuationRequest.builder()
            .reason("Scheduled emergency datacenter maintenance in Frankfurt")
            .drainSeconds(30)
            .build();

        Map<String, Double> newAllocation = federationService.evacuateCluster("eu-central-1", req);

        // eu-central-1 should now have 0% traffic share, with traffic split between us-east-1 and ap-south-1
        assertThat(newAllocation.get("eu-central-1")).isEqualTo(0.0);
        assertThat(newAllocation.get("us-east-1")).isGreaterThan(40.0);
        assertThat(newAllocation.get("ap-south-1")).isGreaterThan(40.0);

        // Verify audit log recorded
        verify(auditLoggingService).logEvent(
            eq(AuditCategory.DEPLOYMENT),
            eq("CLUSTER_EVACUATED"),
            any(),
            any(),
            any(),
            any(),
            eq("ClusterPeer"),
            eq("eu-central-1"),
            eq(AuditStatus.SUCCESS),
            any(),
            any(),
            any()
        );
    }

    @Test
    @DisplayName("Rebalance traffic: restores equal distribution across all healthy clusters")
    void testRebalanceTrafficRestoresHealthyShares() {
        // First evacuate
        federationService.evacuateCluster("ap-south-1", EvacuationRequest.builder().reason("Testing").build());
        assertThat(peerRegistry.getPeer("ap-south-1").get().getActiveTrafficSharePercent()).isEqualTo(0.0);

        // Now rebalance
        Map<String, Double> rebalanced = federationService.rebalanceTraffic();

        assertThat(rebalanced.get("us-east-1")).isBetween(33.0, 34.0);
        assertThat(rebalanced.get("eu-central-1")).isBetween(33.0, 34.0);
        assertThat(rebalanced.get("ap-south-1")).isBetween(33.0, 34.0);
    }
}
