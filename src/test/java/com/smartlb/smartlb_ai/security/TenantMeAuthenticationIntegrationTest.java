package com.smartlb.smartlb_ai.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.CreateTenantRequest;
import com.smartlb.smartlb_ai.dto.LoginRequest;
import com.smartlb.smartlb_ai.dto.RegisterRequest;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.TenantMembershipRepository;
import com.smartlb.smartlb_ai.repository.TenantRepository;
import com.smartlb.smartlb_ai.repository.UserRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.AuthService;
import com.smartlb.smartlb_ai.service.TenantService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("End-to-End Authentication and Tenant Access Integration Tests")
class TenantMeAuthenticationIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private TenantMembershipRepository tenantMembershipRepository;

    @Autowired
    private WebsiteRepository websiteRepository;

    @Autowired
    private BackendServerRepository backendServerRepository;

    @Autowired
    private AuthService authService;

    @Autowired
    private TenantService tenantService;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @BeforeEach
    void cleanDatabase() {
        // Start every request unauthenticated, whatever earlier tests left on this thread.
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        org.springframework.security.test.context.TestSecurityContextHolder.clearContext();

        mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        backendServerRepository.deleteAll();
        websiteRepository.deleteAll();
        tenantMembershipRepository.deleteAll();
        tenantRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Full flow: register, login, extract token, and authenticate GET /api/v1/tenants/me")
    void fullAuthFlow_loginAndAccessTenantMe_succeeds() throws Exception {
        // 1. Register User
        authService.register(new RegisterRequest("Alice Test", "alice@test.com", "Password123!"));

        // 2. Login
        LoginRequest loginReq = new LoginRequest("alice@test.com", "Password123!");
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String accessToken = loginJson.get("accessToken").asText();
        String tokenAlias = loginJson.get("token").asText();
        assertThat(tokenAlias).isEqualTo(accessToken);

        // 3. Create a Tenant for Alice
        User alice = userRepository.findByEmail("alice@test.com").orElseThrow();
        mockMvc.perform(post("/api/v1/tenants")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateTenantRequest("Alice Corp", "alice-corp"))))
                .andExpect(status().isCreated());

        // 4. Access GET /api/v1/tenants/me with valid Bearer token
        MvcResult meResult = mockMvc.perform(get("/api/v1/tenants/me")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].name").value("Alice Corp"))
                .andExpect(jsonPath("$[0].slug").value("alice-corp"))
                .andReturn();

        JsonNode tenantsJson = objectMapper.readTree(meResult.getResponse().getContentAsString());
        assertThat(tenantsJson.size()).isEqualTo(1);
    }

    @Test
    @DisplayName("GET /api/v1/tenants/me without Authorization header returns 401 Unauthorized")
    void tenantMe_missingToken_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/tenants/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("GET /api/v1/tenants/me with malformed token (e.g. Bearer undefined) returns 401")
    void tenantMe_malformedToken_returns401() throws Exception {
        // String literal "undefined" from frontend bug
        mockMvc.perform(get("/api/v1/tenants/me")
                        .header("Authorization", "Bearer undefined"))
                .andExpect(status().isUnauthorized());

        // Arbitrary malformed string
        mockMvc.perform(get("/api/v1/tenants/me")
                        .header("Authorization", "Bearer not.a.valid.jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("GET /api/v1/tenants/me with expired token returns 401")
    void tenantMe_expiredToken_returns401() throws Exception {
        // Token expired 1 hour ago
        Date now = new Date();
        Date past = new Date(now.getTime() - 3600000);
        String expiredToken = Jwts.builder()
                .subject("alice@test.com")
                .issuedAt(new Date(past.getTime() - 1000))
                .expiration(past)
                .signWith(getTestSigningKey())
                .compact();

        mockMvc.perform(get("/api/v1/tenants/me")
                        .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("GET /api/v1/tenants/me with invalid signature returns 401")
    void tenantMe_invalidSignature_returns401() throws Exception {
        javax.crypto.SecretKey differentKey = io.jsonwebtoken.Jwts.SIG.HS256.key().build();
        String tamperedToken = Jwts.builder()
                .subject("alice@test.com")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 3600000))
                .signWith(differentKey)
                .compact();

        mockMvc.perform(get("/api/v1/tenants/me")
                        .header("Authorization", "Bearer " + tamperedToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Tenant isolation: User A cannot see User B's tenants via /api/v1/tenants/me")
    void tenantMe_enforcesTenantIsolation() throws Exception {
        // Create User A and User B
        authService.register(new RegisterRequest("User A", "usera@test.com", "Password123!"));
        authService.register(new RegisterRequest("User B", "userb@test.com", "Password123!"));

        String tokenA = jwtTokenProvider.generateToken("usera@test.com");
        String tokenB = jwtTokenProvider.generateToken("userb@test.com");

        // User A creates Tenant A
        mockMvc.perform(post("/api/v1/tenants")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateTenantRequest("Tenant A", "tenant-a"))))
                .andExpect(status().isCreated());

        // User B requests /api/v1/tenants/me -> must be empty (cannot see Tenant A)
        mockMvc.perform(get("/api/v1/tenants/me")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    private javax.crypto.SecretKey getTestSigningKey() {
        byte[] keyBytes = io.jsonwebtoken.io.Decoders.BASE64.decode(
                "dGVzdC1zZWNyZXQta2V5LXRoYXQtaXMtbG9uZy1lbm91Z2gtZm9yLXNoYTI1Ng=="
        );
        return Keys.hmacShaKeyFor(keyBytes);
    }
}
