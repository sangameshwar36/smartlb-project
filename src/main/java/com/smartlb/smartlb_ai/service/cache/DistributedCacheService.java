package com.smartlb.smartlb_ai.service.cache;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.Website;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * Resilient Multi-Tier Distributed Cache Service.
 * Provides fast in-memory and distributed caching for hot data plane lookups
 * (domain resolution, eligible backend pools, tenant quotas) with transparent
 * database fallback and active cache invalidation.
 */
@Service
@Slf4j
public class DistributedCacheService {

    public record CacheEntry<T>(T value, Instant expiresAt) {
        public boolean isExpired() {
            return Instant.now().isAfter(expiresAt);
        }
    }

    public record CacheStats(
        long hits,
        long misses,
        double hitRatio,
        int activeEntries
    ) {}

    private final SmartLbProperties properties;
    private volatile boolean forceEnabled = false;

    private final Map<String, CacheEntry<?>> localStore = new ConcurrentHashMap<>();
    private final AtomicLong hitCount = new AtomicLong(0);
    private final AtomicLong missCount = new AtomicLong(0);
    private final AtomicLong evictionCount = new AtomicLong(0);

    // Default Time-To-Live configurations
    private static final Duration DOMAIN_CACHE_TTL = Duration.ofMinutes(5);
    private static final Duration BACKEND_POOL_TTL = Duration.ofSeconds(30);
    private static final Duration TENANT_QUOTA_TTL = Duration.ofMinutes(10);

    public DistributedCacheService(@Autowired(required = false) SmartLbProperties properties) {
        this.properties = properties != null ? properties : new SmartLbProperties();
    }

    public boolean isEnabled() {
        return forceEnabled || (properties != null && properties.getCache() != null && properties.getCache().isEnabled());
    }

    public void setEnabled(boolean enabled) {
        this.forceEnabled = enabled;
    }

    /**
     * Resolves a domain via cache, falling back to database supplier on cache miss or expiration.
     */
    @SuppressWarnings("unchecked")
    public Website getOrComputeWebsite(String domain, Supplier<Website> dbSupplier) {
        if (!isEnabled() || domain == null || domain.isBlank()) {
            return dbSupplier.get();
        }

        String cacheKey = "domain:resolve:" + domain.trim().toLowerCase(Locale.ROOT);
        CacheEntry<?> entry = localStore.get(cacheKey);

        if (entry != null && !entry.isExpired()) {
            hitCount.incrementAndGet();
            return (Website) entry.value();
        }

        missCount.incrementAndGet();
        Website loaded = dbSupplier.get();
        if (loaded != null) {
            localStore.put(cacheKey, new CacheEntry<>(loaded, Instant.now().plus(DOMAIN_CACHE_TTL)));
        }
        return loaded;
    }

    /**
     * Resolves enabled backend servers via cache, falling back to database supplier.
     */
    @SuppressWarnings("unchecked")
    public List<BackendServer> getOrComputeBackends(Long websiteId, Supplier<List<BackendServer>> dbSupplier) {
        if (!isEnabled() || websiteId == null) {
            return dbSupplier.get();
        }

        String cacheKey = "website:" + websiteId + ":backends";
        CacheEntry<?> entry = localStore.get(cacheKey);

        if (entry != null && !entry.isExpired()) {
            hitCount.incrementAndGet();
            return (List<BackendServer>) entry.value();
        }

        missCount.incrementAndGet();
        List<BackendServer> servers = dbSupplier.get();
        if (servers != null) {
            localStore.put(cacheKey, new CacheEntry<>(List.copyOf(servers), Instant.now().plus(BACKEND_POOL_TTL)));
        }
        return servers;
    }

    /**
     * Evicts a domain resolution entry (called on website update, delete, or custom domain activation).
     */
    public void evictDomain(String domain) {
        if (domain != null) {
            String key = "domain:resolve:" + domain.trim().toLowerCase(Locale.ROOT);
            if (localStore.remove(key) != null) {
                evictionCount.incrementAndGet();
                log.debug("Evicted domain from cache: {}", domain);
            }
        }
    }

    /**
     * Evicts backend pool snapshot for a website (called when backend server is added, updated, or toggled).
     */
    public void evictBackendPool(Long websiteId) {
        if (websiteId != null) {
            String key = "website:" + websiteId + ":backends";
            if (localStore.remove(key) != null) {
                evictionCount.incrementAndGet();
                log.debug("Evicted backend pool for websiteId={}", websiteId);
            }
        }
    }

    /**
     * Evicts tenant quota cache entry.
     */
    public void evictTenantQuota(Long tenantId) {
        if (tenantId != null) {
            String key = "tenant:" + tenantId + ":quota";
            if (localStore.remove(key) != null) {
                evictionCount.incrementAndGet();
                log.debug("Evicted quota cache for tenantId={}", tenantId);
            }
        }
    }

    /**
     * Clears all cache entries across namespaces.
     */
    public void clearAll() {
        int size = localStore.size();
        localStore.clear();
        evictionCount.addAndGet(size);
        log.info("Cleared all {} entries from distributed cache", size);
    }

    /**
     * Returns current operational metrics for cache efficiency.
     */
    public CacheStats getStatistics() {
        long hits = hitCount.get();
        long misses = missCount.get();
        long total = hits + misses;
        double ratio = total > 0 ? (double) hits / total : 0.0;
        return new CacheStats(hits, misses, ratio, localStore.size());
    }
}
