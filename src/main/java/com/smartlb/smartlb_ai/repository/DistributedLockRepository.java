package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.DistributedLock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;

@Repository
public interface DistributedLockRepository extends JpaRepository<DistributedLock, String> {

    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM DistributedLock d WHERE d.expiresAt < :now")
    int deleteExpiredLocks(@Param("now") Instant now);

    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM DistributedLock d WHERE d.lockKey = :lockKey AND d.lockedBy = :lockedBy")
    int releaseLock(@Param("lockKey") String lockKey, @Param("lockedBy") String lockedBy);

    @Modifying
    @Query(value = "INSERT INTO distributed_locks (lock_key, locked_by, acquired_at, expires_at) VALUES (:lockKey, :lockedBy, :acquiredAt, :expiresAt)", nativeQuery = true)
    int insertLock(
        @Param("lockKey") String lockKey,
        @Param("lockedBy") String lockedBy,
        @Param("acquiredAt") Instant acquiredAt,
        @Param("expiresAt") Instant expiresAt
    );
}
