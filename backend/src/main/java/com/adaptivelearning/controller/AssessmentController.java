package com.adaptivelearning.controller;

import com.adaptivelearning.config.AuthInterceptor;
import com.adaptivelearning.model.Quiz;
import com.adaptivelearning.model.QuizResult;
import com.adaptivelearning.model.QuizSubmission;
import com.adaptivelearning.repository.DataStore;
import com.adaptivelearning.service.AssessmentService;
import com.adaptivelearning.service.EvaluationService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping({"/api/assessment", "/api/assessments", "/api/quiz", "/api/quizzes"})
public class AssessmentController {

    private final AssessmentService assessmentService;
    private final EvaluationService evaluationService;
    private final DataStore dataStore;

    public AssessmentController(AssessmentService assessmentService, EvaluationService evaluationService, DataStore dataStore) {
        this.assessmentService = assessmentService;
        this.evaluationService = evaluationService;
        this.dataStore = dataStore;
    }

    @PostMapping("/generate")
    public ResponseEntity<?> generateAssessment(
            @RequestBody Map<String, String> request,
            HttpServletRequest httpRequest) {
        String authUserId = (String) httpRequest.getAttribute(AuthInterceptor.AUTH_USER_ID_ATTR);
        String userId = request.getOrDefault("userId", authUserId);
        if (!authUserId.equals(userId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied."));
        }
        String roleId = request.getOrDefault("roleId", "role-frontend-engineer");

        Quiz quiz = assessmentService.generateDiagnosticQuiz(userId, roleId);
        return ResponseEntity.ok(quiz);
    }

    @PostMapping("/submit")
    public ResponseEntity<?> submitAssessment(
            @RequestBody QuizSubmission submission,
            HttpServletRequest httpRequest) {
        String authUserId = (String) httpRequest.getAttribute(AuthInterceptor.AUTH_USER_ID_ATTR);
        if (submission.getUserId() == null || submission.getUserId().isBlank()) {
            submission.setUserId(authUserId);
        } else if (!authUserId.equals(submission.getUserId())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied."));
        }
        QuizResult result = evaluationService.evaluateQuiz(submission);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/result/{quizId}")
    public ResponseEntity<?> getResult(
            @PathVariable String quizId,
            HttpServletRequest httpRequest) {
        String authUserId = (String) httpRequest.getAttribute(AuthInterceptor.AUTH_USER_ID_ATTR);
        QuizResult result = dataStore.getQuizResult(quizId);
        if (result == null) {
            return ResponseEntity.notFound().build();
        }
        if (result.getUserId() != null && !authUserId.equals(result.getUserId())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied."));
        }
        return ResponseEntity.ok(result);
    }
}
