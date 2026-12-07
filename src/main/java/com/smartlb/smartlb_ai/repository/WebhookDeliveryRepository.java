package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.WebhookDelivery;
import com.smartlb.smartlb_ai.enums.WebhookDeliveryStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WebhookDeliveryRepository extends JpaRepository<WebhookDelivery, Long> {
    Page<WebhookDelivery> findByTenantId(Long tenantId, Pageable pageable);
    Page<WebhookDelivery> findBySubscriptionId(Long subscriptionId, Pageable pageable);
    List<WebhookDelivery> findTop50ByTenantIdOrderByCreatedAtDesc(Long tenantId);
    Optional<WebhookDelivery> findByIdAndTenantId(Long id, Long tenantId);
    long countByTenantIdAndStatus(Long tenantId, WebhookDeliveryStatus status);
}

