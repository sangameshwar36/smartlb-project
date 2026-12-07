package com.smartlb.smartlb_ai.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

import java.util.Arrays;

/**
 * Granular Custom RBAC Permission Scopes for SmartLB-AI multi-tenant control plane.
 */
@Getter
public enum PermissionScope {

    WEBSITES_READ("websites:read", "Read website configs and metadata"),
    WEBSITES_WRITE("websites:write", "Create, update, and delete websites"),
    SERVERS_READ("servers:read", "Read backend server status and metrics"),
    SERVERS_WRITE("servers:write", "Register and configure backend servers"),
    POLICIES_READ("policies:read", "Read routing policies and traffic configs"),
    POLICIES_WRITE("policies:write", "Modify load balancing and routing policies"),
    EDGE_RULES_READ("edge_rules:read", "Read L7 edge rules and rate limits"),
    EDGE_RULES_WRITE("edge_rules:write", "Create, edit, or purge L7 edge rules"),
    CANARY_DEPLOY("canary:deploy", "Trigger canary deployments and rollbacks"),
    FINOPS_READ("finops:read", "View cloud spend, telemetry, and tenant billing"),
    AUDIT_READ("audit:read", "View governance audit logs and security events"),
    STREAMING_CONFIG("streaming:config", "Configure WebSocket, SSE, and gRPC routes"),
    IAM_MANAGE("iam:manage", "Manage SSO IdPs, SCIM tokens, and custom RBAC");

    private final String value;
    private final String description;

    PermissionScope(String value, String description) {
        this.value = value;
        this.description = description;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    @JsonCreator
    public static PermissionScope fromValue(String value) {
        if (value == null) {
            return null;
        }
        for (PermissionScope scope : values()) {
            if (scope.value.equalsIgnoreCase(value) || scope.name().equalsIgnoreCase(value)) {
                return scope;
            }
        }
        throw new IllegalArgumentException("Unknown PermissionScope: " + value);
    }
}
