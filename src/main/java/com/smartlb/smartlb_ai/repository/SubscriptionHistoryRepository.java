package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.SubscriptionHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SubscriptionHistoryRepository extends JpaRepository<SubscriptionHistory, Long> {
    List<SubscriptionHistory> findByTenantIdOrderByTimestampDesc(Long tenantId);
    Page<SubscriptionHistory> findByTenantId(Long tenantId, Pageable pageable);
}

