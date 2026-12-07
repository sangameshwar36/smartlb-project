package com.smartlb.smartlb_ai.service.region;

import com.smartlb.smartlb_ai.entity.DistributedLock;
import com.smartlb.smartlb_ai.repository.DistributedLockRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Provides database-backed distributed coordination and leader election using PostgreSQL lease-locking.
 * Prevents split-brain scheduling, duplicate autoscaling actions, and concurrent failover race conditions.
 */
@Service
@Slf4j
public class DistributedCoordinationService {

    private final DistributedLockRepository lockRepository;
    private final TransactionTemplate transactionTemplate;

    public DistributedCoordinationService(DistributedLockRepository lockRepository, PlatformTransactionManager transactionManager) {
        this.lockRepository = lockRepository;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * Attempts to acquire an exclusive named distributed lock.
     *
     * @param lockKey       Unique identifier of the lock (e.g. "GTM_FAILOVER_EVALUATION")
     * @param lockedBy      Identity of the acquiring instance/pod
     * @param leaseDuration Duration before the lock automatically expires if not refreshed
     * @return true if lock was acquired or renewed; false if held by another live instance
     */
    public boolean tryAcquireLock(String lockKey, String lockedBy, Duration leaseDuration) {
        try {
            Boolean result = transactionTemplate.execute(status -> {
                Instant now = Instant.now();
                Instant expiresAt = now.plus(leaseDuration);

                // 1. Check existing lock status
                Optional<DistributedLock> existingOpt = lockRepository.findById(lockKey);
                if (existingOpt.isPresent()) {
                    DistributedLock existing = existingOpt.get();
                    // If already held by this same instance, renew the lease
                    if (existing.getLockedBy().equals(lockedBy)) {
                        existing.setExpiresAt(expiresAt);
                        lockRepository.saveAndFlush(existing);
                        return true;
                    }
                    // If held by another instance and not expired, refuse acquisition
                    if (existing.getExpiresAt().isAfter(now)) {
                        return false;
                    }
                    // If expired, take over the lock
                    existing.setLockedBy(lockedBy);
                    existing.setAcquiredAt(now);
                    existing.setExpiresAt(expiresAt);
                    lockRepository.saveAndFlush(existing);
                    return true;
                }

                // 3. Insert new lock record via native insert to enforce unique primary key semantics
                int inserted = lockRepository.insertLock(lockKey, lockedBy, now, expiresAt);
                return inserted > 0;
            });
            return Boolean.TRUE.equals(result);
        } catch (Exception e) {
            log.debug("Concurrent race lost when acquiring lock {}: {}", lockKey, e.getMessage());
            return false;
        }
    }

    /**
     * Releases an acquired distributed lock safely.
     *
     * @param lockKey  Unique identifier of the lock
     * @param lockedBy Identity of the instance attempting to release
     * @return true if released; false if lock was not held by this instance
     */
    public boolean releaseLock(String lockKey, String lockedBy) {
        try {
            Boolean result = transactionTemplate.execute(status -> {
                int deleted = lockRepository.releaseLock(lockKey, lockedBy);
                return deleted > 0;
            });
            return Boolean.TRUE.equals(result);
        } catch (Exception e) {
            log.warn("Failed to release distributed lock {}: {}", lockKey, e.getMessage());
            return false;
        }
    }

    /**
     * Executes a task under a distributed lock. If the lock cannot be acquired, execution is skipped.
     * The lock is automatically released in a finally block upon completion.
     */
    public <T> Optional<T> executeWithLock(String lockKey, String lockedBy, Duration leaseDuration, java.util.function.Supplier<T> task) {
        if (!tryAcquireLock(lockKey, lockedBy, leaseDuration)) {
            log.debug("Skipping task execution for lockKey={}: lock held by another instance", lockKey);
            return Optional.empty();
        }

        try {
            return Optional.ofNullable(task.get());
        } finally {
            releaseLock(lockKey, lockedBy);
        }
    }

    /**
     * Executes a runnable under a distributed lock. Returns true if executed, false if skipped.
     */
    public boolean executeRunnableWithLock(String lockKey, String lockedBy, Duration leaseDuration, Runnable task) {
        if (!tryAcquireLock(lockKey, lockedBy, leaseDuration)) {
            log.debug("Skipping runnable execution for lockKey={}: lock held by another instance", lockKey);
            return false;
        }

        try {
            task.run();
            return true;
        } finally {
            releaseLock(lockKey, lockedBy);
        }
    }
}
