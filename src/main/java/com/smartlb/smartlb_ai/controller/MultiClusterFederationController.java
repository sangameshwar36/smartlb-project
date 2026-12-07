package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.federation.ClusterTopologyResponse;
import com.smartlb.smartlb_ai.dto.federation.EvacuationRequest;
import com.smartlb.smartlb_ai.dto.federation.FederationSyncPayload;
import com.smartlb.smartlb_ai.dto.federation.FederationSyncResponse;
import com.smartlb.smartlb_ai.service.federation.MultiClusterFederationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * REST API for Multi-Cluster Active-Active Federation, CRDT Gossip Sync,
 * and Administrative Regional Traffic Evacuation.
 */
@RestController
@RequestMapping("/api/v1/federation")
@RequiredArgsConstructor
@Slf4j
public class MultiClusterFederationController {

    private final MultiClusterFederationService federationService;

    /**
     * Cross-Region Gossip & Health Heartbeat Sync Endpoint.
     * Authenticated via peer HMAC-SHA256 signature in X-SmartLB-Signature header.
     */
    @PostMapping("/sync")
    public ResponseEntity<FederationSyncResponse> sync(
        @RequestBody FederationSyncPayload payload,
        @RequestHeader(value = "X-SmartLB-Signature", required = false) String signatureHeader
    ) {
        log.info("Processing inbound federation sync from cluster: {}", payload != null ? payload.getSourceClusterId() : "unknown");
        FederationSyncResponse response = federationService.processPeerSync(payload, signatureHeader);
        return ResponseEntity.ok(response);
    }

    /**
     * Returns the global cluster mesh topology, active traffic shares, and CRDT metrics.
     */
    @GetMapping("/topology")
    public ResponseEntity<ClusterTopologyResponse> getTopology() {
        return ResponseEntity.ok(federationService.getTopology());
    }

    /**
     * Drains traffic from a specific regional cluster and rebalances weights across peer clusters.
     */
    @PostMapping("/clusters/{clusterId}/evacuate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> evacuate(
        @PathVariable String clusterId,
        @Valid @RequestBody EvacuationRequest request
    ) {
        log.warn("ADMIN requested evacuation of cluster {}: {}", clusterId, request.getReason());
        Map<String, Double> newAllocation = federationService.evacuateCluster(clusterId, request);
        return ResponseEntity.ok(Map.of(
            "status", "EVACUATED",
            "clusterId", clusterId,
            "message", "Traffic successfully evacuated from " + clusterId,
            "globalTrafficAllocation", newAllocation
        ));
    }

    /**
     * Restores equal/healthy traffic share across all active peer clusters.
     */
    @PostMapping("/clusters/{clusterId}/rebalance")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> rebalance(@PathVariable String clusterId) {
        log.info("ADMIN requested traffic rebalance across all clusters starting with {}", clusterId);
        Map<String, Double> newAllocation = federationService.rebalanceTraffic();
        return ResponseEntity.ok(Map.of(
            "status", "REBALANCED",
            "message", "Global active-active mesh traffic rebalanced successfully",
            "globalTrafficAllocation", newAllocation
        ));
    }
}
