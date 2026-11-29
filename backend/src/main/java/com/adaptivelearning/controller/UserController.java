package com.adaptivelearning.controller;

import com.adaptivelearning.config.AuthInterceptor;
import com.adaptivelearning.model.Role;
import com.adaptivelearning.model.User;
import com.adaptivelearning.repository.DataStore;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping({"/api/users", "/api/user"})
public class UserController {

    private final DataStore dataStore;

    public UserController(DataStore dataStore) {
        this.dataStore = dataStore;
    }

    @GetMapping
    public ResponseEntity<?> getUsers() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("message", "User directory listing is disabled."));
    }

    @GetMapping("/all")
    public ResponseEntity<?> getAllUsers() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("message", "User directory listing is disabled."));
    }

    @GetMapping("/profile")
    public ResponseEntity<?> getProfile(
            @RequestParam(required = false) String userId,
            HttpServletRequest request) {
        String authUserId = (String) request.getAttribute(AuthInterceptor.AUTH_USER_ID_ATTR);
        String targetId = (userId != null && !userId.isBlank()) ? userId : authUserId;
        if (!authUserId.equals(targetId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied."));
        }
        User user = dataStore.getUser(targetId);
        if (user == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(user);
    }

    @GetMapping("/{userId}")
    public ResponseEntity<?> getUserById(@PathVariable String userId, HttpServletRequest request) {
        String authUserId = (String) request.getAttribute(AuthInterceptor.AUTH_USER_ID_ATTR);
        if (!authUserId.equals(userId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied."));
        }
        User user = dataStore.getUser(userId);
        if (user == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(user);
    }

    @PutMapping("/profile")
    public ResponseEntity<?> updateProfile(
            @RequestBody Map<String, String> payload,
            HttpServletRequest request) {
        String authUserId = (String) request.getAttribute(AuthInterceptor.AUTH_USER_ID_ATTR);
        String userId = payload.getOrDefault("userId", authUserId);
        if (!authUserId.equals(userId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied."));
        }
        User user = dataStore.getUser(userId);
        if (user == null) {
            return ResponseEntity.notFound().build();
        }

        if (payload.containsKey("roleId")) {
            applyRoleSwitch(user, payload.get("roleId"));
        }
        if (payload.containsKey("roleName") && !payload.containsKey("roleId")) {
            user.setRoleName(payload.get("roleName"));
        }
        if (payload.containsKey("displayName")) {
            user.setDisplayName(payload.get("displayName"));
        }

        dataStore.saveUser(user);
        return ResponseEntity.ok(user);
    }

    @PostMapping("/{userId}/switch-role")
    public ResponseEntity<?> switchRole(
            @PathVariable String userId,
            @RequestBody Map<String, String> payload,
            HttpServletRequest request) {
        String authUserId = (String) request.getAttribute(AuthInterceptor.AUTH_USER_ID_ATTR);
        if (!authUserId.equals(userId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied."));
        }

        String roleId = payload.get("roleId");
        if (roleId == null || roleId.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "roleId is required."));
        }

        User user = dataStore.getUser(userId);
        if (user == null) {
            return ResponseEntity.notFound().build();
        }

        Role role = dataStore.getRole(roleId);
        if (role == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "Unknown roleId: " + roleId));
        }

        applyRoleSwitch(user, roleId);
        dataStore.saveUser(user);
        return ResponseEntity.ok(user);
    }

    private void applyRoleSwitch(User user, String roleId) {
        Role role = dataStore.getRole(roleId);
        if (role == null) return;

        user.setRoleId(role.getId());
        user.setRoleName(role.getName());

        User.RoleProgress savedProfile = user.getRoleProfiles() != null
                ? user.getRoleProfiles().get(role.getId())
                : null;

        user.getCompetencyLevels().clear();
        user.getCompetencyScores().clear();
        if (savedProfile != null) {
            user.setOverallLevel(savedProfile.getOverallLevel() != null ? savedProfile.getOverallLevel() : "UNASSESSED");
            user.getCompetencyLevels().putAll(savedProfile.getCompetencyLevels());
            user.getCompetencyScores().putAll(savedProfile.getCompetencyScores());
        } else {
            user.setOverallLevel("UNASSESSED");
        }
    }
}
