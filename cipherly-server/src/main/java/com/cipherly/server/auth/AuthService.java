package com.cipherly.server.auth;

import com.cipherly.common.auth.LoginRequest;
import com.cipherly.common.auth.LoginResponse;
import com.cipherly.common.auth.RefreshTokenRequest;
import com.cipherly.common.auth.RegisterRequest;
import com.cipherly.server.security.AccessToken;
import com.cipherly.server.security.JwtTokenService;
import com.cipherly.server.user.User;
import com.cipherly.server.user.UserRepository;
import java.time.Clock;
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService tokenService;
    private final RefreshTokenService refreshTokenService;
    private final Clock clock;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtTokenService tokenService,
                       RefreshTokenService refreshTokenService, Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.refreshTokenService = refreshTokenService;
        this.clock = clock;
    }

    @Transactional
    public void register(RegisterRequest request) {
        String username = normalize(request.username());
        String email = normalize(request.email());

        if (userRepository.existsByUsername(username)) {
            throw new UsernameAlreadyTakenException(username);
        }
        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyRegisteredException();
        }

        String passwordHash = passwordEncoder.encode(request.password());
        userRepository.save(new User(request.name().trim(), username, email, passwordHash, clock.instant()));
    }

    @Transactional
    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(normalize(request.email()))
                .filter(candidate -> passwordEncoder.matches(request.password(), candidate.getPasswordHash()))
                .orElseThrow(InvalidCredentialsException::new);
        return issueTokens(user);
    }

    /**
     * Swaps a refresh token for a new access token and a new refresh token.
     *
     * <p>{@code noRollbackFor}: by default an unchecked exception rolls the transaction back. When
     * a reused token is detected, RefreshTokenService revokes all the user's tokens and then
     * throws; rolling back would undo that revocation.
     */
    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public LoginResponse refresh(RefreshTokenRequest request) {
        User user = userRepository.findById(refreshTokenService.redeem(request.refreshToken()))
                .orElseThrow(InvalidRefreshTokenException::new);
        return issueTokens(user);
    }

    @Transactional
    public void logout(RefreshTokenRequest request) {
        refreshTokenService.revoke(request.refreshToken());
    }

    private LoginResponse issueTokens(User user) {
        AccessToken accessToken = tokenService.issueAccessToken(user);
        String refreshToken = refreshTokenService.issue(user.getId());
        return new LoginResponse(accessToken.value(), accessToken.validFor().toSeconds(), refreshToken);
    }

    private static String normalize(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }
}
