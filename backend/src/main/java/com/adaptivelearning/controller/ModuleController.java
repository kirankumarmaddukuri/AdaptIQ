package com.adaptivelearning.controller;

import com.adaptivelearning.config.AuthInterceptor;
import com.adaptivelearning.model.LearningModule;
import com.adaptivelearning.model.LearningPath;
import com.adaptivelearning.model.ChatMessage;
import com.adaptivelearning.repository.DataStore;
import com.adaptivelearning.service.ContentSynthesisService;
import com.adaptivelearning.service.ModuleChatService;
import com.adaptivelearning.service.ProgressService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping({"/api/modules", "/api/module"})
public class ModuleController {

    private final ContentSynthesisService contentSynthesisService;
    private final ProgressService progressService;
    private final DataStore dataStore;
    private final ModuleChatService moduleChatService;

    public ModuleController(ContentSynthesisService contentSynthesisService, ProgressService progressService, DataStore dataStore, ModuleChatService moduleChatService) {
        this.contentSynthesisService = contentSynthesisService;
        this.progressService = progressService;
        this.dataStore = dataStore;
        this.moduleChatService = moduleChatService;
    }

    @GetMapping
    public ResponseEntity<List<LearningModule>> getAllModules(HttpServletRequest httpRequest) {
        String authUserId = (String) httpRequest.getAttribute(AuthInterceptor.AUTH_USER_ID_ATTR);
        List<LearningModule> userModules = dataStore.getLearningPathsByUserId(authUserId).stream()
                .flatMap(lp -> lp.getModules().stream())
                .toList();
        return ResponseEntity.ok(userModules);
    }

    @GetMapping("/{moduleId}")
    public ResponseEntity<?> getModule(@PathVariable String moduleId, HttpServletRequest httpRequest) {
        String authUserId = (String) httpRequest.getAttribute(AuthInterceptor.AUTH_USER_ID_ATTR);
        if (!userOwnsModule(authUserId, moduleId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied."));
        }
        try {
            LearningModule module = contentSynthesisService.synthesizeModuleContent(moduleId);
            return ResponseEntity.ok(module);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of(
                    "status", 404,
                    "error", "Not Found",
                    "message", e.getMessage()
            ));
        }
    }

    @PostMapping("/{moduleId}/regenerate")
    public ResponseEntity<?> regenerateModule(@PathVariable String moduleId, HttpServletRequest httpRequest) {
        String authUserId = (String) httpRequest.getAttribute(AuthInterceptor.AUTH_USER_ID_ATTR);
        if (!userOwnsModule(authUserId, moduleId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied."));
        }
        try {
            return ResponseEntity.ok(contentSynthesisService.regenerateModuleContent(moduleId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/{moduleId}/chat")
    public ResponseEntity<?> getChatHistory(@PathVariable String moduleId, HttpServletRequest httpRequest) {
        String authUserId = (String) httpRequest.getAttribute(AuthInterceptor.AUTH_USER_ID_ATTR);
        if (!userOwnsModule(authUserId, moduleId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied."));
        }
        return ResponseEntity.ok(moduleChatService.getHistory(authUserId, moduleId));
    }

    @PostMapping("/{moduleId}/chat")
    public ResponseEntity<?> chat(@PathVariable String moduleId, @RequestBody Map<String, String> payload,
                                  HttpServletRequest httpRequest) {
        String authUserId = (String) httpRequest.getAttribute(AuthInterceptor.AUTH_USER_ID_ATTR);
        if (!userOwnsModule(authUserId, moduleId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied."));
        }
        LearningModule module = contentSynthesisService.synthesizeModuleContent(moduleId);
        try {
            List<ChatMessage> messages = moduleChatService.ask(authUserId, module, payload.get("message"));
            return ResponseEntity.ok(Map.of("messages", messages));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/{moduleId}/complete")
    public ResponseEntity<Map<String, Object>> completeModule(
            @PathVariable String moduleId,
            @RequestBody Map<String, Object> payload,
            HttpServletRequest httpRequest) {
        String authUserId = (String) httpRequest.getAttribute(AuthInterceptor.AUTH_USER_ID_ATTR);
        String userId = (String) payload.getOrDefault("userId", authUserId);
        if (!authUserId.equals(userId) || !userOwnsModule(authUserId, moduleId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                    "success", false,
                    "message", "Access denied."
            ));
        }
        int answerIndex = payload.containsKey("exerciseAnswerIndex") && payload.get("exerciseAnswerIndex") != null
                ? ((Number) payload.get("exerciseAnswerIndex")).intValue()
                : -1;
        int timeSpent = ((Number) payload.getOrDefault("timeSpentSeconds", 120)).intValue();

        try {
            Map<String, Object> result = progressService.completeModule(userId, moduleId, answerIndex, timeSpent);
            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", e.getMessage()
            ));
        }
    }

    private boolean userOwnsModule(String userId, String moduleId) {
        for (LearningPath lp : dataStore.getLearningPathsByUserId(userId)) {
            if (lp.getModules() != null && lp.getModules().stream().anyMatch(m -> moduleId.equals(m.getId()))) {
                return true;
            }
        }
        return false;
    }
}
