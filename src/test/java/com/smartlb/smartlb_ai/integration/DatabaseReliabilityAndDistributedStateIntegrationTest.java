package com.smartlb.smartlb_ai.integration;

import com.smartlb.smartlb_ai.dto.dr.DatabaseBackupResponse;
import com.smartlb.smartlb_ai.dto.dr.RestoreDrillResponse;
import com.smartlb.smartlb_ai.entity.*;
import com.smartlb.smartlb_ai.enums.*;
import com.smartlb.smartlb_ai.repository.*;
import com.smartlb.smartlb_ai.service.billing.IdempotencyService;
import com.smartlb.smartlb_ai.service.billing.UsageMeteringService;
import com.smartlb.smartlb_ai.service.cache.DistributedCacheService;
import com.smartlb.smartlb_ai.service.dr.BackupRestoreService;
import com.smartlb.smartlb_ai.service.region.DistributedCoordinationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Phase 6.4 — Production Database, Distributed State & Data Reliability Integration Tests.
 * Validates optimistic locking, atomic concurrency, distributed lock mutual exclusion and takeover,
 * multi-tier cache consistency, idempotency deduplication, and backup integrity verification.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Phase 6.4 — Production Database & Distributed Reliability Integration Tests")
class DatabaseReliabilityAndDistributedStateIntegrationTest {

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private SubscriptionPlanRepository planRepository;

    @Autowired
    private TenantSubscriptionRepository subscriptionRepository;

    @Autowired
    private UsageAggregateRepository usageRepository;

    @Autowired
    private UsageMeteringService usageMeteringService;

    @Autowired
    private DistributedCoordinationService distributedCoordinationService;

    @Autowired
    private DistributedCacheService distributedCacheService;

    @Autowired
    private IdempotencyService idempotencyService;

    @Autowired
    private BackupRestoreService backupRestoreService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private Tenant tenant;
    private SubscriptionPlan plan;
    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void setUp() {
        transactionTemplate = new TransactionTemplate(transactionManager);
        String runId = UUID.randomUUID().toString().substring(0, 8);

        tenant = tenantRepository.save(Tenant.builder()
            .name("Reliability Tenant " + runId)
            .slug("rel-tenant-" + runId)
            .status(TenantStatus.ACTIVE)
            .build());

        plan = planRepository.save(SubscriptionPlan.builder()
            .planKey("enterprise-" + runId)
            .name("Enterprise Test Plan " + runId)
            .tier(PlanTier.ENTERPRISE)
            .priceMonthly(new java.math.BigDecimal("99.00"))
            .maxWebsites(10)
            .maxBackendsPerWebsite(20)
            .monthlyRequestQuota(1000000L)
            .isActive(true)
            .build());
    }

    @Test
    @DisplayName("1. Optimistic locking prevents lost updates on concurrent subscription modification")
    void testOptimisticLockingOnTenantSubscription() {
        Instant now = Instant.now();
        TenantSubscription sub = subscriptionRepository.saveAndFlush(TenantSubscription.builder()
            .tenantId(tenant.getId())
            .tenantName(tenant.getName())
            .plan(plan)
            .status(SubscriptionStatus.ACTIVE)
            .currentPeriodStart(now)
            .currentPeriodEnd(now.plus(30, ChronoUnit.DAYS))
            .build());

        assertThat(sub.getVersion()).isNotNull();

        // Pod A loads the subscription
        TenantSubscription podALoad = subscriptionRepository.findById(sub.getId()).orElseThrow();
        // Pod B loads the same subscription concurrently
        TenantSubscription podBLoad = subscriptionRepository.findById(sub.getId()).orElseThrow();

        // Pod A updates and commits successfully (increments version)
        podALoad.setTenantName("Updated by Pod A");
        subscriptionRepository.saveAndFlush(podALoad);

        // Pod B attempts to commit with stale version -> throws OptimisticLockingFailureException
        podBLoad.setTenantName("Conflicting Update by Pod B");
        assertThatThrownBy(() -> subscriptionRepository.saveAndFlush(podBLoad))
            .isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    @DisplayName("2. Atomic SQL increments guarantee consistency under multi-threaded concurrency")
    void testAtomicUsageIncrementsUnderConcurrency() throws InterruptedException {
        // Pre-initialize active billing period aggregate to focus test on concurrent atomic updates
        usageMeteringService.getOrCreateActivePeriodAggregate(tenant.getId(), Instant.now());

        int threadCount = 8;
        int incrementsPerThread = 5;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch latch = new CountDownLatch(threadCount);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    for (int j = 0; j < incrementsPerThread; j++) {
                        usageMeteringService.recordAiPrediction(tenant.getId());
                        usageMeteringService.recordAnomalyDetection(tenant.getId());
                    }
                } finally {
                    latch.countDown();
                }
            });
        }

        boolean completed = latch.await(10, TimeUnit.SECONDS);
        executor.shutdown();
        assertThat(completed).isTrue();

        UsageAggregate aggregate = usageRepository.findCurrentByTenantIdAndTimestamp(tenant.getId(), Instant.now()).orElseThrow();
        long expectedIncrements = (long) threadCount * incrementsPerThread;

        assertThat(aggregate.getAiPredictionRequests()).isEqualTo(expectedIncrements);
        assertThat(aggregate.getAnomalyDetections()).isEqualTo(expectedIncrements);
    }

    @Test
    @DisplayName("3. Distributed lock enforces mutual exclusion and clean lease release")
    void testDistributedLockMutualExclusionAndRelease() {
        String lockKey = "LOCK_MUTEX_TEST_" + UUID.randomUUID().toString().substring(0, 8);
        String podA = "pod-alpha-1";
        String podB = "pod-beta-2";

        // Pod A acquires lock
        boolean acquiredA = distributedCoordinationService.tryAcquireLock(lockKey, podA, Duration.ofSeconds(10));
        assertThat(acquiredA).isTrue();

        // Pod B attempts to acquire same lock -> denied
        boolean acquiredB = distributedCoordinationService.tryAcquireLock(lockKey, podB, Duration.ofSeconds(10));
        assertThat(acquiredB).isFalse();

        // Pod A releases lock
        boolean releasedA = distributedCoordinationService.releaseLock(lockKey, podA);
        assertThat(releasedA).isTrue();

        // Pod B can now acquire lock
        boolean acquiredBAfterRelease = distributedCoordinationService.tryAcquireLock(lockKey, podB, Duration.ofSeconds(10));
        assertThat(acquiredBAfterRelease).isTrue();

        distributedCoordinationService.releaseLock(lockKey, podB);
    }

    @Test
    @DisplayName("4. Expired distributed lock is safely taken over by subsequent instance")
    void testDistributedLockExpirationTakeover() throws InterruptedException {
        String lockKey = "LOCK_EXPIRY_TEST_" + UUID.randomUUID().toString().substring(0, 8);
        String podDead = "pod-dead-instance";
        String podAlive = "pod-new-leader";

        // Dead pod acquired lock with short 100ms lease and crashed
        boolean acquired = distributedCoordinationService.tryAcquireLock(lockKey, podDead, Duration.ofMillis(100));
        assertThat(acquired).isTrue();

        // Wait for lease to expire
        Thread.sleep(150);

        // New leader instance detects expired lease and takes over lock
        boolean takenOver = distributedCoordinationService.tryAcquireLock(lockKey, podAlive, Duration.ofSeconds(5));
        assertThat(takenOver).isTrue();

        distributedCoordinationService.releaseLock(lockKey, podAlive);
    }

    @Test
    @DisplayName("5. Distributed scheduled task execution runs on exactly one instance")
    void testDistributedJobExecutionLeaderOnly() {
        String jobLock = "DAILY_JOB_" + UUID.randomUUID().toString().substring(0, 8);
        AtomicInteger executionCounter = new AtomicInteger(0);

        // Pod 1 runs task
        boolean executedPod1 = distributedCoordinationService.executeRunnableWithLock(
            jobLock, "pod-1", Duration.ofSeconds(5), executionCounter::incrementAndGet
        );

        // Pod 2 attempts task while lock is held (simulated by non-released or overlapping call)
        distributedCoordinationService.tryAcquireLock(jobLock, "pod-holding-lock", Duration.ofSeconds(5));
        boolean executedPod2 = distributedCoordinationService.executeRunnableWithLock(
            jobLock, "pod-2", Duration.ofSeconds(5), executionCounter::incrementAndGet
        );

        assertThat(executedPod1).isTrue();
        assertThat(executedPod2).isFalse();
        assertThat(executionCounter.get()).isEqualTo(1);

        distributedCoordinationService.releaseLock(jobLock, "pod-holding-lock");
    }

    @Test
    @DisplayName("6. Distributed cache hit, miss, and active invalidation lifecycle")
    void testDistributedCacheResolutionAndInvalidation() {
        distributedCacheService.setEnabled(true);
        distributedCacheService.clearAll();
        String testDomain = "cache-test-" + UUID.randomUUID().toString().substring(0, 6) + ".smartlb.ai";

        Website dummyWebsite = Website.builder()
            .tenant(tenant)
            .name("Cache Target")
            .domain(testDomain)
            .status(WebsiteStatus.ACTIVE)
            .build();

        AtomicInteger dbCallCount = new AtomicInteger(0);

        // Call 1: Cache Miss -> calls DB supplier
        Website res1 = distributedCacheService.getOrComputeWebsite(testDomain, () -> {
            dbCallCount.incrementAndGet();
            return dummyWebsite;
        });

        // Call 2: Cache Hit -> returns cached object without calling DB supplier
        Website res2 = distributedCacheService.getOrComputeWebsite(testDomain, () -> {
            dbCallCount.incrementAndGet();
            return dummyWebsite;
        });

        assertThat(res1).isNotNull();
        assertThat(res2).isNotNull();
        assertThat(dbCallCount.get()).isEqualTo(1); // Supplier called exactly once!

        // Active Invalidation: Evict domain
        distributedCacheService.evictDomain(testDomain);

        // Call 3: After eviction -> calls DB supplier again
        Website res3 = distributedCacheService.getOrComputeWebsite(testDomain, () -> {
            dbCallCount.incrementAndGet();
            return dummyWebsite;
        });

        assertThat(res3).isNotNull();
        assertThat(dbCallCount.get()).isEqualTo(2);

        DistributedCacheService.CacheStats stats = distributedCacheService.getStatistics();
        assertThat(stats.hits()).isGreaterThanOrEqualTo(1);
        assertThat(stats.misses()).isGreaterThanOrEqualTo(2);
    }

    @Test
    @DisplayName("7. IdempotencyService prevents duplicate transaction execution and replay attacks")
    void testIdempotencyServicePreventsDuplicateExecution() {
        idempotencyService.clear();
        String idemKey = "idem_tx_" + UUID.randomUUID().toString().substring(0, 8);
        AtomicInteger executionCount = new AtomicInteger(0);

        // First call executes operation
        String outcome1 = idempotencyService.executeIdempotent(idemKey, () -> {
            executionCount.incrementAndGet();
            return "SUCCESS_TX_PAYMENT_100";
        });

        // Replayed second call returns cached result without re-executing
        String outcome2 = idempotencyService.executeIdempotent(idemKey, () -> {
            executionCount.incrementAndGet();
            return "SUCCESS_TX_PAYMENT_100";
        });

        assertThat(outcome1).isEqualTo("SUCCESS_TX_PAYMENT_100");
        assertThat(outcome2).isEqualTo("SUCCESS_TX_PAYMENT_100");
        assertThat(executionCount.get()).isEqualTo(1);
        assertThat(idempotencyService.isKeyProcessed(idemKey)).isTrue();
    }

    @Test
    @DisplayName("8. Automated backup verification and point-in-time restore drill integrity")
    void testDatabaseBackupRecordAndRestoreDrillVerification() {
        // Trigger backup creation
        DatabaseBackupResponse backup = backupRestoreService.createBackup(null, "INTEGRATION_TEST_RUNNER");
        assertThat(backup).isNotNull();
        assertThat(backup.checksumSha256()).isNotBlank();
        assertThat(backup.encryptionAlgorithm()).isEqualTo("AES-256-GCM");
        assertThat(backup.status()).isEqualTo(BackupStatus.COMPLETED);

        // Trigger restore drill
        RestoreDrillResponse drill = backupRestoreService.executeRestoreDrill(
            new com.smartlb.smartlb_ai.dto.dr.TriggerRestoreDrillRequest(backup.backupUuid(), "TARGET_SANDBOX_SCHEMA"),
            "DR_OPERATOR"
        );
        assertThat(drill).isNotNull();
        assertThat(drill.status()).isEqualTo(DrillStatus.COMPLETED_SUCCESS);
        assertThat(drill.verifiedTablesCount()).isGreaterThan(0);
        assertThat(drill.integrityChecksumMatch()).isTrue();
    }
}
