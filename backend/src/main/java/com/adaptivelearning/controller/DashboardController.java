package com.adaptivelearning.controller;

import com.adaptivelearning.config.AuthInterceptor;
import com.adaptivelearning.model.DashboardStats;
import com.adaptivelearning.service.DashboardService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping({"/api/dashboard", "/api/dashboards"})
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping({"", "/"})
    public ResponseEntity<?> getDefaultDashboard(
            @RequestParam(required = false) String userId,
            @RequestParam(required = false) String roleId,
            HttpServletRequest httpRequest) {
        String authUserId = (String) httpRequest.getAttribute(AuthInterceptor.AUTH_USER_ID_ATTR);
        String targetId = (userId != null && !userId.isBlank()) ? userId : authUserId;
        if (!authUserId.equals(targetId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied."));
        }
        DashboardStats stats = dashboardService.getDashboardData(targetId, roleId);
        return ResponseEntity.ok(stats);
    }

    @GetMapping("/{userId}")
    public ResponseEntity<?> getDashboard(
            @PathVariable String userId,
            @RequestParam(required = false) String roleId,
            HttpServletRequest httpRequest) {
        String authUserId = (String) httpRequest.getAttribute(AuthInterceptor.AUTH_USER_ID_ATTR);
        if (!authUserId.equals(userId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied."));
        }
        DashboardStats stats = dashboardService.getDashboardData(userId, roleId);
        return ResponseEntity.ok(stats);
    }
}
