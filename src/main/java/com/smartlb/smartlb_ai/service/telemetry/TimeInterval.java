package com.smartlb.smartlb_ai.service.telemetry;

import java.time.Instant;

/**
 * Represents a discrete start-end time window.
 */
public record TimeInterval(Instant start, Instant end) {
    public TimeInterval {
        if (start != null && end != null && start.isAfter(end)) {
            Instant tmp = start;
            start = end;
            end = tmp;
        }
    }

    public long getDurationSeconds() {
        if (start == null || end == null) {
            return 0L;
        }
        return Math.max(0L, java.time.Duration.between(start, end).toSeconds());
    }

    public boolean overlapsOrAbuts(TimeInterval other) {
        if (other == null || this.start == null || this.end == null || other.start == null || other.end == null) {
            return false;
        }
        return !this.end.isBefore(other.start) && !other.end.isBefore(this.start);
    }

    public TimeInterval merge(TimeInterval other) {
        Instant newStart = this.start.isBefore(other.start) ? this.start : other.start;
        Instant newEnd = this.end.isAfter(other.end) ? this.end : other.end;
        return new TimeInterval(newStart, newEnd);
    }
}

