package com.smartlb.smartlb_ai.federation.crdt;

import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.io.Serializable;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * State-based PN-Counter (Positive-Negative Counter) CRDT.
 * Guarantees eventual consistency and monotonic convergence for distributed rate-limiting
 * and multi-cluster metrics without requiring central locking.
 *
 * <p>Mathematical properties:
 * <ul>
 *   <li>Commutativity: merge(A, B) == merge(B, A)</li>
 *   <li>Associativity: merge(merge(A, B), C) == merge(A, merge(B, C))</li>
 *   <li>Idempotence: merge(A, A) == A</li>
 * </ul>
 */
@ToString
@EqualsAndHashCode
public class PNCounter implements Serializable {

    // ClusterId -> Positive increments
    private final Map<String, Long> pMap;
    // ClusterId -> Negative decrements
    private final Map<String, Long> nMap;

    public PNCounter() {
        this.pMap = new ConcurrentHashMap<>();
        this.nMap = new ConcurrentHashMap<>();
    }

    public PNCounter(Map<String, Long> pMap, Map<String, Long> nMap) {
        this.pMap = new ConcurrentHashMap<>(pMap != null ? pMap : Collections.emptyMap());
        this.nMap = new ConcurrentHashMap<>(nMap != null ? nMap : Collections.emptyMap());
    }

    public PNCounter copy() {
        return new PNCounter(new HashMap<>(this.pMap), new HashMap<>(this.nMap));
    }

    public synchronized void increment(String clusterId, long delta) {
        if (delta <= 0) return;
        this.pMap.merge(clusterId, delta, Long::sum);
    }

    public synchronized void decrement(String clusterId, long delta) {
        if (delta <= 0) return;
        this.nMap.merge(clusterId, delta, Long::sum);
    }

    /**
     * Resolves the current distributed value as sum(P) - sum(N).
     */
    public long value() {
        long pSum = pMap.values().stream().mapToLong(Long::longValue).sum();
        long nSum = nMap.values().stream().mapToLong(Long::longValue).sum();
        return pSum - nSum;
    }

    public Map<String, Long> getPMap() {
        return Collections.unmodifiableMap(new HashMap<>(this.pMap));
    }

    public Map<String, Long> getNMap() {
        return Collections.unmodifiableMap(new HashMap<>(this.nMap));
    }

    /**
     * Commutative, associative, and idempotent state merge.
     * Takes component-wise maximum of increments and decrements for each cluster node.
     */
    public synchronized PNCounter merge(PNCounter other) {
        if (other == null) {
            return this;
        }
        for (Map.Entry<String, Long> entry : other.pMap.entrySet()) {
            this.pMap.merge(entry.getKey(), entry.getValue(), Math::max);
        }
        for (Map.Entry<String, Long> entry : other.nMap.entrySet()) {
            this.nMap.merge(entry.getKey(), entry.getValue(), Math::max);
        }
        return this;
    }
}
