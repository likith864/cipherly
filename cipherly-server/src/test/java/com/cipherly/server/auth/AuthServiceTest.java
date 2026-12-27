package com.cipherly.server.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cipherly.common.auth.LoginRequest;
import com.cipherly.common.auth.LoginResponse;
import com.cipherly.common.auth.RegisterRequest;
import com.cipherly.server.security.AccessToken;
import com.cipherly.server.security.JwtTokenService;
import com.cipherly.server.user.User;
import com.cipherly.server.user.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-27T10:00:00Z"), ZoneOffset.UTC);

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtTokenService tokenService;

    @Mock
    private RefreshTokenService refreshTokenService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, passwordEncoder, tokenService, refreshTokenService, FIXED_CLOCK);
    }

    @Test
    void registerSavesUserWithHashedPasswordAndLowercaseUsernameAndEmail() {
        when(passwordEncoder.encode("Password123")).thenReturn("hashed");

        authService.register(new RegisterRequest(" Likith ", "Likith", "Likith@Test.com", "Password123"));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("Likith");
        assertThat(saved.getValue().getUsername()).isEqualTo("likith");
        assertThat(saved.getValue().getEmail()).isEqualTo("likith@test.com");
        assertThat(saved.getValue().getPasswordHash()).isEqualTo("hashed");
    }

    @Test
    void registerRejectsDuplicateUsername() {
        when(userRepository.existsByUsername("likith")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(validRegisterRequest()))
                .isInstanceOf(UsernameAlreadyTakenException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void registerRejectsDuplicateEmail() {
        when(userRepository.existsByEmail("likith@test.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(validRegisterRequest()))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void loginReturnsAnAccessTokenAndARefreshTokenWhenPasswordMatches() {
        User user = existingUser();
        when(userRepository.findByEmail("likith@test.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Password123", "hashed")).thenReturn(true);
        when(tokenService.issueAccessToken(user)).thenReturn(new AccessToken("access", Duration.ofHours(1)));
        when(refreshTokenService.issue(user.getId())).thenReturn("refresh");

        assertThat(authService.login(new LoginRequest("Likith@Test.com", "Password123")))
                .isEqualTo(new LoginResponse("access", 3600, "refresh"));
    }

    @Test
    void loginRejectsWrongPassword() {
        when(userRepository.findByEmail("likith@test.com")).thenReturn(Optional.of(existingUser()));
        when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest("likith@test.com", "wrong")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void loginRejectsUnknownEmailWithTheSameError() {
        when(userRepository.findByEmail("nobody@test.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("nobody@test.com", "Password123")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    private static RegisterRequest validRegisterRequest() {
        return new RegisterRequest("Likith", "likith", "likith@test.com", "Password123");
    }

    private static User existingUser() {
        return new User("Likith", "likith", "likith@test.com", "hashed", FIXED_CLOCK.instant());
    }
}
