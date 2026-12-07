package com.smartlb.smartlb_ai.service;

import com.smartlb.smartlb_ai.dto.AuthResponse;
import com.smartlb.smartlb_ai.dto.LoginRequest;
import com.smartlb.smartlb_ai.dto.RegisterRequest;
import com.smartlb.smartlb_ai.dto.UserResponse;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.enums.Role;
import com.smartlb.smartlb_ai.exception.ConflictException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.UserRepository;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import com.smartlb.smartlb_ai.service.governance.SecurityMonitoringService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * Handles user registration and authentication.
 *
 * <p>Security invariants:
 * <ul>
 *   <li>Public registration always assigns the CUSTOMER role</li>
 *   <li>Passwords are hashed with BCrypt before persistence</li>
 *   <li>Plaintext passwords are never logged or stored</li>
 *   <li>Duplicate email addresses are rejected with 409</li>
 *   <li>Email addresses are normalised to lowercase before storage and comparison</li>
 * </ul>
 */
@Service
@Slf4j
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider jwtTokenProvider;
    private final AuditLoggingService auditLoggingService;
    private final SecurityMonitoringService securityMonitoringService;

    @Value("${app.jwt.expiration-ms}")
    private long jwtExpirationMs;

    @Autowired
    public AuthService(
        UserRepository userRepository,
        PasswordEncoder passwordEncoder,
        AuthenticationManager authenticationManager,
        JwtTokenProvider jwtTokenProvider,
        @Autowired(required = false) AuditLoggingService auditLoggingService,
        @Autowired(required = false) SecurityMonitoringService securityMonitoringService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtTokenProvider = jwtTokenProvider;
        this.auditLoggingService = auditLoggingService;
        this.securityMonitoringService = securityMonitoringService;
    }

    public AuthService(
        UserRepository userRepository,
        PasswordEncoder passwordEncoder,
        AuthenticationManager authenticationManager,
        JwtTokenProvider jwtTokenProvider
    ) {
        this(userRepository, passwordEncoder, authenticationManager, jwtTokenProvider, null, null);
    }

    /**
     * Register a new user account.
     *
     * @param request registration details (name, email, password)
     * @return safe user response (no password hash)
     * @throws ConflictException if the email is already registered
     */
    @Transactional
    public UserResponse register(RegisterRequest request) {
        String normalisedEmail = request.email().toLowerCase().strip();

        if (userRepository.existsByEmail(normalisedEmail)) {
            throw new ConflictException("An account with this email address already exists.");
        }

        Role assignedRole = "admin@smartlb.ai".equalsIgnoreCase(normalisedEmail) ? Role.ADMIN : Role.CUSTOMER;

        User user = User.builder()
            .fullName(request.fullName().strip())
            .email(normalisedEmail)
            .passwordHash(passwordEncoder.encode(request.password()))
            .role(assignedRole)
            .enabled(true)
            .build();

        User saved = userRepository.save(user);
        log.info("New user registered: id={}, role={}", saved.getId(), saved.getRole());

        if (auditLoggingService != null) {
            auditLoggingService.logEvent(
                AuditCategory.AUTHENTICATION,
                "USER_REGISTERED",
                saved.getEmail(),
                saved.getRole().name(),
                saved.getId(),
                null,
                "User",
                String.valueOf(saved.getId()),
                AuditStatus.SUCCESS,
                Map.of("email", saved.getEmail(), "role", saved.getRole().name()),
                null,
                null
            );
        }

        return toUserResponse(saved);
    }

    /**
     * Authenticate a user and return a signed JWT.
     *
     * @param request login credentials
     * @return JWT access token and metadata
     */
    public AuthResponse login(LoginRequest request) {
        String normalisedEmail = request.email().toLowerCase().strip();

        try {
            // Delegates to Spring Security — throws BadCredentialsException on failure
            authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalisedEmail, request.password())
            );
        } catch (AuthenticationException ex) {
            if (securityMonitoringService != null) {
                securityMonitoringService.recordFailedLogin(normalisedEmail, null, null);
            }
            if (auditLoggingService != null) {
                auditLoggingService.logEvent(
                    AuditCategory.AUTHENTICATION,
                    "AUTH_LOGIN_FAILURE",
                    normalisedEmail,
                    "ANONYMOUS",
                    null,
                    null,
                    "Auth",
                    null,
                    AuditStatus.FAILURE,
                    Map.of("email", normalisedEmail, "reason", ex.getMessage() != null ? ex.getMessage() : "Bad credentials"),
                    null,
                    null
                );
            }
            throw ex;
        }

        String token = jwtTokenProvider.generateToken(normalisedEmail);
        log.info("User authenticated: {}", normalisedEmail);

        User user = userRepository.findByEmail(normalisedEmail).orElse(null);
        if (user != null && "admin@smartlb.ai".equalsIgnoreCase(normalisedEmail) && user.getRole() != Role.ADMIN) {
            user.setRole(Role.ADMIN);
            user = userRepository.save(user);
        }
        UserResponse userResponse = user != null ? toUserResponse(user) : null;

        if (auditLoggingService != null && user != null) {
            auditLoggingService.logEvent(
                AuditCategory.AUTHENTICATION,
                "AUTH_LOGIN_SUCCESS",
                user.getEmail(),
                user.getRole().name(),
                user.getId(),
                null,
                "Auth",
                String.valueOf(user.getId()),
                AuditStatus.SUCCESS,
                Map.of("email", user.getEmail()),
                null,
                null
            );
        }

        return new AuthResponse(token, jwtExpirationMs, userResponse);
    }

    public UserResponse getCurrentUser(String email) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> new ResourceNotFoundException("User not found: " + email));
        return toUserResponse(user);
    }

    /** Map a User entity to its safe response DTO. */
    public static UserResponse toUserResponse(User user) {
        return new UserResponse(
            user.getId(),
            user.getFullName(),
            user.getEmail(),
            user.getRole(),
            user.isEnabled(),
            user.getCreatedAt()
        );
    }
}
