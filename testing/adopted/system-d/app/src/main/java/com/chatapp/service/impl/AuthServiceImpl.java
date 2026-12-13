package com.chatapp.service.impl;

import com.chatapp.dto.request.LoginRequest;
import com.chatapp.dto.request.RefreshRequest;
import com.chatapp.dto.request.RegisterRequest;
import com.chatapp.dto.response.AuthResponse;
import com.chatapp.dto.response.UserResponse;
import com.chatapp.entity.RefreshToken;
import com.chatapp.entity.User;
import com.chatapp.exception.DuplicateEmailException;
import com.chatapp.exception.DuplicateUsernameException;
import com.chatapp.exception.UnauthorizedException;
import com.chatapp.mapper.UserMapper;
import com.chatapp.repository.RefreshTokenRepository;
import com.chatapp.repository.UserRepository;
import com.chatapp.security.JwtService;
import com.chatapp.security.TokenHasher;
import com.chatapp.service.AuthService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Account registration and the JWT session lifecycle, mirroring
 * {@code ecommerce-backend}/{@code job-board-platform}'s {@code AuthServiceImpl}
 * approach: short-lived signed access tokens plus long-lived, database-backed,
 * rotating, revocable refresh tokens.
 */
@Service
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final UserMapper userMapper;
    private final long refreshTokenExpirationMs;

    public AuthServiceImpl(UserRepository userRepository,
                            RefreshTokenRepository refreshTokenRepository,
                            PasswordEncoder passwordEncoder,
                            JwtService jwtService,
                            UserMapper userMapper,
                            @Value("${app.jwt.refresh-token-expiration-ms:604800000}") long refreshTokenExpirationMs) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.userMapper = userMapper;
        this.refreshTokenExpirationMs = refreshTokenExpirationMs;
    }

    @Override
    @Transactional
    public UserResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new DuplicateEmailException(request.getEmail());
        }
        if (userRepository.existsByUsername(request.getUsername())) {
            throw new DuplicateUsernameException(request.getUsername());
        }

        User user = new User(request.getEmail(), passwordEncoder.encode(request.getPassword()), request.getUsername());
        user = userRepository.save(user);
        return userMapper.toResponse(user);
    }

    @Override
    @Transactional
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new UnauthorizedException("Invalid email or password");
        }

        return issueTokenPair(user);
    }

    @Override
    @Transactional
    public AuthResponse refresh(RefreshRequest request) {
        String hash = TokenHasher.sha256(request.getRefreshToken());
        RefreshToken existing = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new UnauthorizedException("Invalid or expired refresh token"));

        if (!existing.isUsable()) {
            throw new UnauthorizedException("Invalid or expired refresh token");
        }

        // Rotate: the presented refresh token is single-use.
        existing.setRevoked(true);
        refreshTokenRepository.save(existing);

        return issueTokenPair(existing.getUser());
    }

    @Override
    @Transactional
    public void logout(Long callerId, RefreshRequest request) {
        String hash = TokenHasher.sha256(request.getRefreshToken());
        RefreshToken existing = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new UnauthorizedException("Invalid or expired refresh token"));

        if (!existing.getUser().getId().equals(callerId)) {
            throw new UnauthorizedException("Invalid or expired refresh token");
        }

        existing.setRevoked(true);
        refreshTokenRepository.save(existing);
    }

    private AuthResponse issueTokenPair(User user) {
        String accessToken = jwtService.generateAccessToken(user);

        String rawRefreshToken = TokenHasher.newOpaqueToken();
        RefreshToken refreshToken = new RefreshToken(
                user,
                TokenHasher.sha256(rawRefreshToken),
                LocalDateTime.now().plus(Duration.ofMillis(refreshTokenExpirationMs)));
        refreshTokenRepository.save(refreshToken);

        long expiresInSeconds = jwtService.getAccessTokenExpirationMs() / 1000;
        return new AuthResponse(accessToken, rawRefreshToken, "Bearer", expiresInSeconds);
    }
}
