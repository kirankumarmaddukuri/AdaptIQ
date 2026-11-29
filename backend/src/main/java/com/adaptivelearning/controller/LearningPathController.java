package com.adaptivelearning.controller;

import com.adaptivelearning.config.AuthInterceptor;
import com.adaptivelearning.model.LearningPath;
import com.adaptivelearning.service.CurriculumService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping({"/api/learning-path", "/api/learning-paths", "/api/learningpath"})
public class LearningPathController {

    private final CurriculumService curriculumService;

    public LearningPathController(CurriculumService curriculumService) {
        this.curriculumService = curriculumService;
    }

    @PostMapping("/generate")
    public ResponseEntity<?> generatePath(
            @RequestBody Map<String, String> request,
            HttpServletRequest httpRequest) {
        String authUserId = (String) httpRequest.getAttribute(AuthInterceptor.AUTH_USER_ID_ATTR);
        String userId = request.getOrDefault("userId", authUserId);
        if (!authUserId.equals(userId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied."));
        }
        String roleId = request.get("roleId");
        try {
            LearningPath path = curriculumService.generatePersonalizedPath(userId, roleId);
            return ResponseEntity.ok(path);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping({"", "/"})
    public ResponseEntity<?> getDefaultPath(
            @RequestParam(required = false) String userId,
            @RequestParam(required = false) String roleId,
            HttpServletRequest httpRequest) {
        String authUserId = (String) httpRequest.getAttribute(AuthInterceptor.AUTH_USER_ID_ATTR);
        String targetId = (userId != null && !userId.isBlank()) ? userId : authUserId;
        if (!authUserId.equals(targetId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied."));
        }
        try {
            LearningPath path = curriculumService.getPathForUser(targetId, roleId);
            return ResponseEntity.ok(path);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/{userId}")
    public ResponseEntity<?> getPath(
            @PathVariable String userId,
            @RequestParam(required = false) String roleId,
            HttpServletRequest httpRequest) {
        String authUserId = (String) httpRequest.getAttribute(AuthInterceptor.AUTH_USER_ID_ATTR);
        if (!authUserId.equals(userId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied."));
        }
        try {
            LearningPath path = curriculumService.getPathForUser(userId, roleId);
            return ResponseEntity.ok(path);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/{userId}/all")
    public ResponseEntity<?> getAllPaths(
            @PathVariable String userId,
            HttpServletRequest httpRequest) {
        String authUserId = (String) httpRequest.getAttribute(AuthInterceptor.AUTH_USER_ID_ATTR);
        if (!authUserId.equals(userId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied."));
        }
        List<LearningPath> paths = curriculumService.getAllPathsForUser(userId);
        return ResponseEntity.ok(paths);
    }
}
