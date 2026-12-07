package com.smartlb.smartlb_ai.federation.crdt;

import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.io.Serializable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * State-based LWW-Element-Set (Last-Write-Wins Element Set) CRDT.
 * Guarantees convergent set synchronization for distributed circuit-breaker states,
 * active sessions, and tenant IP ban lists across partitioned clusters.
 *
 * <p>Resolution rule:
 * An element E is in the set if:
 * E is in AddSet and (E is not in RemoveSet OR AddTimestamp(E) >= RemoveTimestamp(E)).
 */
@ToString
@EqualsAndHashCode
public class LwwElementSet<T extends Serializable> implements Serializable {

    // Element -> Timestamp of latest addition
    private final Map<T, Long> addSet;
    // Element -> Timestamp of latest removal
    private final Map<T, Long> removeSet;

    public LwwElementSet() {
        this.addSet = new ConcurrentHashMap<>();
        this.removeSet = new ConcurrentHashMap<>();
    }

    public LwwElementSet(Map<T, Long> addSet, Map<T, Long> removeSet) {
        this.addSet = new ConcurrentHashMap<>(addSet != null ? addSet : Collections.emptyMap());
        this.removeSet = new ConcurrentHashMap<>(removeSet != null ? removeSet : Collections.emptyMap());
    }

    public synchronized void add(T element, long timestamp) {
        if (element == null) return;
        this.addSet.merge(element, timestamp, Math::max);
    }

    public synchronized void remove(T element, long timestamp) {
        if (element == null) return;
        this.removeSet.merge(element, timestamp, Math::max);
    }

    /**
     * Determines whether element is currently present in the set under Last-Write-Wins semantics.
     * In case of exact timestamp tie, addition wins (bias towards safety).
     */
    public boolean contains(T element) {
        if (element == null) return false;
        Long addedAt = addSet.get(element);
        if (addedAt == null) {
            return false;
        }
        Long removedAt = removeSet.get(element);
        if (removedAt == null) {
            return true;
        }
        return addedAt >= removedAt;
    }

    public Set<T> elements() {
        Set<T> result = new HashSet<>();
        for (Map.Entry<T, Long> entry : addSet.entrySet()) {
            T elem = entry.getKey();
            Long addTime = entry.getValue();
            Long removeTime = removeSet.get(elem);
            if (removeTime == null || addTime >= removeTime) {
                result.add(elem);
            }
        }
        return Collections.unmodifiableSet(result);
    }

    public Map<T, Long> getAddSet() {
        return Collections.unmodifiableMap(new HashMap<>(this.addSet));
    }

    public Map<T, Long> getRemoveSet() {
        return Collections.unmodifiableMap(new HashMap<>(this.removeSet));
    }

    /**
     * Commutative, associative, and idempotent state merge.
     */
    public synchronized LwwElementSet<T> merge(LwwElementSet<T> other) {
        if (other == null) {
            return this;
        }
        for (Map.Entry<T, Long> entry : other.addSet.entrySet()) {
            this.addSet.merge(entry.getKey(), entry.getValue(), Math::max);
        }
        for (Map.Entry<T, Long> entry : other.removeSet.entrySet()) {
            this.removeSet.merge(entry.getKey(), entry.getValue(), Math::max);
        }
        return this;
    }
}
