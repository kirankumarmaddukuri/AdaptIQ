package com.adaptivelearning.service;

import com.adaptivelearning.model.AuthSession;
import com.adaptivelearning.repository.AuthSessionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class AuthSessionService {
    private static final Logger logger = LoggerFactory.getLogger(AuthSessionService.class);
    private static final long STANDARD_SESSION_HOURS = 24;
    private static final long REMEMBERED_SESSION_DAYS = 30;

    private final AuthSessionRepository repository;
    private final SecureRandom secureRandom = new SecureRandom();
    private final ConcurrentHashMap<String, AuthSession> fallbackSessions = new ConcurrentHashMap<>();

    public AuthSessionService(AuthSessionRepository repository) {
        this.repository = repository;
    }

    public SessionToken create(String userId, boolean rememberMe) {
        LocalDateTime expiresAt = rememberMe
                ? LocalDateTime.now().plusDays(REMEMBERED_SESSION_DAYS)
                : LocalDateTime.now().plusHours(STANDARD_SESSION_HOURS);
        return newSession(userId, rememberMe, expiresAt);
    }

    public Optional<SessionToken> rotate(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) return Optional.empty();
        String tokenHash = hash(refreshToken);
        LocalDateTime now = LocalDateTime.now();
        AuthSession session;
        boolean fromDatabase = false;
        try {
            session = repository.findByRefreshTokenHashAndExpiresAtAfter(tokenHash, now).orElse(null);
            fromDatabase = session != null;
        } catch (Exception e) {
            logger.warn("Could not look up auth refresh session in MongoDB: {}", e.getMessage());
            session = fallbackSessions.get(tokenHash);
        }
        if (session == null) session = fallbackSessions.get(tokenHash);
        if (session == null || !session.getExpiresAt().isAfter(now)) return Optional.empty();

        if (fromDatabase) {
            try {
                if (repository.deleteByRefreshTokenHashAndExpiresAtAfter(tokenHash, now) != 1) {
                    return Optional.empty();
                }
                fallbackSessions.remove(tokenHash);
            } catch (Exception e) {
                logger.warn("Could not rotate auth refresh session in MongoDB: {}", e.getMessage());
                if (fallbackSessions.remove(tokenHash) == null) return Optional.empty();
            }
        } else if (fallbackSessions.remove(tokenHash) == null) {
            return Optional.empty();
        }

        return Optional.of(newSession(session.getUserId(), session.isRememberMe(), session.getExpiresAt()));
    }

    public void revoke(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) return;
        String tokenHash = hash(refreshToken);
        fallbackSessions.remove(tokenHash);
        try {
            repository.deleteByRefreshTokenHash(tokenHash);
        } catch (Exception e) {
            logger.warn("Could not revoke auth refresh session in MongoDB: {}", e.getMessage());
        }
    }

    private SessionToken newSession(String userId, boolean rememberMe, LocalDateTime expiresAt) {
        byte[] random = new byte[32];
        secureRandom.nextBytes(random);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        AuthSession session = new AuthSession(UUID.randomUUID().toString(), userId, hash(rawToken), rememberMe, expiresAt);
        try {
            repository.save(session);
        } catch (Exception e) {
            logger.warn("Could not persist auth refresh session to MongoDB: {}", e.getMessage());
            fallbackSessions.put(session.getRefreshTokenHash(), session);
        }
        return new SessionToken(userId, rawToken, rememberMe, expiresAt);
    }

    private String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (Exception e) {
            throw new IllegalStateException("Could not hash auth refresh token", e);
        }
    }

    public record SessionToken(String userId, String refreshToken, boolean rememberMe, LocalDateTime expiresAt) {}
}
