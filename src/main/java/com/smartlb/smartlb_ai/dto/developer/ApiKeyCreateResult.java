package com.smartlb.smartlb_ai.dto.developer;

public record ApiKeyCreateResult(
    ApiKeyResponse apiKey,
    String rawApiKey
) {}

