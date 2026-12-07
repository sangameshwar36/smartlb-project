package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.ThreatIndicator;
import com.smartlb.smartlb_ai.enums.ThreatIndicatorType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface ThreatIndicatorRepository extends JpaRepository<ThreatIndicator, Long> {
    Optional<ThreatIndicator> findByIndicatorValueAndActiveTrue(String indicatorValue);
    Optional<ThreatIndicator> findByIndicatorUuid(String indicatorUuid);
    List<ThreatIndicator> findByActiveTrue();
    List<ThreatIndicator> findByIndicatorTypeAndActiveTrue(ThreatIndicatorType indicatorType);
    List<ThreatIndicator> findByActiveTrueAndExpiresAtBefore(Instant now);
    long countByActiveTrue();
    long countBySeverityAndActiveTrue(com.smartlb.smartlb_ai.enums.ThreatSeverity severity);
}
