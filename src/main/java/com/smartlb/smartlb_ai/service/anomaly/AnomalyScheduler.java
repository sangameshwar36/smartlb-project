package com.smartlb.smartlb_ai.service.anomaly;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Scheduled background controller periodically running anomaly evaluation
 * across all active websites.
 */
@Component
public class AnomalyScheduler {

    private static final Logger log = LoggerFactory.getLogger(AnomalyScheduler.class);

    private final SmartLbProperties properties;
    private final WebsiteRepository websiteRepository;
    private final AnomalyDetectionService anomalyDetectionService;

    public AnomalyScheduler(
        SmartLbProperties properties,
        WebsiteRepository websiteRepository,
        AnomalyDetectionService anomalyDetectionService
    ) {
        this.properties = properties;
        this.websiteRepository = websiteRepository;
        this.anomalyDetectionService = anomalyDetectionService;
    }

    @Scheduled(fixedDelayString = "${smartlb.anomaly.evaluation-interval-ms:15000}")
    public void runAnomalyDetectionCycle() {
        if (!properties.getAnomaly().isEnabled()) {
            return;
        }

        try {
            List<Website> websites = websiteRepository.findAll().stream()
                .filter(w -> w.getStatus() == WebsiteStatus.ACTIVE)
                .toList();

            for (Website website : websites) {
                try {
                    anomalyDetectionService.evaluateWebsite(website.getId());
                } catch (Exception e) {
                    log.error("Error evaluating anomalies for websiteId={}: {}", website.getId(), e.getMessage());
                }
            }
        } catch (Exception e) {
            log.error("Unexpected error in anomaly detection scheduler: {}", e.getMessage(), e);
        }
    }
}
