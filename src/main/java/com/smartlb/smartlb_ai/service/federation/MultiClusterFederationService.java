package com.smartlb.smartlb_ai.service.federation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.dto.federation.*;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.exception.AccessDeniedException;
import com.smartlb.smartlb_ai.exception.BadRequestException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.federation.crdt.LwwElementSet;
import com.smartlb.smartlb_ai.federation.crdt.PNCounter;
import com.smartlb.smartlb_ai.federation.crdt.VectorClock;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Orchestrates Active-Active Multi-Cluster Federation, CRDT State Convergence,
 * HMAC-SHA256 Peer Gossip Synchronization, and Automated Regional Evacuation.
 */
@Service
@Slf4j
public class MultiClusterFederationService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final long MAX_REPLAY_WINDOW_SECONDS = 60;
    private static final String DEFAULT_FEDERATION_SECRET = "fedsec_smartlb_global_mesh_master_key_998877";

    @Getter
    private final String localClusterId;
    @Getter
    private final String localRegionName;
    private final String sharedFederationSecret;

    private final ClusterPeerRegistry peerRegistry;
    private final AuditLoggingService auditLoggingService;
    private final TenantAccessValidator tenantAccessValidator;
    private final ObjectMapper objectMapper;

    // CRDT Local Replicated State
    @Getter
    private final VectorClock localVectorClock;
    private final Map<String, PNCounter> distributedRateLimits = new ConcurrentHashMap<>();
    private final LwwElementSet<String> trippedCircuitBreakers = new LwwElementSet<>();
    private final LwwElementSet<String> ipBanList = new LwwElementSet<>();

    @Autowired
    public MultiClusterFederationService(
        ClusterPeerRegistry peerRegistry,
        @Autowired(required = false) AuditLoggingService auditLoggingService,
        @Autowired(required = false) TenantAccessValidator tenantAccessValidator,
        @Autowired(required = false) SmartLbProperties properties,
        @Autowired(required = false) ObjectMapper objectMapper
    ) {
        this.peerRegistry = peerRegistry;
        this.auditLoggingService = auditLoggingService;
        this.tenantAccessValidator = tenantAccessValidator;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();

        String configuredRegion = (properties != null && properties.getRegion() != null && properties.getRegion().getCurrentRegionId() != null)
            ? properties.getRegion().getCurrentRegionId()
            : "us-east-1";

        this.localClusterId = configuredRegion;
        this.localRegionName = switch (configuredRegion) {
            case "eu-central-1" -> "Europe (Frankfurt)";
            case "ap-south-1" -> "Asia Pacific (Mumbai)";
            default -> "US East (N. Virginia)";
        };
        this.sharedFederationSecret = DEFAULT_FEDERATION_SECRET;
        this.localVectorClock = new VectorClock();
        this.localVectorClock.set(this.localClusterId, 1L);
    }

    /**
     * Authenticates and applies an inbound HMAC-SHA256 signed peer synchronization payload.
     * Performs commutative CRDT state merge and causality vector clock progression.
     */
    public FederationSyncResponse processPeerSync(FederationSyncPayload payload, String signatureHeader) {
        if (payload == null || payload.getSourceClusterId() == null) {
            throw new BadRequestException("Sync payload or source cluster ID is missing");
        }

        // 1. Replay Protection: verify timestamp within +- 60 second window
        long nowSeconds = Instant.now().getEpochSecond();
        if (Math.abs(nowSeconds - payload.getTimestamp()) > MAX_REPLAY_WINDOW_SECONDS) {
            log.warn("Federation sync rejected: timestamp {} outside replay window of {}s", payload.getTimestamp(), MAX_REPLAY_WINDOW_SECONDS);
            throw new BadRequestException("Sync payload timestamp outside replay window");
        }

        // 2. Peer Authentication: verify HMAC-SHA256 signature
        String canonicalPayload = payload.getSourceClusterId() + ":" + payload.getTimestamp();
        if (!verifyHmacSignature(canonicalPayload, signatureHeader, sharedFederationSecret, payload.getTimestamp())) {
            log.warn("Federation sync rejected: invalid HMAC signature for cluster {}", payload.getSourceClusterId());
            throw new BadRequestException("Invalid peer authentication signature");
        }

        // 3. Vector Clock Causality Merge
        if (payload.getVectorClock() != null) {
            VectorClock peerClock = new VectorClock(payload.getVectorClock());
            synchronized (localVectorClock) {
                localVectorClock.merge(peerClock);
                localVectorClock.increment(localClusterId);
            }
        }

        // 4. CRDT State Merge: PNCounter Distributed Rate Limits
        if (payload.getRateLimitPositiveIncrements() != null) {
            for (Map.Entry<String, Map<String, Long>> entry : payload.getRateLimitPositiveIncrements().entrySet()) {
                String key = entry.getKey();
                Map<String, Long> pMap = entry.getValue();
                Map<String, Long> nMap = payload.getRateLimitNegativeDecrements() != null
                    ? payload.getRateLimitNegativeDecrements().getOrDefault(key, Collections.emptyMap())
                    : Collections.emptyMap();

                PNCounter peerCounter = new PNCounter(pMap, nMap);
                distributedRateLimits.compute(key, (k, existing) -> existing == null ? peerCounter : existing.merge(peerCounter));
            }
        }

        // 5. CRDT State Merge: LWW-Element-Set Tripped Circuit Breakers
        if (payload.getTrippedCircuitBreakersAddSet() != null || payload.getTrippedCircuitBreakersRemoveSet() != null) {
            LwwElementSet<String> peerBreakers = new LwwElementSet<>(
                payload.getTrippedCircuitBreakersAddSet(),
                payload.getTrippedCircuitBreakersRemoveSet()
            );
            trippedCircuitBreakers.merge(peerBreakers);
        }

        // 6. CRDT State Merge: LWW-Element-Set IP Ban List
        if (payload.getIpBanListAddSet() != null || payload.getIpBanListRemoveSet() != null) {
            LwwElementSet<String> peerBanList = new LwwElementSet<>(
                payload.getIpBanListAddSet(),
                payload.getIpBanListRemoveSet()
            );
            ipBanList.merge(peerBanList);
        }

        // 7. Update Peer Registry Telemetry
        long replicationLagMs = Math.max(0, (nowSeconds - payload.getTimestamp()) * 1000);
        peerRegistry.updatePeerHeartbeat(payload.getSourceClusterId(), replicationLagMs, payload.getVectorClock());

        Map<String, ClusterPeerStatus> peerStatuses = new HashMap<>();
        peerRegistry.getAllPeers().forEach(p -> peerStatuses.put(p.getClusterId(), p.getStatus()));

        return FederationSyncResponse.builder()
            .acknowledged(true)
            .targetClusterId(localClusterId)
            .processedAt(Instant.now())
            .syncedVectorClock(localVectorClock.getVersions())
            .replicationLagMs(replicationLagMs)
            .clusterStatuses(peerStatuses)
            .build();
    }

    /**
     * Generates a signed sync payload representing the local cluster's current CRDT states.
     */
    public FederationSyncPayload generateSyncPayload() {
        long timestamp = Instant.now().getEpochSecond();
        synchronized (localVectorClock) {
            localVectorClock.increment(localClusterId);
        }

        Map<String, Map<String, Long>> pIncrements = new HashMap<>();
        Map<String, Map<String, Long>> nDecrements = new HashMap<>();
        for (Map.Entry<String, PNCounter> entry : distributedRateLimits.entrySet()) {
            pIncrements.put(entry.getKey(), entry.getValue().getPMap());
            nDecrements.put(entry.getKey(), entry.getValue().getNMap());
        }

        return FederationSyncPayload.builder()
            .sourceClusterId(localClusterId)
            .timestamp(timestamp)
            .vectorClock(localVectorClock.getVersions())
            .rateLimitPositiveIncrements(pIncrements)
            .rateLimitNegativeDecrements(nDecrements)
            .trippedCircuitBreakersAddSet(trippedCircuitBreakers.getAddSet())
            .trippedCircuitBreakersRemoveSet(trippedCircuitBreakers.getRemoveSet())
            .ipBanListAddSet(ipBanList.getAddSet())
            .ipBanListRemoveSet(ipBanList.getRemoveSet())
            .build();
    }

    /**
     * Computes canonical HMAC-SHA256 signature for a payload string.
     */
    public String calculateHmacSignature(String canonicalPayload, String secret, long timestamp) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            SecretKeySpec keySpec = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM);
            mac.init(keySpec);
            String signedMessage = timestamp + "." + canonicalPayload;
            byte[] hash = mac.doFinal(signedMessage.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return "t=" + timestamp + ",v1=" + sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to calculate HMAC signature", e);
        }
    }

    public boolean verifyHmacSignature(String canonicalPayload, String signatureHeader, String secret, long timestamp) {
        if (signatureHeader == null || !signatureHeader.contains("t=") || !signatureHeader.contains("v1=")) {
            return false;
        }
        try {
            String[] parts = signatureHeader.split(",");
            String tPart = "";
            String v1Part = "";
            for (String part : parts) {
                if (part.startsWith("t=")) tPart = part.substring(2);
                if (part.startsWith("v1=")) v1Part = part.substring(3);
            }
            long headerTimestamp = Long.parseLong(tPart);
            if (Math.abs(headerTimestamp - timestamp) > 5) {
                return false;
            }
            String expected = calculateHmacSignature(canonicalPayload, secret, headerTimestamp);
            String[] expectedParts = expected.split(",");
            String expectedV1 = "";
            for (String p : expectedParts) {
                if (p.startsWith("v1=")) expectedV1 = p.substring(3);
            }
            return MessageDigest.isEqual(v1Part.getBytes(StandardCharsets.UTF_8), expectedV1.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            return false;
        }
    }

    // Rate Limiting CRDT Operations
    public void recordRateLimitHit(String key, long delta) {
        distributedRateLimits.computeIfAbsent(key, k -> new PNCounter()).increment(localClusterId, delta);
    }

    public long getRateLimitCount(String key) {
        PNCounter counter = distributedRateLimits.get(key);
        return counter != null ? counter.value() : 0L;
    }

    // Circuit Breaker CRDT Operations
    public void tripCircuitBreaker(String resourceId) {
        trippedCircuitBreakers.add(resourceId, System.currentTimeMillis());
    }

    public void resetCircuitBreaker(String resourceId) {
        trippedCircuitBreakers.remove(resourceId, System.currentTimeMillis());
    }

    public boolean isCircuitBreakerTripped(String resourceId) {
        return trippedCircuitBreakers.contains(resourceId);
    }

    // IP Ban CRDT Operations
    public void banIp(String ip) {
        ipBanList.add(ip, System.currentTimeMillis());
    }

    public void unbanIp(String ip) {
        ipBanList.remove(ip, System.currentTimeMillis());
    }

    public boolean isIpBanned(String ip) {
        return ipBanList.contains(ip);
    }

    /**
     * Drains all traffic from a specified region and reallocates weights among peer clusters.
     * Logs immutable deployment audit trail.
     */
    public synchronized Map<String, Double> evacuateCluster(String clusterId, EvacuationRequest request) {
        log.warn("Initiating cross-region traffic evacuation for cluster {}: {}", clusterId, request.getReason());
        Map<String, Double> newAllocation = peerRegistry.evacuateCluster(clusterId);

        if (auditLoggingService != null) {
            String actorEmail = "system@smartlb.ai";
            String actorRole = "SYSTEM";
            Long actorId = 0L;
            if (tenantAccessValidator != null) {
                try {
                    User user = tenantAccessValidator.getCurrentUser();
                    actorEmail = user.getEmail();
                    actorRole = user.getRole().name();
                    actorId = user.getId();
                } catch (Exception ignored) {}
            }

            auditLoggingService.logEvent(
                AuditCategory.DEPLOYMENT,
                "CLUSTER_EVACUATED",
                actorEmail,
                actorRole,
                actorId,
                1L,
                "ClusterPeer",
                clusterId,
                AuditStatus.SUCCESS,
                Map.of(
                    "evacuatedCluster", clusterId,
                    "reason", request.getReason(),
                    "drainSeconds", request.getDrainSeconds(),
                    "newTrafficAllocation", newAllocation
                ),
                null,
                null
            );
        }

        return newAllocation;
    }

    /**
     * Restores normal traffic allocation across all healthy peer clusters.
     */
    public synchronized Map<String, Double> rebalanceTraffic() {
        log.info("Restoring balanced active-active traffic share across healthy clusters");
        peerRegistry.getAllPeers().stream()
            .filter(p -> p.getStatus() == ClusterPeerStatus.EVACUATED)
            .forEach(p -> p.setStatus(ClusterPeerStatus.HEALTHY));

        Map<String, Double> newAllocation = peerRegistry.rebalanceTraffic();

        if (auditLoggingService != null) {
            auditLoggingService.logEvent(
                AuditCategory.DEPLOYMENT,
                "CLUSTER_TRAFFIC_REBALANCED",
                "system@smartlb.ai",
                "ADMIN",
                0L,
                1L,
                "ClusterPeerRegistry",
                "global-mesh",
                AuditStatus.SUCCESS,
                Map.of("allocation", newAllocation),
                null,
                null
            );
        }

        return newAllocation;
    }

    /**
     * Returns full active-active cluster topology, peer status, replication lag, and CRDT metrics.
     */
    public ClusterTopologyResponse getTopology() {
        List<ClusterPeer> peers = peerRegistry.getAllPeers();
        Map<String, Double> allocation = new HashMap<>();
        peers.forEach(p -> allocation.put(p.getClusterId(), p.getActiveTrafficSharePercent()));

        Map<String, Object> crdtMetrics = new HashMap<>();
        crdtMetrics.put("activeRateLimitTrackers", distributedRateLimits.size());
        crdtMetrics.put("trippedCircuitBreakersCount", trippedCircuitBreakers.elements().size());
        crdtMetrics.put("bannedIpsCount", ipBanList.elements().size());
        crdtMetrics.put("localVectorClockSequence", localVectorClock.getVersion(localClusterId));

        return ClusterTopologyResponse.builder()
            .localClusterId(localClusterId)
            .localRegionName(localRegionName)
            .timestamp(Instant.now())
            .peers(peers)
            .globalTrafficAllocation(allocation)
            .localVectorClock(localVectorClock.getVersions())
            .crdtMetrics(crdtMetrics)
            .build();
    }
}
