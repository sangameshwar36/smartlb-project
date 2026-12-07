package com.smartlb.smartlb_ai.config;

import com.smartlb.smartlb_ai.security.ApiGatewayHeaderFilter;
import com.smartlb.smartlb_ai.security.ApiKeyAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Spring Security configuration for SmartLB-AI.
 *
 * <p>Key decisions:
 * <ul>
 *   <li>Stateless JWT authentication — no HTTP session is created</li>
 *   <li>CSRF disabled — not applicable for a stateless API</li>
 *   <li>Explicit permit-list for public endpoints</li>
 *   <li>All other endpoints require authentication</li>
 *   <li>Method-level security enabled for fine-grained ADMIN/CUSTOMER checks</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    private final UserDetailsService userDetailsService;
    private final ApiKeyAuthenticationFilter apiKeyAuthenticationFilter;
    private final ApiGatewayHeaderFilter apiGatewayHeaderFilter;

    @Autowired
    public SecurityConfig(
        JwtAuthenticationFilter jwtAuthenticationFilter,
        JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint,
        UserDetailsService userDetailsService,
        @Autowired(required = false) ApiKeyAuthenticationFilter apiKeyAuthenticationFilter,
        @Autowired(required = false) ApiGatewayHeaderFilter apiGatewayHeaderFilter
    ) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.jwtAuthenticationEntryPoint = jwtAuthenticationEntryPoint;
        this.userDetailsService = userDetailsService;
        this.apiKeyAuthenticationFilter = apiKeyAuthenticationFilter;
        this.apiGatewayHeaderFilter = apiGatewayHeaderFilter;
    }

    public SecurityConfig(
        JwtAuthenticationFilter jwtAuthenticationFilter,
        JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint,
        UserDetailsService userDetailsService
    ) {
        this(jwtAuthenticationFilter, jwtAuthenticationEntryPoint, userDetailsService, null, null);
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public DaoAuthenticationProvider authenticationProvider() {
        // Spring Security 7: UserDetailsService is now a constructor argument
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder());
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public org.springframework.web.cors.CorsConfigurationSource corsConfigurationSource() {
        org.springframework.web.cors.CorsConfiguration config = new org.springframework.web.cors.CorsConfiguration();
        config.setAllowedOriginPatterns(java.util.List.of("http://localhost:[*]", "http://127.0.0.1:[*]"));
        config.setAllowedMethods(java.util.List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(java.util.List.of("*"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        org.springframework.web.cors.UrlBasedCorsConfigurationSource source = new org.springframework.web.cors.UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            // Enable CORS for frontend applications (Vite, React)
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))

            // Disable CSRF — stateless REST API using JWT, no cookie-based auth
            .csrf(AbstractHttpConfigurer::disable)

            // Stateless session — no HttpSession created
            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )

            // Strict Zero-Trust Security Headers
            .headers(headers -> headers
                .contentTypeOptions(org.springframework.security.config.Customizer.withDefaults())
                .frameOptions(frame -> frame.deny())
                .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31536000))
            )

            // Custom JSON 401 response for unauthenticated requests
            .exceptionHandling(ex ->
                ex.authenticationEntryPoint(jwtAuthenticationEntryPoint)
            )

            // Authorization rules
            .authorizeHttpRequests(auth -> auth
                // Allow CORS pre-flight requests
                .requestMatchers(org.springframework.http.HttpMethod.OPTIONS, "/**").permitAll()

                // Public authentication endpoints
                .requestMatchers("/api/v1/auth/**").permitAll()

                // SCIM 2.0 provisioning endpoints (authenticated via Bearer SCIM token in service/controller)
                .requestMatchers("/scim/v2/**").permitAll()

                // Public subscription plan catalog
                .requestMatchers("/api/v1/plans", "/api/v1/plans/**").permitAll()

                // External payment gateway webhooks (authenticated via HMAC signature)
                .requestMatchers("/api/v1/webhooks/payment/**").permitAll()

                // Peer-to-peer federation cluster sync (authenticated via HMAC signature in service)
                .requestMatchers("/api/v1/federation/sync").permitAll()

                // Hybrid edge agent telemetry heartbeat (authenticated via agent token in controller)
                .requestMatchers("/api/v1/tenants/*/edge-agents/heartbeat").permitAll()

                // Public health endpoint
                .requestMatchers("/api/v1/health").permitAll()

                // Public reverse proxy traffic endpoints
                .requestMatchers("/proxy/**").permitAll()

                // Actuator health, probes (readiness/liveness), and Prometheus metrics scraping
                .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/prometheus", "/actuator/metrics", "/actuator/metrics/**").permitAll()

                // Platform administrator endpoints strictly restricted to ADMIN role
                .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")

                // All other requests require authentication
                .anyRequest().authenticated()
            )

            .authenticationProvider(authenticationProvider())

            // API key filter and JWT filter run before Spring Security's username/password filter
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        if (apiKeyAuthenticationFilter != null) {
            http.addFilterBefore(apiKeyAuthenticationFilter, JwtAuthenticationFilter.class);
        }

        if (apiGatewayHeaderFilter != null) {
            http.addFilterBefore(apiGatewayHeaderFilter, apiKeyAuthenticationFilter != null ? ApiKeyAuthenticationFilter.class : JwtAuthenticationFilter.class);
        }

        return http.build();
    }
}
