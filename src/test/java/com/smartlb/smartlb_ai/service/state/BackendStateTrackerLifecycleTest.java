package com.smartlb.smartlb_ai.service.state;

import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("BackendStateTracker & RuntimeState Lifecycle Regression Tests")
class BackendStateTrackerLifecycleTest {

    private BackendStateTracker tracker;
    private BackendServer server1;
    private BackendServer server2;

    @BeforeEach
    void setUp() {
        tracker = new BackendStateTracker();
        server1 = BackendServer.builder()
                .id(101L)
                .name("test-node-1")
                .host("10.0.0.1")
                .port(8080)
                .healthStatus(HealthStatus.HEALTHY)
                .enabled(true)
                .build();

        server2 = BackendServer.builder()
                .id(102L)
                .name("test-node-2")
                .host("10.0.0.2")
                .port(8080)
                .healthStatus(HealthStatus.UNKNOWN)
                .enabled(true)
                .build();
    }

    @Test
    @DisplayName("A new backend gets initialized runtime state with default or persisted health")
    void testNewBackendInitialization() {
        assertThat(tracker.contains(101L)).isFalse();

        BackendRuntimeState state1 = tracker.getOrCreate(server1);
        assertThat(state1).isNotNull();
        assertThat(state1.getServerId()).isEqualTo(101L);
        assertThat(state1.getHealthStatus()).isEqualTo(HealthStatus.HEALTHY);
        assertThat(state1.getActiveRequestsCount()).isEqualTo(0);
        assertThat(tracker.contains(101L)).isTrue();

        BackendRuntimeState state2 = tracker.getOrCreate(server2);
        assertThat(state2.getHealthStatus()).isEqualTo(HealthStatus.UNKNOWN);
    }

    @Test
    @DisplayName("Active-request counts increment and decrement correctly")
    void testActiveRequestsIncrementAndDecrement() {
        tracker.getOrCreate(server1);

        tracker.incrementActiveRequests(101L);
        tracker.incrementActiveRequests(101L);
        assertThat(tracker.getActiveRequests(101L)).isEqualTo(2);

        tracker.decrementActiveRequests(101L);
        assertThat(tracker.getActiveRequests(101L)).isEqualTo(1);

        tracker.decrementActiveRequests(101L);
        assertThat(tracker.getActiveRequests(101L)).isEqualTo(0);
    }

    @Test
    @DisplayName("Active-request counts never become negative even on excess decrements")
    void testActiveRequestsNeverNegative() {
        BackendRuntimeState state = tracker.getOrCreate(server1);

        state.decrementActiveRequests();
        state.decrementActiveRequests();
        assertThat(state.getActiveRequestsCount()).isEqualTo(0);

        tracker.decrementActiveRequests(101L);
        assertThat(tracker.getActiveRequests(101L)).isEqualTo(0);
    }

    @Test
    @DisplayName("Concurrent increments and decrements do not corrupt active-request counts")
    void testConcurrentActiveRequests() throws InterruptedException {
        tracker.getOrCreate(server1);
        int threadCount = 20;
        int operationsPerThread = 1000;

        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    for (int j = 0; j < operationsPerThread; j++) {
                        tracker.incrementActiveRequests(101L);
                        tracker.decrementActiveRequests(101L);
                    }
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        boolean completed = doneLatch.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        assertThat(completed).isTrue();
        assertThat(tracker.getActiveRequests(101L)).isEqualTo(0);
    }

    @Test
    @DisplayName("Deleting a backend does not break in-flight requests and cleans up when requests finish")
    void testDeletingBackendWithInFlightRequests() {
        tracker.getOrCreate(server1);

        // 2 requests in flight
        tracker.incrementActiveRequests(101L);
        tracker.incrementActiveRequests(101L);
        assertThat(tracker.getActiveRequests(101L)).isEqualTo(2);

        // Backend is deleted in database & tracker.remove() is called
        tracker.remove(101L);

        // State is still retained while active requests > 0
        assertThat(tracker.contains(101L)).isTrue();

        // First in-flight request finishes
        tracker.decrementActiveRequests(101L);
        assertThat(tracker.contains(101L)).isTrue();
        assertThat(tracker.getActiveRequests(101L)).isEqualTo(1);

        // Second (last) in-flight request finishes
        tracker.decrementActiveRequests(101L);

        // State must now be safely cleaned up and removed from memory!
        assertThat(tracker.contains(101L)).isFalse();
    }

    @Test
    @DisplayName("Deleting a backend with zero active requests is cleaned up immediately")
    void testDeletingBackendWithZeroActiveRequests() {
        tracker.getOrCreate(server1);
        assertThat(tracker.contains(101L)).isTrue();

        tracker.remove(101L);
        assertThat(tracker.contains(101L)).isFalse();
    }

    @Test
    @DisplayName("Decrementing active requests for non-existent or already removed backend is safe and does not throw")
    void testDecrementNonExistentIsSafe() {
        // Should not throw NPE or IllegalStateException
        tracker.decrementActiveRequests(999L);
        tracker.decrementActiveRequests(null);
    }

    @Test
    @DisplayName("Uninitialized backend throws IllegalStateException on getActiveRequests")
    void testUninitializedThrowsOnGetActiveRequests() {
        assertThatThrownBy(() -> tracker.getActiveRequests(999L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Runtime state not initialized");
    }
}
