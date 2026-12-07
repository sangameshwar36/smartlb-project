package com.smartlb.smartlb_ai.service.infrastructure;

import java.time.Instant;

/**
 * Representation of an infrastructure container instance running a backend service replica.
 */
public record ContainerInstance(
    String containerId,
    Long websiteId,
    String name,
    String host,
    int port,
    String status,
    Instant createdAt
) {}
