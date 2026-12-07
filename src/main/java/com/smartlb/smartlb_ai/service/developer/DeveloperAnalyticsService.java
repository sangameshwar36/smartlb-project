package com.smartlb.smartlb_ai.service.developer;

import com.smartlb.smartlb_ai.dto.developer.ApiUsageLogResponse;
import com.smartlb.smartlb_ai.dto.developer.DeveloperAnalyticsResponse;
import com.smartlb.smartlb_ai.entity.ApiUsageRecord;
import com.smartlb.smartlb_ai.enums.WebhookDeliveryStatus;
import com.smartlb.smartlb_ai.repository.ApiUsageRecordRepository;
import com.smartlb.smartlb_ai.repository.WebhookDeliveryRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Slf4j
public class DeveloperAnalyticsService {

    private final ApiUsageRecordRepository usageRecordRepository;
    private final WebhookDeliveryRepository webhookDeliveryRepository;

    @Autowired
    public DeveloperAnalyticsService(
        ApiUsageRecordRepository usageRecordRepository,
        WebhookDeliveryRepository webhookDeliveryRepository
    ) {
        this.usageRecordRepository = usageRecordRepository;
        this.webhookDeliveryRepository = webhookDeliveryRepository;
    }

    @Transactional
    public void recordUsage(
        Long tenantId,
        Long apiKeyId,
        String endpoint,
        String httpMethod,
        int httpStatus,
        long latencyMs,
        boolean rateLimitExceeded
    ) {
        try {
            ApiUsageRecord record = ApiUsageRecord.builder()
                .tenantId(tenantId)
                .apiKeyId(apiKeyId)
                .endpoint(endpoint != null ? endpoint : "/api")
                .httpMethod(httpMethod != null ? httpMethod : "GET")
                .httpStatus(httpStatus)
                .latencyMs(latencyMs)
                .rateLimitExceeded(rateLimitExceeded)
                .timestamp(Instant.now())
                .build();
            usageRecordRepository.save(record);
        } catch (Exception e) {
            log.warn("Failed to persist developer API usage record: {}", e.getMessage());
        }
    }

    public DeveloperAnalyticsResponse getAnalytics(Long tenantId, int days) {
        int windowDays = (days > 0 && days <= 90) ? days : 7;
        Instant since = Instant.now().minus(Duration.ofDays(windowDays));

        List<ApiUsageRecord> records = usageRecordRepository.findByTenantIdAndTimestampAfter(tenantId, since);

        long total = records.size();
        long successful = records.stream().filter(r -> r.getHttpStatus() >= 200 && r.getHttpStatus() < 400).count();
        long failed = records.stream().filter(r -> r.getHttpStatus() >= 400).count();
        long rateLimitViolations = records.stream().filter(ApiUsageRecord::isRateLimitExceeded).count();

        double avgLatency = records.isEmpty()
            ? 0.0
            : records.stream().mapToLong(ApiUsageRecord::getLatencyMs).average().orElse(0.0);

        Map<String, Long> byEndpoint = records.stream()
            .collect(Collectors.groupingBy(ApiUsageRecord::getEndpoint, Collectors.counting()))
            .entrySet().stream()
            .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
            .limit(10)
            .collect(Collectors.toMap(
                Map.Entry::getKey,
                Map.Entry::getValue,
                (e1, e2) -> e1,
                LinkedHashMap::new
            ));

        Map<String, Long> byStatus = records.stream()
            .collect(Collectors.groupingBy(r -> String.valueOf(r.getHttpStatus()), Collectors.counting()));

        long whSuccess = webhookDeliveryRepository.countByTenantIdAndStatus(tenantId, WebhookDeliveryStatus.SUCCESS);
        long whFailed = webhookDeliveryRepository.countByTenantIdAndStatus(tenantId, WebhookDeliveryStatus.FAILED);

        return new DeveloperAnalyticsResponse(
            total,
            successful,
            failed,
            rateLimitViolations,
            Math.round(avgLatency * 100.0) / 100.0,
            byEndpoint,
            byStatus,
            whSuccess,
            whFailed
        );
    }

    public Page<ApiUsageLogResponse> getUsageLogs(Long tenantId, Pageable pageable) {
        return usageRecordRepository.findByTenantId(tenantId, pageable).map(this::toResponse);
    }

    public ApiUsageLogResponse toResponse(ApiUsageRecord r) {
        return new ApiUsageLogResponse(
            r.getId(),
            r.getApiKeyId(),
            r.getEndpoint(),
            r.getHttpMethod(),
            r.getHttpStatus(),
            r.getLatencyMs(),
            r.isRateLimitExceeded(),
            r.getTimestamp()
        );
    }
}

