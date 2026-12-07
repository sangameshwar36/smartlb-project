package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.WebhookSubscription;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WebhookSubscriptionRepository extends JpaRepository<WebhookSubscription, Long> {
    List<WebhookSubscription> findByTenantId(Long tenantId);
    Page<WebhookSubscription> findByTenantId(Long tenantId, Pageable pageable);
    List<WebhookSubscription> findByTenantIdAndIsActiveTrue(Long tenantId);
    Optional<WebhookSubscription> findByIdAndTenantId(Long id, Long tenantId);
    long countByTenantId(Long tenantId);
}

