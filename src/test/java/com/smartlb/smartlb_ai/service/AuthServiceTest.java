package com.smartlb.smartlb_ai.service;

import com.smartlb.smartlb_ai.dto.LoginRequest;
import com.smartlb.smartlb_ai.dto.RegisterRequest;
import com.smartlb.smartlb_ai.dto.UserResponse;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.enums.Role;
import com.smartlb.smartlb_ai.exception.ConflictException;
import com.smartlb.smartlb_ai.repository.UserRepository;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for {@link AuthService}.
 * Uses Mockito — no Spring context or database required.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("AuthService Unit Tests")
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    @InjectMocks
    private AuthService authService;

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(authService, "jwtExpirationMs", 86400000L);
    }

    // ===== Registration Tests =====

    @Test
    @DisplayName("Valid registration returns UserResponse without password hash")
    void register_validInput_returnsUserResponse() {
        RegisterRequest request = new RegisterRequest("Alice Smith", "Alice@Example.com", "securePass1");

        when(userRepository.existsByEmail("alice@example.com")).thenReturn(false);
        when(passwordEncoder.encode("securePass1")).thenReturn("$2a$12$hashedpassword");

        User savedUser = User.builder()
            .id(1L)
            .fullName("Alice Smith")
            .email("alice@example.com")
            .passwordHash("$2a$12$hashedpassword")
            .role(Role.CUSTOMER)
            .enabled(true)
            .createdAt(Instant.now())
            .updatedAt(Instant.now())
            .build();
        when(userRepository.save(any(User.class))).thenReturn(savedUser);

        UserResponse response = authService.register(request);

        assertThat(response).isNotNull();
        assertThat(response.email()).isEqualTo("alice@example.com");   // normalised
        assertThat(response.fullName()).isEqualTo("Alice Smith");
        assertThat(response.role()).isEqualTo(Role.CUSTOMER);
        assertThat(response.id()).isEqualTo(1L);
        verify(passwordEncoder).encode("securePass1");
    }

    @Test
    @DisplayName("Registration normalises email to lowercase")
    void register_normalisesEmail() {
        RegisterRequest request = new RegisterRequest("Bob Jones", "BOB@EXAMPLE.COM", "password123");

        when(userRepository.existsByEmail("bob@example.com")).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("hash");

        User savedUser = User.builder()
            .id(2L).fullName("Bob Jones").email("bob@example.com")
            .passwordHash("hash").role(Role.CUSTOMER).enabled(true)
            .createdAt(Instant.now()).updatedAt(Instant.now()).build();
        when(userRepository.save(any())).thenReturn(savedUser);

        UserResponse response = authService.register(request);
        assertThat(response.email()).isEqualTo("bob@example.com");
    }

    @Test
    @DisplayName("Registration always assigns CUSTOMER role — not ADMIN")
    void register_alwaysAssignsCustomerRole() {
        RegisterRequest request = new RegisterRequest("Eve Admin", "eve@example.com", "password123");

        when(userRepository.existsByEmail(anyString())).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("hash");

        // Capture the user that gets saved
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User u = invocation.getArgument(0);
            assertThat(u.getRole()).isEqualTo(Role.CUSTOMER);  // Must be CUSTOMER
            u = User.builder().id(3L).fullName(u.getFullName()).email(u.getEmail())
                .passwordHash(u.getPasswordHash()).role(u.getRole())
                .enabled(true).createdAt(Instant.now()).updatedAt(Instant.now()).build();
            return u;
        });

        UserResponse response = authService.register(request);
        assertThat(response.role()).isEqualTo(Role.CUSTOMER);
    }

    @Test
    @DisplayName("Password is hashed — not stored as plaintext")
    void register_passwordIsHashed() {
        RegisterRequest request = new RegisterRequest("Charlie", "charlie@test.com", "plaintext123");

        when(userRepository.existsByEmail(anyString())).thenReturn(false);
        when(passwordEncoder.encode("plaintext123")).thenReturn("$2a$12$bcryptHash");

        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            // The stored hash must NOT be the plaintext password
            assertThat(u.getPasswordHash()).isNotEqualTo("plaintext123");
            assertThat(u.getPasswordHash()).isEqualTo("$2a$12$bcryptHash");
            return User.builder().id(4L).fullName(u.getFullName()).email(u.getEmail())
                .passwordHash(u.getPasswordHash()).role(u.getRole())
                .enabled(true).createdAt(Instant.now()).updatedAt(Instant.now()).build();
        });

        authService.register(request);
        verify(passwordEncoder).encode("plaintext123");
    }

    @Test
    @DisplayName("Duplicate email registration throws ConflictException")
    void register_duplicateEmail_throwsConflict() {
        RegisterRequest request = new RegisterRequest("Dave", "dave@test.com", "password123");
        when(userRepository.existsByEmail("dave@test.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
            .isInstanceOf(ConflictException.class);

        verify(userRepository, never()).save(any());
    }

    // ===== Login Tests =====

    @Test
    @DisplayName("Valid login returns AuthResponse with token")
    void login_validCredentials_returnsToken() {
        LoginRequest request = new LoginRequest("alice@example.com", "securePass1");

        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
            .thenReturn(new UsernamePasswordAuthenticationToken("alice@example.com", null));
        when(jwtTokenProvider.generateToken("alice@example.com")).thenReturn("jwt-token-string");

        var response = authService.login(request);

        assertThat(response.accessToken()).isEqualTo("jwt-token-string");
        assertThat(response.tokenType()).isEqualTo("Bearer");
    }

    @Test
    @DisplayName("Invalid credentials throw BadCredentialsException")
    void login_invalidCredentials_throwsBadCredentials() {
        LoginRequest request = new LoginRequest("alice@example.com", "wrongpassword");

        when(authenticationManager.authenticate(any()))
            .thenThrow(new BadCredentialsException("Bad credentials"));

        assertThatThrownBy(() -> authService.login(request))
            .isInstanceOf(BadCredentialsException.class);
    }
}
