package com.smartlb.smartlb_ai.service.developer;

import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class OpenApiDocumentationService {

    public Map<String, Object> getOpenApiSpec() {
        Map<String, Object> spec = new LinkedHashMap<>();
        spec.put("openapi", "3.0.3");

        // Info
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("title", "SmartLB-AI Developer Platform API");
        info.put("version", "v1.0.0");
        info.put("description", "Enterprise programmatic REST API for SmartLB-AI: AI-Driven Multi-Tenant Load Balancer as a Service.");
        info.put("contact", Map.of("name", "SmartLB Platform Engineering", "url", "https://smartlb.ai/support"));
        spec.put("info", info);

        // Servers
        spec.put("servers", List.of(
            Map.of("url", "/api/v1", "description", "Production v1 API Base URL")
        ));

        // Security Schemes
        Map<String, Object> securitySchemes = new LinkedHashMap<>();
        securitySchemes.put("ApiKeyAuth", Map.of(
            "type", "apiKey",
            "in", "header",
            "name", "X-API-Key",
            "description", "Programmatic API key formatted as slb_live_<hex>"
        ));
        securitySchemes.put("BearerAuth", Map.of(
            "type", "http",
            "scheme", "bearer",
            "bearerFormat", "JWT",
            "description", "JSON Web Token for dashboard user sessions"
        ));
        spec.put("components", Map.of("securitySchemes", securitySchemes));
        spec.put("security", List.of(Map.of("ApiKeyAuth", List.of()), Map.of("BearerAuth", List.of())));

        // Paths
        Map<String, Object> paths = new LinkedHashMap<>();

        // 1. Websites API
        paths.put("/tenants/{tenantId}/websites", Map.of(
            "get", Map.of(
                "summary", "List Tenant Websites",
                "description", "Retrieve paginated list of websites registered under the target tenant.",
                "parameters", List.of(Map.of("name", "tenantId", "in", "path", "required", true, "schema", Map.of("type", "integer"))),
                "responses", Map.of(
                    "200", Map.of("description", "Websites retrieved successfully"),
                    "401", Map.of("description", "Missing or invalid API credentials"),
                    "403", Map.of("description", "Tenant access denied or missing SCOPE_WEBSITE_READ"),
                    "429", Map.of("description", "Rate limit exceeded. Check Retry-After header.")
                )
            ),
            "post", Map.of(
                "summary", "Register Website",
                "description", "Register a new website and routing configuration.",
                "parameters", List.of(Map.of("name", "tenantId", "in", "path", "required", true, "schema", Map.of("type", "integer"))),
                "responses", Map.of(
                    "201", Map.of("description", "Website created successfully"),
                    "403", Map.of("description", "Missing SCOPE_WEBSITE_WRITE")
                )
            )
        ));

        // 2. Backends API
        paths.put("/tenants/{tenantId}/websites/{websiteId}/servers", Map.of(
            "get", Map.of(
                "summary", "List Backend Servers",
                "description", "Retrieve active upstream servers and their real-time health telemetry.",
                "responses", Map.of("200", Map.of("description", "Backend servers listed"))
            ),
            "post", Map.of(
                "summary", "Register Backend Server",
                "description", "Add a new upstream server to the website load balancer pool.",
                "responses", Map.of("201", Map.of("description", "Backend server registered"))
            )
        ));

        // 3. Analytics API
        paths.put("/tenants/{tenantId}/analytics/overview", Map.of(
            "get", Map.of(
                "summary", "Retrieve Traffic Telemetry",
                "description", "Fetch aggregated requests, response latency, and SLA compliance metrics.",
                "responses", Map.of("200", Map.of("description", "Telemetry retrieved"))
            )
        ));

        // 4. API Keys
        paths.put("/tenants/{tenantId}/api-keys", Map.of(
            "get", Map.of(
                "summary", "List API Keys",
                "description", "List active and historical API keys (plaintext keys are masked).",
                "responses", Map.of("200", Map.of("description", "API keys listed"))
            ),
            "post", Map.of(
                "summary", "Generate API Key",
                "description", "Generate a new cryptographic API key. The raw key is returned once in the response.",
                "responses", Map.of("201", Map.of("description", "API key created"))
            )
        ));

        // 5. Webhooks API
        paths.put("/tenants/{tenantId}/webhooks", Map.of(
            "get", Map.of(
                "summary", "List Webhook Subscriptions",
                "description", "List registered webhook endpoints.",
                "responses", Map.of("200", Map.of("description", "Subscriptions listed"))
            ),
            "post", Map.of(
                "summary", "Register Webhook Endpoint",
                "description", "Register a webhook endpoint with HMAC-SHA256 signature verification.",
                "responses", Map.of("201", Map.of("description", "Webhook registered"))
            )
        ));

        spec.put("paths", paths);
        return spec;
    }
}

