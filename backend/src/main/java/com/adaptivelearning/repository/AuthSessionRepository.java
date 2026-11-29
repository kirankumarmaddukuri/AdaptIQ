package com.adaptivelearning.repository;

import com.adaptivelearning.model.AuthSession;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.time.LocalDateTime;
import java.util.Optional;

public interface AuthSessionRepository extends MongoRepository<AuthSession, String> {
    Optional<AuthSession> findByRefreshTokenHashAndExpiresAtAfter(String refreshTokenHash, LocalDateTime now);
    @Query(value = "{ 'refreshTokenHash': ?0, 'expiresAt': { '$gt': ?1 } }", delete = true)
    long deleteByRefreshTokenHashAndExpiresAtAfter(String refreshTokenHash, LocalDateTime now);
    long deleteByRefreshTokenHash(String refreshTokenHash);
}
