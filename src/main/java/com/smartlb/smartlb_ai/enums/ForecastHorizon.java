package com.smartlb.smartlb_ai.enums;

import java.time.Duration;

public enum ForecastHorizon {
    FIVE_MINUTES("5m", Duration.ofMinutes(5)),
    FIFTEEN_MINUTES("15m", Duration.ofMinutes(15)),
    ONE_HOUR("1h", Duration.ofHours(1)),
    SIX_HOURS("6h", Duration.ofHours(6)),
    TWENTY_FOUR_HOURS("24h", Duration.ofHours(24));

    private final String label;
    private final Duration duration;

    ForecastHorizon(String label, Duration duration) {
        this.label = label;
        this.duration = duration;
    }

    public String getLabel() {
        return label;
    }

    public Duration getDuration() {
        return duration;
    }
}

