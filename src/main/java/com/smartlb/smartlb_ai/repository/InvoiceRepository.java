package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.Invoice;
import com.smartlb.smartlb_ai.enums.InvoiceStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InvoiceRepository extends JpaRepository<Invoice, Long> {
    Optional<Invoice> findByInvoiceNumber(String invoiceNumber);
    List<Invoice> findByTenantIdOrderByIssuedAtDesc(Long tenantId);
    Page<Invoice> findByTenantId(Long tenantId, Pageable pageable);
    List<Invoice> findByStatus(InvoiceStatus status);
    Page<Invoice> findAll(Pageable pageable);
}

