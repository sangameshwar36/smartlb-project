package com.smartlb.smartlb_ai.federation.crdt;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

import java.io.Serializable;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Logical Vector Clock for tracking causality and partial order across federated clusters.
 */
@Getter
@ToString
@EqualsAndHashCode
public class VectorClock implements Serializable, Comparable<VectorClock> {

    private final Map<String, Long> versions;

    public VectorClock() {
        this.versions = new ConcurrentHashMap<>();
    }

    public VectorClock(Map<String, Long> initial) {
        this.versions = new ConcurrentHashMap<>(initial);
    }

    public VectorClock copy() {
        return new VectorClock(new HashMap<>(this.versions));
    }

    public synchronized void increment(String clusterId) {
        this.versions.merge(clusterId, 1L, Long::sum);
    }

    public synchronized void set(String clusterId, long version) {
        this.versions.put(clusterId, version);
    }

    public long getVersion(String clusterId) {
        return this.versions.getOrDefault(clusterId, 0L);
    }

    public Map<String, Long> getVersions() {
        return Collections.unmodifiableMap(new HashMap<>(this.versions));
    }

    /**
     * Commutative, associative, and idempotent merge with another VectorClock.
     * Takes the component-wise maximum of all versions.
     */
    public synchronized VectorClock merge(VectorClock other) {
        if (other == null || other.versions == null) {
            return this;
        }
        for (Map.Entry<String, Long> entry : other.versions.entrySet()) {
            this.versions.merge(entry.getKey(), entry.getValue(), Math::max);
        }
        return this;
    }

    public boolean isAfter(VectorClock other) {
        if (other == null) return true;
        boolean atLeastOneGreater = false;
        for (Map.Entry<String, Long> entry : other.versions.entrySet()) {
            if (this.getVersion(entry.getKey()) < entry.getValue()) {
                return false;
            }
        }
        for (Map.Entry<String, Long> entry : this.versions.entrySet()) {
            if (entry.getValue() > other.getVersion(entry.getKey())) {
                atLeastOneGreater = true;
            }
        }
        return atLeastOneGreater;
    }

    public boolean isConcurrentWith(VectorClock other) {
        if (other == null) return false;
        return !this.isAfter(other) && !other.isAfter(this) && !this.equals(other);
    }

    @Override
    public int compareTo(VectorClock o) {
        if (this.equals(o)) return 0;
        if (this.isAfter(o)) return 1;
        if (o.isAfter(this)) return -1;
        return 0; // Concurrent or equal
    }
}
