package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.TelemetryAggregate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface TelemetryAggregateRepository extends JpaRepository<TelemetryAggregate, Long> {

    List<TelemetryAggregate> findByTenantIdAndWindowStartBetweenOrderByWindowStartAsc(
        Long tenantId, Instant start, Instant end
    );

    List<TelemetryAggregate> findByTenantIdAndWebsiteIdAndWindowStartBetweenOrderByWindowStartAsc(
        Long tenantId, Long websiteId, Instant start, Instant end
    );

    List<TelemetryAggregate> findByTenantIdAndWebsiteIdAndBackendIdAndWindowStartBetweenOrderByWindowStartAsc(
        Long tenantId, Long websiteId, Long backendId, Instant start, Instant end
    );

    List<TelemetryAggregate> findByWindowStartBetweenOrderByWindowStartAsc(
        Instant start, Instant end
    );

    List<TelemetryAggregate> findByWebsiteIdAndWindowStartBetweenOrderByWindowStartAsc(
        Long websiteId, Instant start, Instant end
    );

    @Modifying
    @Query("DELETE FROM TelemetryAggregate t WHERE t.windowStart < :cutoff")
    int deleteOldTelemetryAggregates(@Param("cutoff") Instant cutoff);
}
