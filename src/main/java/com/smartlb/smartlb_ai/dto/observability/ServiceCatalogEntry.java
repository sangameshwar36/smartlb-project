package com.smartlb.smartlb_ai.dto.observability;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

/**
 * Represents a registered production service in the SmartLB-AI Production Service Catalog.
 * Distinguishes SmartLB platform infrastructure from customer-owned backend fleets.
 */
@Data
@Builder
public class ServiceCatalogEntry {
    private String serviceId;
    private String name;
    private String description;
    private String environment;
    private String version;
    private String criticality; // TIER_1_MISSION_CRITICAL, TIER_2_CORE_PLATFORM, TIER_3_SUPPORTING
    private List<String> dependencies;
    private String healthStatus; // HEALTHY, DEGRADED, UNAVAILABLE, UNKNOWN
    private String monitoringStatus; // ACTIVE, DEGRADED, UNAVAILABLE
    private String ownership; // e.g. "SRE Fleet Operations", "Platform Core", "Data Intelligence", "SecOps"
    private String runbookRef;
    private String infrastructureType; // "PLATFORM" vs "CUSTOMER_FLEET"
    private Instant lastChecked;
}

