package com.smartlb.smartlb_ai.security;

import com.smartlb.smartlb_ai.dto.security.AuthTokenPairResponse;
import com.smartlb.smartlb_ai.entity.RefreshToken;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.entity.UserSession;
import com.smartlb.smartlb_ai.enums.SessionStatus;
import com.smartlb.smartlb_ai.repository.RefreshTokenRepository;
import com.smartlb.smartlb_ai.repository.UserRepository;
import com.smartlb.smartlb_ai.repository.UserSessionRepository;
import com.smartlb.smartlb_ai.service.security.SessionManagementService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Session and Refresh Token Lifecycle Tests")
class SessionManagementServiceTest {

    @Mock
    private UserSessionRepository sessionRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    @InjectMocks
    private SessionManagementService sessionService;

    private User testUser;
    private UserSession testSession;

    @BeforeEach
    void setUp() {
        testUser = new User();
        testUser.setId(5L);
        testUser.setEmail("alice@tenant.com");

        testSession = UserSession.builder()
                .sessionUuid("session-uuid-123")
                .userId(5L)
                .userEmail("alice@tenant.com")
                .status(SessionStatus.ACTIVE)
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
    }

    @Test
    @DisplayName("Should create active user session and return token pair")
    void testCreateSession() {
        when(sessionRepository.save(any(UserSession.class))).thenAnswer(i -> i.getArgument(0));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(i -> i.getArgument(0));
        when(jwtTokenProvider.generateToken("alice@tenant.com")).thenReturn("mock-access-token");

        AuthTokenPairResponse response = sessionService.createSession(5L, "alice@tenant.com", "192.168.1.10", "Mozilla/5.0 Macintosh", false);

        assertThat(response).isNotNull();
        assertThat(response.accessToken()).isEqualTo("mock-access-token");
        assertThat(response.refreshToken()).isNotBlank();
        assertThat(response.sessionUuid()).startsWith("sess_");
        verify(sessionRepository).save(any(UserSession.class));
        verify(refreshTokenRepository).save(any(RefreshToken.class));
    }

    @Test
    @DisplayName("Should rotate refresh token on valid refresh request")
    void testRotateRefreshToken() {
        String rawToken = "raw-sample-token-1234567890123456";
        String tokenHash = SessionManagementService.hashToken(rawToken);

        RefreshToken storedToken = RefreshToken.builder()
                .tokenHash(tokenHash)
                .userId(5L)
                .sessionUuid("session-uuid-123")
                .revoked(false)
                .expiresAt(Instant.now().plusSeconds(86400))
                .build();

        when(refreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(storedToken));
        when(sessionRepository.findBySessionUuid("session-uuid-123")).thenReturn(Optional.of(testSession));
        when(userRepository.findById(5L)).thenReturn(Optional.of(testUser));
        when(jwtTokenProvider.generateToken("alice@tenant.com")).thenReturn("new-access-token");
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(i -> i.getArgument(0));
        when(sessionRepository.save(any(UserSession.class))).thenAnswer(i -> i.getArgument(0));

        AuthTokenPairResponse refreshed = sessionService.rotateRefreshToken(rawToken, "192.168.1.10");

        assertThat(refreshed).isNotNull();
        assertThat(refreshed.accessToken()).isEqualTo("new-access-token");
        assertThat(storedToken.isRevoked()).isTrue();
        assertThat(storedToken.getReplacedByTokenHash()).isNotNull();
    }

    @Test
    @DisplayName("Should detect refresh token replay attack and revoke entire session")
    void testDetectTokenReplay() {
        String rawToken = "compromised-token-1234567890123456";
        String tokenHash = SessionManagementService.hashToken(rawToken);

        RefreshToken revokedToken = RefreshToken.builder()
                .tokenHash(tokenHash)
                .userId(5L)
                .sessionUuid("session-uuid-123")
                .revoked(true) // already rotated/used!
                .expiresAt(Instant.now().plusSeconds(86400))
                .build();

        when(refreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(revokedToken));
        when(sessionRepository.findBySessionUuid("session-uuid-123")).thenReturn(Optional.of(testSession));

        assertThatThrownBy(() -> sessionService.rotateRefreshToken(rawToken, "1.2.3.4"))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("Refresh token replay detected");

        assertThat(testSession.getStatus()).isEqualTo(SessionStatus.REVOKED);
        verify(sessionRepository).save(any(UserSession.class));
    }

    @Test
    @DisplayName("Should revoke specific session")
    void testRevokeSession() {
        when(sessionRepository.findBySessionUuid("session-uuid-123")).thenReturn(Optional.of(testSession));
        when(sessionRepository.save(any(UserSession.class))).thenAnswer(i -> i.getArgument(0));

        sessionService.revokeSession("session-uuid-123", "User requested logout");

        assertThat(testSession.getStatus()).isEqualTo(SessionStatus.REVOKED);
        verify(refreshTokenRepository).deleteBySessionUuid("session-uuid-123");
    }

    @Test
    @DisplayName("Should revoke all active sessions for user")
    void testRevokeAllUserSessions() {
        when(sessionRepository.findByUserIdAndStatus(5L, SessionStatus.ACTIVE)).thenReturn(List.of(testSession));

        sessionService.revokeAllUserSessions(5L, "Security reset");

        assertThat(testSession.getStatus()).isEqualTo(SessionStatus.REVOKED);
        verify(refreshTokenRepository).deleteByUserId(5L);
    }
}
