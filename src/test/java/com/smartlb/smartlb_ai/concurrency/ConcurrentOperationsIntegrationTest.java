package com.smartlb.smartlb_ai.concurrency;

import com.smartlb.smartlb_ai.dto.billing.UsageSummaryResponse;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.enums.TenantStatus;
import com.smartlb.smartlb_ai.repository.DistributedLockRepository;
import com.smartlb.smartlb_ai.repository.TenantRepository;
import com.smartlb.smartlb_ai.service.billing.UsageMeteringService;
import com.smartlb.smartlb_ai.service.region.DistributedCoordinationService;
import com.smartlb.smartlb_ai.service.telemetry.RequestTelemetryEvent;
import com.smartlb.smartlb_ai.service.telemetry.TelemetryCollectorService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Phase 5.15 — Concurrency and Race Condition Integration Tests")
class ConcurrentOperationsIntegrationTest {

    @Autowired
    private TelemetryCollectorService telemetryCollectorService;

    @Autowired
    private DistributedCoordinationService distributedCoordinationService;

    @Autowired
    private DistributedLockRepository distributedLockRepository;

    @Autowired
    private UsageMeteringService usageMeteringService;

    @Autowired
    private TenantRepository tenantRepository;

    @Test
    void testConcurrentTelemetryEventIngestion() throws InterruptedException {
        int threadCount = 40;
        ExecutorService executor = Executors.newFixedThreadPool(10);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);
        AtomicInteger successCounter = new AtomicInteger(0);

        for (int i = 0; i < threadCount; i++) {
            final int idx = i;
            executor.submit(() -> {
                try {
                    startLatch.await();
                    RequestTelemetryEvent event = RequestTelemetryEvent.builder()
                        .tenantId(100L)
                        .websiteId(100L)
                        .backendId(200L + (idx % 3))
                        .httpMethod("GET")
                        .statusCode(200)
                        .latencyMs(15L + (idx % 10))
                        .success(true)
                        .timestamp(Instant.now())
                        .build();

                    telemetryCollectorService.recordRequest(event);
                    successCounter.incrementAndGet();
                } catch (Exception e) {
                    // Log failure
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        boolean completed = doneLatch.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        assertThat(completed).isTrue();
        assertThat(successCounter.get()).isEqualTo(threadCount);
    }

    @Test
    void testConcurrentDistributedLockAcquisitionExclusiveWinner() throws Exception {
        String lockKey = "CONCURRENT_TEST_LOCK_" + UUID.randomUUID();
        int candidateCount = 10;
        ExecutorService executor = Executors.newFixedThreadPool(candidateCount);
        CountDownLatch startLatch = new CountDownLatch(1);

        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < candidateCount; i++) {
            final String workerId = "worker-pod-" + i;
            tasks.add(() -> {
                startLatch.await();
                return distributedCoordinationService.tryAcquireLock(
                    lockKey,
                    workerId,
                    Duration.ofSeconds(30)
                );
            });
        }

        startLatch.countDown();
        List<Future<Boolean>> results = executor.invokeAll(tasks);
        executor.shutdown();

        int acquiredCount = 0;
        for (Future<Boolean> f : results) {
            if (f.get()) {
                acquiredCount++;
            }
        }

        // Exactly 1 worker must acquire exclusive lock; 9 workers must be rejected
        assertThat(acquiredCount).isEqualTo(1);

        // Clean up
        distributedLockRepository.deleteById(lockKey);
    }

    @Test
    void testConcurrentUsageMeteringAggregation() throws Exception {
        Tenant tenant = new Tenant();
        tenant.setName("Concurrent Tenant " + UUID.randomUUID());
        tenant.setSlug("conc-" + UUID.randomUUID().toString().substring(0, 8));
        tenant.setStatus(TenantStatus.ACTIVE);
        tenant = tenantRepository.save(tenant);

        int workers = 20;
        ExecutorService executor = Executors.newFixedThreadPool(5);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(workers);

        final Long tenantId = tenant.getId();
        usageMeteringService.getOrCreateActivePeriodAggregate(tenantId, Instant.now());

        for (int i = 0; i < workers; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    usageMeteringService.recordUsage(tenantId, 10, 9, 1, 1000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        doneLatch.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        UsageSummaryResponse summary = usageMeteringService.getCurrentUsage(tenantId);
        // 20 workers * 10 requests = 200 requests total
        assertThat(summary.totalRequests()).isEqualTo(workers * 10);
        assertThat(summary.successfulRequests()).isEqualTo(workers * 9);
        assertThat(summary.failedRequests()).isEqualTo(workers);
    }
}
