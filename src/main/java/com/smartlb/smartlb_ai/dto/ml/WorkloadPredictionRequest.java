package com.smartlb.smartlb_ai.dto.ml;

import java.util.List;

/**
 * Request payload sent to Python ML prediction service for website workload forecasting.
 */
public record WorkloadPredictionRequest(
    Long tenantId,
    Long websiteId,
    List<Double> recentRequestRates,
    Integer hourOfDay,
    Integer dayOfWeek
) {
    public Long getTenantId() { return tenantId; }
    public Long getWebsiteId() { return websiteId; }
    public List<Double> getRecentRequestRates() { return recentRequestRates; }
    public Integer getHourOfDay() { return hourOfDay; }
    public Integer getDayOfWeek() { return dayOfWeek; }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Long tenantId;
        private Long websiteId;
        private List<Double> recentRequestRates;
        private Integer hourOfDay;
        private Integer dayOfWeek;

        public Builder tenantId(Long tenantId) {
            this.tenantId = tenantId;
            return this;
        }

        public Builder websiteId(Long websiteId) {
            this.websiteId = websiteId;
            return this;
        }

        public Builder recentRequestRates(List<Double> recentRequestRates) {
            this.recentRequestRates = recentRequestRates;
            return this;
        }

        public Builder hourOfDay(Integer hourOfDay) {
            this.hourOfDay = hourOfDay;
            return this;
        }

        public Builder dayOfWeek(Integer dayOfWeek) {
            this.dayOfWeek = dayOfWeek;
            return this;
        }

        public WorkloadPredictionRequest build() {
            return new WorkloadPredictionRequest(tenantId, websiteId, recentRequestRates, hourOfDay, dayOfWeek);
        }
    }
}
