package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.TenantSubscription;
import com.smartlb.smartlb_ai.enums.SubscriptionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface TenantSubscriptionRepository extends JpaRepository<TenantSubscription, Long> {
    Optional<TenantSubscription> findByTenantId(Long tenantId);
    boolean existsByTenantId(Long tenantId);
    List<TenantSubscription> findByStatus(SubscriptionStatus status);
    Page<TenantSubscription> findAll(Pageable pageable);
    List<TenantSubscription> findByCurrentPeriodEndBeforeAndStatus(Instant timestamp, SubscriptionStatus status);
}

