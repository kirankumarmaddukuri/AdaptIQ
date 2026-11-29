package com.adaptivelearning.controller;

import com.adaptivelearning.config.AuthInterceptor;
import com.adaptivelearning.model.Quiz;
import com.adaptivelearning.model.QuizSubmission;
import com.adaptivelearning.service.CheckpointService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping({"/api/checkpoint", "/api/checkpoints"})
public class CheckpointController {

    private final CheckpointService checkpointService;

    public CheckpointController(CheckpointService checkpointService) {
        this.checkpointService = checkpointService;
    }

    @PostMapping("/generate")
    public ResponseEntity<?> generateCheckpoint(
            @RequestBody Map<String, String> payload,
            HttpServletRequest httpRequest) {
        String authUserId = (String) httpRequest.getAttribute(AuthInterceptor.AUTH_USER_ID_ATTR);
        String userId = payload.getOrDefault("userId", authUserId);
        if (!authUserId.equals(userId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied."));
        }
        String competency = payload.getOrDefault("competency", "HTML5 & Modern CSS");

        Quiz checkpointQuiz = checkpointService.generateCheckpointQuiz(userId, competency);
        return ResponseEntity.ok(checkpointQuiz);
    }

    @PostMapping("/submit")
    public ResponseEntity<?> submitCheckpoint(
            @RequestBody QuizSubmission submission,
            HttpServletRequest httpRequest) {
        String authUserId = (String) httpRequest.getAttribute(AuthInterceptor.AUTH_USER_ID_ATTR);
        if (submission.getUserId() == null || submission.getUserId().isBlank()) {
            submission.setUserId(authUserId);
        } else if (!authUserId.equals(submission.getUserId())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied."));
        }
        Map<String, Object> result = checkpointService.evaluateCheckpoint(submission);
        return ResponseEntity.ok(result);
    }
}
