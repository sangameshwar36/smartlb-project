package com.smartlb.smartlb_ai.service.federation;

import com.smartlb.smartlb_ai.dto.federation.ClusterPeer;
import com.smartlb.smartlb_ai.dto.federation.ClusterPeerStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * In-memory registry and health tracker for federated active-active cluster peers.
 */
@Component
@Slf4j
public class ClusterPeerRegistry {

    private final Map<String, ClusterPeer> peers = new ConcurrentHashMap<>();

    public ClusterPeerRegistry() {
        bootstrapDefaultPeers();
    }

    private void bootstrapDefaultPeers() {
        registerPeer(ClusterPeer.builder()
            .clusterId("us-east-1")
            .regionName("US East (N. Virginia)")
            .endpointUrl("https://us-east-1.federation.smartlb.ai")
            .status(ClusterPeerStatus.HEALTHY)
            .activeTrafficSharePercent(33.34)
            .replicationLagMs(18)
            .lastHeartbeat(Instant.now())
            .vectorClock(Map.of("us-east-1", 100L))
            .build());

        registerPeer(ClusterPeer.builder()
            .clusterId("eu-central-1")
            .regionName("Europe (Frankfurt)")
            .endpointUrl("https://eu-central-1.federation.smartlb.ai")
            .status(ClusterPeerStatus.HEALTHY)
            .activeTrafficSharePercent(33.33)
            .replicationLagMs(42)
            .lastHeartbeat(Instant.now())
            .vectorClock(Map.of("eu-central-1", 95L))
            .build());

        registerPeer(ClusterPeer.builder()
            .clusterId("ap-south-1")
            .regionName("Asia Pacific (Mumbai)")
            .endpointUrl("https://ap-south-1.federation.smartlb.ai")
            .status(ClusterPeerStatus.HEALTHY)
            .activeTrafficSharePercent(33.33)
            .replicationLagMs(65)
            .lastHeartbeat(Instant.now())
            .vectorClock(Map.of("ap-south-1", 88L))
            .build());
    }

    public void registerPeer(ClusterPeer peer) {
        if (peer != null && peer.getClusterId() != null) {
            peers.put(peer.getClusterId(), peer);
        }
    }

    public Optional<ClusterPeer> getPeer(String clusterId) {
        return Optional.ofNullable(peers.get(clusterId));
    }

    public List<ClusterPeer> getAllPeers() {
        return new ArrayList<>(peers.values());
    }

    public void updatePeerHeartbeat(String clusterId, long replicationLagMs, Map<String, Long> vectorClock) {
        ClusterPeer peer = peers.get(clusterId);
        if (peer != null) {
            peer.setLastHeartbeat(Instant.now());
            peer.setReplicationLagMs(replicationLagMs);
            if (peer.getStatus() == ClusterPeerStatus.UNREACHABLE) {
                peer.setStatus(ClusterPeerStatus.HEALTHY);
            }
            if (vectorClock != null) {
                peer.setVectorClock(new HashMap<>(vectorClock));
            }
        }
    }

    public void setPeerStatus(String clusterId, ClusterPeerStatus status) {
        ClusterPeer peer = peers.get(clusterId);
        if (peer != null) {
            peer.setStatus(status);
        }
    }

    /**
     * Rebalances traffic shares across active, healthy cluster peers.
     */
    public synchronized Map<String, Double> rebalanceTraffic() {
        List<ClusterPeer> activePeers = peers.values().stream()
            .filter(p -> p.getStatus() == ClusterPeerStatus.HEALTHY || p.getStatus() == ClusterPeerStatus.DEGRADED)
            .collect(Collectors.toList());

        if (activePeers.isEmpty()) {
            return Collections.emptyMap();
        }

        double sharePerPeer = Math.round((100.0 / activePeers.size()) * 100.0) / 100.0;
        double accumulated = 0.0;

        for (int i = 0; i < activePeers.size(); i++) {
            ClusterPeer p = activePeers.get(i);
            if (i == activePeers.size() - 1) {
                double remaining = Math.round((100.0 - accumulated) * 100.0) / 100.0;
                p.setActiveTrafficSharePercent(remaining);
            } else {
                p.setActiveTrafficSharePercent(sharePerPeer);
                accumulated += sharePerPeer;
            }
        }

        // Set evacuated or unreachable peers to 0% traffic share
        peers.values().stream()
            .filter(p -> p.getStatus() == ClusterPeerStatus.EVACUATED || p.getStatus() == ClusterPeerStatus.UNREACHABLE)
            .forEach(p -> p.setActiveTrafficSharePercent(0.0));

        Map<String, Double> allocation = new HashMap<>();
        peers.values().forEach(p -> allocation.put(p.getClusterId(), p.getActiveTrafficSharePercent()));
        return allocation;
    }

    /**
     * Drains traffic completely from a degraded/evacuated cluster and shifts its share to healthy peers.
     */
    public synchronized Map<String, Double> evacuateCluster(String clusterId) {
        ClusterPeer target = peers.get(clusterId);
        if (target != null) {
            target.setStatus(ClusterPeerStatus.EVACUATED);
            target.setActiveTrafficSharePercent(0.0);
        }
        return rebalanceTraffic();
    }
}
