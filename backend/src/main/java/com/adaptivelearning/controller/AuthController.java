package com.adaptivelearning.controller;

import com.adaptivelearning.model.User;
import com.adaptivelearning.repository.DataStore;
import com.adaptivelearning.service.AuthTokenService;
import com.adaptivelearning.service.AuthSessionService;
import com.adaptivelearning.service.AuthSessionService.SessionToken;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
@CrossOrigin(originPatterns = "*", allowedHeaders = "*", allowCredentials = "true")
public class AuthController {

    private final DataStore dataStore;
    private final AuthTokenService authTokenService;
    private final AuthSessionService authSessionService;
    private final boolean secureCookies;

    public AuthController(DataStore dataStore, AuthTokenService authTokenService, AuthSessionService authSessionService,
                          @Value("${auth.cookie.secure:false}") boolean secureCookies) {
        this.dataStore = dataStore;
        this.authTokenService = authTokenService;
        this.authSessionService = authSessionService;
        this.secureCookies = secureCookies;
    }

    @PostMapping("/verify")
    public ResponseEntity<?> verifyAuth(@RequestBody(required = false) Map<String, String> request,
                                        @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        String bearer = authorization != null && authorization.startsWith("Bearer ") ? authorization.substring(7).trim() : null;
        String userId = authTokenService.verifyToken(bearer).orElse(null);
        User user = userId == null ? null : dataStore.getUser(userId);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "A valid sign-in token is required."));
        }
        boolean rememberMe = request != null && Boolean.parseBoolean(request.get("rememberMe"));
        return authenticatedResponse(user, rememberMe);
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody Map<String, String> request) {
        String email = request.get("email");
        String displayName = request.get("displayName");
        String password = request.get("password");
        String roleId = request.get("roleId");

        if (email == null || displayName == null || password == null || roleId == null || password.length() < 6) {
            return ResponseEntity.badRequest().body(Map.of("message", "Name, email, role, and a password of at least 6 characters are required."));
        }
        if (dataStore.getRole(roleId) == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "Please select a valid role."));
        }

        User existing = dataStore.getUserByEmail(email);
        if (existing != null) {
            return ResponseEntity.status(409).body(Map.of("message", "An account with this email already exists. Please sign in instead."));
        }

        User user = new User("user-" + UUID.randomUUID().toString().substring(0, 8), email.trim(), displayName.trim());
        user.setRoleId(roleId);
        user.setRoleName(dataStore.getRole(roleId).getName());
        dataStore.saveUser(user);
        dataStore.setPassword(user.getId(), password);
        return authenticatedResponse(user, Boolean.parseBoolean(request.get("rememberMe")));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> request) {
        User user = dataStore.getUserByEmail(request.get("email"));
        if (user == null || !dataStore.passwordMatches(user.getId(), request.get("password"))) {
            return ResponseEntity.status(401).body(Map.of("message", "Invalid email or password."));
        }
        return authenticatedResponse(user, Boolean.parseBoolean(request.get("rememberMe")));
    }

    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(@CookieValue(name = "adaptiq_refresh", required = false) String refreshToken) {
        var rotated = authSessionService.rotate(refreshToken);
        if (rotated.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .header(HttpHeaders.SET_COOKIE, clearRefreshCookie().toString())
                    .body(Map.of("message", "Your session has expired. Please sign in again."));
        }

        SessionToken session = rotated.get();
        User user = dataStore.getUser(session.userId());
        if (user == null) {
            authSessionService.revoke(session.refreshToken());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .header(HttpHeaders.SET_COOKIE, clearRefreshCookie().toString())
                    .body(Map.of("message", "Your session has expired. Please sign in again."));
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookie(session).toString())
                .body(Map.of("authToken", authTokenService.issueToken(user.getId()),
                        "expiresInSeconds", authTokenService.getAccessTokenTtlSeconds()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = "adaptiq_refresh", required = false) String refreshToken) {
        authSessionService.revoke(refreshToken);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, clearRefreshCookie().toString()).build();
    }

    private ResponseEntity<User> authenticatedResponse(User user, boolean rememberMe) {
        user.setAuthToken(authTokenService.issueToken(user.getId()));
        SessionToken session = authSessionService.create(user.getId(), rememberMe);
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, refreshCookie(session).toString()).body(user);
    }

    private ResponseCookie refreshCookie(SessionToken session) {
        Duration maxAge = Duration.between(java.time.LocalDateTime.now(), session.expiresAt());
        return ResponseCookie.from("adaptiq_refresh", session.refreshToken())
                .httpOnly(true)
                .secure(secureCookies)
                .sameSite("Strict")
                .path("/api/auth")
                .maxAge(maxAge.isNegative() ? Duration.ZERO : maxAge)
                .build();
    }

    private ResponseCookie clearRefreshCookie() {
        return ResponseCookie.from("adaptiq_refresh", "")
                .httpOnly(true)
                .secure(secureCookies)
                .sameSite("Strict")
                .path("/api/auth")
                .maxAge(Duration.ZERO)
                .build();
    }

}
