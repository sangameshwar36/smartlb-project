package com.smartlb.smartlb_ai.security;

import com.smartlb.smartlb_ai.entity.ApiKey;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.enums.ApiKeyScope;
import com.smartlb.smartlb_ai.repository.UserRepository;
import com.smartlb.smartlb_ai.service.developer.ApiKeyService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.NonNull;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Component
@Slf4j
public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    private static final String API_KEY_HEADER = "X-API-Key";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String KEY_PREFIX = "slb_live_";

    private final ApiKeyService apiKeyService;
    private final UserRepository userRepository;

    public ApiKeyAuthenticationFilter(
        @org.springframework.beans.factory.annotation.Autowired(required = false) ApiKeyService apiKeyService,
        @org.springframework.beans.factory.annotation.Autowired(required = false) UserRepository userRepository
    ) {
        this.apiKeyService = apiKeyService;
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(
        @NonNull HttpServletRequest request,
        @NonNull HttpServletResponse response,
        @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        if (apiKeyService == null) {
            filterChain.doFilter(request, response);
            return;
        }

        // Only process if not already authenticated
        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            String rawApiKey = extractApiKey(request);

            if (StringUtils.hasText(rawApiKey)) {
                Optional<ApiKey> keyOpt = apiKeyService.authenticateKey(rawApiKey);

                if (keyOpt.isPresent()) {
                    ApiKey key = keyOpt.get();
                    List<GrantedAuthority> authorities = new ArrayList<>();

                    // Inherit creator user's role or default to ROLE_CUSTOMER
                    Optional<User> userOpt = userRepository.findById(key.getUserId());
                    if (userOpt.isPresent() && userOpt.get().getRole() != null) {
                        authorities.add(new SimpleGrantedAuthority("ROLE_" + userOpt.get().getRole().name()));
                    } else {
                        authorities.add(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
                    }

                    // Add permission scopes as authorities (e.g. SCOPE_WEBSITE_READ)
                    for (ApiKeyScope scope : key.getScopeSet()) {
                        authorities.add(new SimpleGrantedAuthority("SCOPE_" + scope.name()));
                    }

                    ApiKeyPrincipal principal = new ApiKeyPrincipal(
                        key.getId(),
                        key.getKeyPrefix(),
                        key.getTenantId(),
                        key.getUserId(),
                        key.getScopeSet()
                    );

                    ApiKeyAuthenticationToken authentication = new ApiKeyAuthenticationToken(principal, authorities);
                    SecurityContextHolder.getContext().setAuthentication(authentication);

                    log.debug("Authenticated via API Key: prefix={} tenantId={}", key.getKeyPrefix(), key.getTenantId());
                } else {
                    log.debug("Invalid or revoked API Key supplied on: {}", request.getRequestURI());
                }
            }
        }

        filterChain.doFilter(request, response);
    }

    private String extractApiKey(HttpServletRequest request) {
        // 1. Check X-API-Key header
        String keyHeader = request.getHeader(API_KEY_HEADER);
        if (StringUtils.hasText(keyHeader) && keyHeader.trim().startsWith(KEY_PREFIX)) {
            return keyHeader.trim();
        }

        // 2. Check Authorization: Bearer slb_live_...
        String authHeader = request.getHeader("Authorization");
        if (StringUtils.hasText(authHeader) && authHeader.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            String token = authHeader.substring(BEARER_PREFIX.length()).trim();
            if (token.startsWith(KEY_PREFIX)) {
                return token;
            }
        }

        return null;
    }
}
