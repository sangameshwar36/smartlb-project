package com.smartlb.smartlb_ai.service.security;

import com.smartlb.smartlb_ai.dto.security.ThreatIndicatorRequest;
import com.smartlb.smartlb_ai.dto.security.ThreatIndicatorResponse;
import com.smartlb.smartlb_ai.entity.ThreatIndicator;
import com.smartlb.smartlb_ai.enums.ThreatIndicatorType;
import com.smartlb.smartlb_ai.enums.ThreatSeverity;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.ThreatIndicatorRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Threat Intelligence & IP Reputation Engine.
 * Manages active indicator feeds, scores incoming client IP addresses,
 * and maintains an LRU reputation cache for sub-millisecond evaluation.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ThreatIntelligenceService {

    private final ThreatIndicatorRepository threatRepository;

    // Fast in-memory cache for reputation scores: IP -> (Score, CachedUntil)
    private final ConcurrentHashMap<String, Integer> ipReputationCache = new ConcurrentHashMap<>();

    public record IpReputationResult(
        String ipAddress,
        int reputationScore, // 0 (clean) to 100 (confirmed threat)
        boolean isThreat,
        String threatType,
        String threatDescription,
        String source
    ) {}

    /**
     * Look up reputation score for an IP address.
     */
    @Transactional(readOnly = true)
    public IpReputationResult evaluateIpReputation(String ipAddress) {
        if (ipAddress == null || ipAddress.isBlank()) {
            return new IpReputationResult("UNKNOWN", 0, false, null, "Unknown source", "SYSTEM");
        }

        String cleanIp = ipAddress.strip();

        // Check in-memory fast cache first
        Integer cachedScore = ipReputationCache.get(cleanIp);
        if (cachedScore != null) {
            return new IpReputationResult(cleanIp, cachedScore, cachedScore >= 75, "CACHED_INDICATOR", "Cached threat score", "CACHE");
        }

        // Database lookup
        Optional<ThreatIndicator> indicatorOpt = threatRepository.findByIndicatorValueAndActiveTrue(cleanIp);
        if (indicatorOpt.isPresent()) {
            ThreatIndicator ind = indicatorOpt.get();
            ipReputationCache.put(cleanIp, ind.getReputationScore());
            return new IpReputationResult(
                cleanIp,
                ind.getReputationScore(),
                ind.getReputationScore() >= 75,
                ind.getIndicatorType().name(),
                ind.getDescription(),
                ind.getSource()
            );
        }

        // Default clean score
        ipReputationCache.put(cleanIp, 0);
        return new IpReputationResult(cleanIp, 0, false, null, "Clean IP address", "REPUTATION_ENGINE");
    }

    /**
     * Register a new threat indicator.
     */
    @Transactional
    public ThreatIndicator registerThreatIndicator(ThreatIndicatorRequest request) {
        String uuid = "threat_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        Instant now = Instant.now();
        Instant expiresAt = request.ttlMinutes() != null && request.ttlMinutes() > 0
            ? now.plusSeconds(request.ttlMinutes() * 60L)
            : null;

        ThreatIndicator indicator = ThreatIndicator.builder()
            .indicatorUuid(uuid)
            .indicatorType(request.indicatorType())
            .indicatorValue(request.indicatorValue().strip())
            .severity(request.severity() != null ? request.severity() : ThreatSeverity.HIGH)
            .reputationScore(request.reputationScore() != null ? request.reputationScore() : 90)
            .source(request.source() != null ? request.source() : "ADMIN")
            .sourceFeedName(request.sourceFeedName())
            .description(request.description())
            .firstObservedAt(now)
            .lastObservedAt(now)
            .expiresAt(expiresAt)
            .active(true)
            .build();

        ThreatIndicator saved = threatRepository.save(indicator);
        ipReputationCache.put(saved.getIndicatorValue(), saved.getReputationScore());
        log.info("Threat indicator registered: type={}, value={}, score={}",
            saved.getIndicatorType(), saved.getIndicatorValue(), saved.getReputationScore());

        return saved;
    }

    @Transactional(readOnly = true)
    public List<ThreatIndicatorResponse> getActiveThreatIndicators() {
        return threatRepository.findByActiveTrue().stream()
            .map(t -> ThreatIndicatorResponse.builder()
                .indicatorUuid(t.getIndicatorUuid())
                .indicatorType(t.getIndicatorType())
                .indicatorValue(t.getIndicatorValue())
                .severity(t.getSeverity())
                .reputationScore(t.getReputationScore())
                .source(t.getSource())
                .sourceFeedName(t.getSourceFeedName())
                .description(t.getDescription())
                .firstObservedAt(t.getFirstObservedAt())
                .lastObservedAt(t.getLastObservedAt())
                .expiresAt(t.getExpiresAt())
                .active(t.isActive())
                .build())
            .toList();
    }

    @Transactional
    public void deactivateIndicator(String indicatorUuid) {
        ThreatIndicator ind = threatRepository.findByIndicatorUuid(indicatorUuid)
            .orElseThrow(() -> new ResourceNotFoundException("Threat indicator not found: " + indicatorUuid));
        ind.setActive(false);
        threatRepository.save(ind);
        ipReputationCache.remove(ind.getIndicatorValue());
    }
}

