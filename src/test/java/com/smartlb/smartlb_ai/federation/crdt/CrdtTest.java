package com.smartlb.smartlb_ai.federation.crdt;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Phase 8 — Conflict-Free Replicated Data Types (CRDT) Tests")
class CrdtTest {

    @Test
    @DisplayName("VectorClock: causality tracking and commutative merge")
    void testVectorClockCausalityAndMerge() {
        VectorClock clockA = new VectorClock();
        clockA.increment("us-east-1");
        clockA.increment("us-east-1");

        VectorClock clockB = new VectorClock();
        clockB.increment("us-east-1");
        clockB.increment("eu-central-1");

        assertThat(clockA.isConcurrentWith(clockB)).isTrue();
        assertThat(clockA.isAfter(clockB)).isFalse();

        // Commutative merge: merge(A, B) equals merge(B, A)
        VectorClock mergeAB = clockA.copy().merge(clockB);
        VectorClock mergeBA = clockB.copy().merge(clockA);

        assertThat(mergeAB).isEqualTo(mergeBA);
        assertThat(mergeAB.getVersion("us-east-1")).isEqualTo(2L);
        assertThat(mergeAB.getVersion("eu-central-1")).isEqualTo(1L);

        // Idempotency: merge(A, A) == A
        VectorClock idempotent = mergeAB.copy().merge(mergeAB);
        assertThat(idempotent).isEqualTo(mergeAB);
    }

    @Test
    @DisplayName("PNCounter: increments, decrements, value calculation and idempotent merge")
    void testPnCounterCommutativityAndIdempotency() {
        PNCounter counterUS = new PNCounter();
        counterUS.increment("us-east-1", 100);
        counterUS.decrement("us-east-1", 15);
        assertThat(counterUS.value()).isEqualTo(85);

        PNCounter counterEU = new PNCounter();
        counterEU.increment("eu-central-1", 50);
        counterEU.decrement("eu-central-1", 10);
        assertThat(counterEU.value()).isEqualTo(40);

        // Commutative merge: US merges EU vs EU merges US
        PNCounter merged1 = counterUS.copy().merge(counterEU);
        PNCounter merged2 = counterEU.copy().merge(counterUS);

        assertThat(merged1.value()).isEqualTo(125);
        assertThat(merged2.value()).isEqualTo(125);
        assertThat(merged1).isEqualTo(merged2);

        // Idempotency
        PNCounter mergedIdempotent = merged1.copy().merge(counterUS).merge(counterEU);
        assertThat(mergedIdempotent.value()).isEqualTo(125);
    }

    @Test
    @DisplayName("LwwElementSet: addition, removal, Last-Write-Wins and deterministic merge")
    void testLwwElementSetDeterministicResolution() {
        LwwElementSet<String> setA = new LwwElementSet<>();
        long t1 = 1000L;
        long t2 = 2000L;
        long t3 = 3000L;

        // Node A adds IP at t1
        setA.add("192.0.2.1", t1);
        assertThat(setA.contains("192.0.2.1")).isTrue();

        // Node B removes IP at t2 (t2 > t1)
        LwwElementSet<String> setB = new LwwElementSet<>();
        setB.remove("192.0.2.1", t2);

        // Merging setB into setA should remove the IP because removal timestamp > addition timestamp
        setA.merge(setB);
        assertThat(setA.contains("192.0.2.1")).isFalse();

        // Node C re-adds IP at t3 (t3 > t2)
        LwwElementSet<String> setC = new LwwElementSet<>();
        setC.add("192.0.2.1", t3);

        setA.merge(setC);
        assertThat(setA.contains("192.0.2.1")).isTrue();

        // Exact timestamp tie: addition wins by design
        LwwElementSet<String> tieSet = new LwwElementSet<>();
        tieSet.add("198.51.100.99", 5000L);
        tieSet.remove("198.51.100.99", 5000L);
        assertThat(tieSet.contains("198.51.100.99")).isTrue();
    }
}
