package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.*;
import com.smartlb.smartlb_ai.enums.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@DisplayName("Phase 5.5 Repository Integration Tests")
class Phase55RepositoryIntegrationTest {

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private SlaConfigurationRepository slaConfigurationRepository;

    @Autowired
    private AlertRecordRepository alertRecordRepository;

    @Autowired
    private ReportJobRepository reportJobRepository;

    @Autowired
    private AvailabilityRecordRepository availabilityRecordRepository;

    @Autowired
    private SlaViolationRepository slaViolationRepository;

    @Test
    @DisplayName("SlaConfigurationRepository CRUD and query operations")
    void testSlaConfigurationRepository() {
        SlaConfiguration sla = SlaConfiguration.builder()
            .tenantId(100L)
            .websiteId(200L)
            .name("E-Commerce Uptime SLA")
            .description("99.9% uptime target")
            .targetAvailabilityPct(99.9)
            .maxLatencyMs(200L)
            .targetLatencyPct(95.0)
            .maxErrorRatePct(1.0)
            .measurementWindowHours(24)
            .enabled(true)
            .build();

        SlaConfiguration saved = slaConfigurationRepository.save(sla);
        assertThat(saved.getId()).isNotNull();

        List<SlaConfiguration> tenantSlas = slaConfigurationRepository.findByTenantId(100L);
        assertThat(tenantSlas).hasSize(1);
        assertThat(tenantSlas.get(0).getName()).isEqualTo("E-Commerce Uptime SLA");

        boolean exists = slaConfigurationRepository.existsByTenantIdAndName(100L, "E-Commerce Uptime SLA");
        assertThat(exists).isTrue();

        List<SlaConfiguration> enabledSlas = slaConfigurationRepository.findAllByEnabledTrue();
        assertThat(enabledSlas).isNotEmpty();
    }

    @Test
    @DisplayName("AlertRecordRepository deduplication and filtering")
    void testAlertRecordRepository() {
        Instant now = Instant.now();
        AlertRecord alert = AlertRecord.builder()
            .tenantId(100L)
            .websiteId(200L)
            .alertType(AlertType.LATENCY_EXCEEDED)
            .severity(AlertSeverity.CRITICAL)
            .status(AlertStatus.OPEN)
            .title("High P95 Latency")
            .message("Latency exceeded 200ms threshold")
            .deduplicationKey("LATENCY_EXCEEDED:100:200")
            .createdAt(now)
            .build();

        alertRecordRepository.save(alert);

        Optional<AlertRecord> deduplicated = alertRecordRepository.findFirstByDeduplicationKeyOrderByCreatedAtDesc(
            "LATENCY_EXCEEDED:100:200"
        );
        assertThat(deduplicated).isPresent();
        assertThat(deduplicated.get().getTitle()).isEqualTo("High P95 Latency");

        long openCount = alertRecordRepository.countByTenantIdAndStatus(100L, AlertStatus.OPEN);
        assertThat(openCount).isEqualTo(1);
    }

    @Test
    @DisplayName("ReportJobRepository tenant isolation and pagination")
    void testReportJobRepository() {
        Instant now = Instant.now();
        ReportJob job1 = ReportJob.builder()
            .tenantId(100L)
            .reportType(ReportType.SLA_COMPLIANCE)
            .format(ReportFormat.PDF)
            .status(ReportStatus.COMPLETED)
            .title("Monthly SLA Audit")
            .periodStart(now.minus(30, ChronoUnit.DAYS))
            .periodEnd(now)
            .createdAt(now)
            .fileContent(new byte[]{1, 2, 3})
            .fileName("report-sla.pdf")
            .dataCompletenessPct(100.0)
            .build();

        ReportJob job2 = ReportJob.builder()
            .tenantId(200L)
            .reportType(ReportType.DAILY_PERFORMANCE)
            .format(ReportFormat.CSV)
            .status(ReportStatus.COMPLETED)
            .title("Daily Tenant 200 Audit")
            .periodStart(now.minus(24, ChronoUnit.HOURS))
            .periodEnd(now)
            .createdAt(now)
            .fileContent(new byte[]{4, 5, 6})
            .fileName("report-daily.csv")
            .dataCompletenessPct(100.0)
            .build();

        reportJobRepository.save(job1);
        reportJobRepository.save(job2);

        Page<ReportJob> tenant100Jobs = reportJobRepository.findByTenantIdOrderByCreatedAtDesc(100L, PageRequest.of(0, 10));
        assertThat(tenant100Jobs.getTotalElements()).isEqualTo(1);
        assertThat(tenant100Jobs.getContent().get(0).getTitle()).isEqualTo("Monthly SLA Audit");

        Optional<ReportJob> found = reportJobRepository.findByIdAndTenantId(job1.getId(), 100L);
        assertThat(found).isPresent();

        Optional<ReportJob> forbidden = reportJobRepository.findByIdAndTenantId(job1.getId(), 200L);
        assertThat(forbidden).isEmpty();
    }

    @Test
    @DisplayName("AvailabilityRecordRepository time range aggregation queries")
    void testAvailabilityRecordRepository() {
        Instant now = Instant.now();
        AvailabilityRecord rec = AvailabilityRecord.builder()
            .tenantId(100L)
            .websiteId(200L)
            .serviceType(ServiceType.WEBSITE)
            .periodType(PeriodType.DAILY)
            .windowStart(now.minus(24, ChronoUnit.HOURS))
            .windowEnd(now)
            .totalTimeSeconds(86400L)
            .uptimeSeconds(86300L)
            .downtimeSeconds(100L)
            .availabilityPct(99.88)
            .build();

        availabilityRecordRepository.save(rec);

        List<AvailabilityRecord> records = availabilityRecordRepository.findByTenantIdAndWebsiteIdAndWindowStartBetweenOrderByWindowStartAsc(
            100L, 200L, now.minus(48, ChronoUnit.HOURS), now
        );
        assertThat(records).hasSize(1);
        assertThat(records.get(0).getAvailabilityPct()).isEqualTo(99.88);
    }
}
