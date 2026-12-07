package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.PaymentTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, Long> {
    Optional<PaymentTransaction> findByIdempotencyKey(String idempotencyKey);
    Optional<PaymentTransaction> findByProviderTransactionId(String providerTransactionId);
    List<PaymentTransaction> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    Page<PaymentTransaction> findByTenantId(Long tenantId, Pageable pageable);
}

