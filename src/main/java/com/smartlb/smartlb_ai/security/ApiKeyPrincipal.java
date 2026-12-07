package com.smartlb.smartlb_ai.security;

import com.smartlb.smartlb_ai.enums.ApiKeyScope;

import java.io.Serializable;
import java.security.Principal;
import java.util.Set;

public record ApiKeyPrincipal(
    Long apiKeyId,
    String keyPrefix,
    Long tenantId,
    Long userId,
    Set<ApiKeyScope> scopes
) implements Principal, Serializable {

    @Override
    public String getName() {
        return "api-key:" + keyPrefix;
    }

    public boolean hasScope(ApiKeyScope scope) {
        return scopes != null && scopes.contains(scope);
    }
}

