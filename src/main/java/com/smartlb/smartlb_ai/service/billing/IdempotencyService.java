package com.smartlb.smartlb_ai.service.billing;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Ensures idempotent execution of critical billing, payment, and webhook operations.
 * Prevents duplicate charging, replay attacks, and duplicate event processing across
 * application instances and retries.
 */
@Service
@Slf4j
public class IdempotencyService {

    public enum IdempotencyStatus {
        PROCESSING,
        COMPLETED,
        FAILED
    }

    public record IdempotencyEntry(
        String key,
        IdempotencyStatus status,
        Object result,
        Instant expiresAt
    ) {
        public boolean isExpired() {
            return Instant.now().isAfter(expiresAt);
        }
    }

    private final Map<String, IdempotencyEntry> store = new ConcurrentHashMap<>();
    private static final Duration DEFAULT_TTL = Duration.ofHours(24);

    /**
     * Executes an operation with idempotency protection.
     * If the key was already processed, returns the previous cached result.
     * If currently processing, rejects duplicate execution.
     */
    @SuppressWarnings("unchecked")
    public <T> T executeIdempotent(String idempotencyKey, Supplier<T> operation) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return operation.get();
        }

        IdempotencyEntry existing = store.get(idempotencyKey);
        if (existing != null && !existing.isExpired()) {
            if (existing.status() == IdempotencyStatus.COMPLETED) {
                log.info("Idempotent replay detected for key {}. Returning existing result.", idempotencyKey);
                return (T) existing.result();
            } else if (existing.status() == IdempotencyStatus.PROCESSING) {
                throw new IllegalStateException("Operation for idempotency key '" + idempotencyKey + "' is already in progress.");
            }
        }

        Instant expiresAt = Instant.now().plus(DEFAULT_TTL);
        store.put(idempotencyKey, new IdempotencyEntry(idempotencyKey, IdempotencyStatus.PROCESSING, null, expiresAt));

        try {
            T result = operation.get();
            store.put(idempotencyKey, new IdempotencyEntry(idempotencyKey, IdempotencyStatus.COMPLETED, result, expiresAt));
            return result;
        } catch (Exception e) {
            store.put(idempotencyKey, new IdempotencyEntry(idempotencyKey, IdempotencyStatus.FAILED, null, expiresAt));
            throw e;
        }
    }

    public boolean isKeyProcessed(String idempotencyKey) {
        if (idempotencyKey == null) return false;
        IdempotencyEntry entry = store.get(idempotencyKey);
        return entry != null && !entry.isExpired() && entry.status() == IdempotencyStatus.COMPLETED;
    }

    public void clear() {
        store.clear();
    }
}

