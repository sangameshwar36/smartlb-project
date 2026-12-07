package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.UsageAggregate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface UsageAggregateRepository extends JpaRepository<UsageAggregate, Long> {

    Optional<UsageAggregate> findByTenantIdAndBillingPeriodStart(Long tenantId, Instant billingPeriodStart);

    @Query("SELECT u FROM UsageAggregate u WHERE u.tenantId = :tenantId AND :timestamp >= u.billingPeriodStart AND :timestamp < u.billingPeriodEnd")
    Optional<UsageAggregate> findCurrentByTenantIdAndTimestamp(@Param("tenantId") Long tenantId, @Param("timestamp") Instant timestamp);

    List<UsageAggregate> findByTenantIdOrderByBillingPeriodStartDesc(Long tenantId);

    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true)
    @Query("UPDATE UsageAggregate u SET " +
           "u.totalRequests = u.totalRequests + :requests, " +
           "u.successfulRequests = u.successfulRequests + :successfulRequests, " +
           "u.failedRequests = u.failedRequests + :failedRequests, " +
           "u.totalBytesTransferred = u.totalBytesTransferred + :bytesTransferred, " +
           "u.lastUpdated = :now " +
           "WHERE u.id = :id")
    int incrementUsage(
        @Param("id") Long id,
        @Param("requests") long requests,
        @Param("successfulRequests") long successfulRequests,
        @Param("failedRequests") long failedRequests,
        @Param("bytesTransferred") long bytesTransferred,
        @Param("now") Instant now
    );

    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true)
    @Query("UPDATE UsageAggregate u SET u.aiPredictionRequests = u.aiPredictionRequests + :delta, u.lastUpdated = :now WHERE u.id = :id")
    int incrementAiPredictions(@Param("id") Long id, @Param("delta") long delta, @Param("now") Instant now);

    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true)
    @Query("UPDATE UsageAggregate u SET u.anomalyDetections = u.anomalyDetections + :delta, u.lastUpdated = :now WHERE u.id = :id")
    int incrementAnomalyDetections(@Param("id") Long id, @Param("delta") long delta, @Param("now") Instant now);

    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true)
    @Query("UPDATE UsageAggregate u SET u.reportGenerations = u.reportGenerations + :delta, u.lastUpdated = :now WHERE u.id = :id")
    int incrementReportGenerations(@Param("id") Long id, @Param("delta") long delta, @Param("now") Instant now);
}

