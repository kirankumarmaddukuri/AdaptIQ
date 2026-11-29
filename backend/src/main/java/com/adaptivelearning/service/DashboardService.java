package com.adaptivelearning.service;

import com.adaptivelearning.model.*;
import com.adaptivelearning.repository.DataStore;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;

@Service
public class DashboardService {

    private final DataStore dataStore;

    public DashboardService(DataStore dataStore) {
        this.dataStore = dataStore;
    }

    public DashboardStats getDashboardData(String userId) {
        return getDashboardData(userId, null);
    }

    public DashboardStats getDashboardData(String userId, String requestedRoleId) {
        User user = userId != null ? dataStore.getUser(userId) : null;
        if (user == null && !dataStore.getUsers().isEmpty()) {
            user = dataStore.getUser("user-demo-1");
            if (user == null) {
                user = dataStore.getUsers().values().iterator().next();
            }
        }
        if (user == null) {
            user = new User(userId != null ? userId : "user-demo-1", "demo@adaptiq.io", "Learner");
            user.setRoleId("role-frontend-engineer");
            user.setRoleName("Frontend Architect");
            dataStore.saveUser(user);
        }

        String activeRoleId = (requestedRoleId != null && !requestedRoleId.isBlank())
                ? requestedRoleId
                : user.getRoleId();

        User.RoleProgress activeProfile = activeRoleId != null && user.getRoleProfiles() != null
                ? user.getRoleProfiles().get(activeRoleId)
                : null;

        Role activeRole = activeRoleId != null ? dataStore.getRole(activeRoleId) : null;
        String activeRoleName = activeProfile != null && activeProfile.getRoleName() != null
                ? activeProfile.getRoleName()
                : (activeRole != null ? activeRole.getName() : (user.getRoleName() != null ? user.getRoleName() : "Software Engineer"));

        String overallLevel;
        Map<String, Integer> radarScores;
        Map<String, String> compLevels;
        if (activeProfile != null) {
            overallLevel = activeProfile.getOverallLevel() != null ? activeProfile.getOverallLevel() : "UNASSESSED";
            radarScores = new HashMap<>(activeProfile.getCompetencyScores());
            compLevels = new HashMap<>(activeProfile.getCompetencyLevels());
        } else if (Objects.equals(activeRoleId, user.getRoleId())) {
            overallLevel = user.getOverallLevel() != null ? user.getOverallLevel() : "UNASSESSED";
            radarScores = new HashMap<>(user.getCompetencyScores());
            compLevels = new HashMap<>(user.getCompetencyLevels());
        } else {
            overallLevel = "UNASSESSED";
            radarScores = new HashMap<>();
            compLevels = new HashMap<>();
        }

        DashboardStats stats = new DashboardStats();
        stats.setUserId(user.getId());
        stats.setDisplayName(user.getDisplayName());
        stats.setRoleId(activeRoleId);
        stats.setRoleName(activeRoleName);
        stats.setOverallLevel(overallLevel);

        if (activeRole != null && !"UNASSESSED".equalsIgnoreCase(overallLevel)) {
            for (String comp : activeRole.getCompetencies()) {
                radarScores.putIfAbsent(comp, 0);
                compLevels.putIfAbsent(comp, "NOVICE");
            }
        }

        stats.setCompetencyRadarScores(radarScores);
        stats.setCompetencyLevels(compLevels);
        stats.setBaselineCompetencyScores(getBaselineScores(user, activeRoleId));

        // Active learning path metrics
        LearningPath activePath = activeRoleId != null
                ? dataStore.getLearningPathByUserIdAndRole(user.getId(), activeRoleId)
                : dataStore.getLearningPathByUserId(user.getId());
        if (activePath != null) {
            stats.setHasLearningPath(true);
            stats.setTotalModulesCount(activePath.getTotalModules());
            stats.setCompletedModulesCount(activePath.getCompletedModules());
            stats.setOverallProgressPercentage(activePath.getProgressPercentage());

            List<LearningModule> upcoming = new ArrayList<>();
            for (LearningModule m : activePath.getModules()) {
                if (!"COMPLETED".equalsIgnoreCase(m.getStatus())) {
                    upcoming.add(m);
                }
            }
            stats.setUpcomingModules(upcoming);
        } else {
            stats.setHasLearningPath(false);
            stats.setTotalModulesCount(0);
            stats.setCompletedModulesCount(0);
            stats.setOverallProgressPercentage(0);
            stats.setUpcomingModules(List.of());
        }

        // All role tracks (saved profiles, generated paths, and assessment history)
        List<LearningPath> allPaths = dataStore.getLearningPathsByUserId(user.getId());
        stats.setRoleTracks(buildRoleTracks(user, allPaths));

        // Progress records & consistent cross-role XP
        List<ProgressRecord> history = dataStore.getProgressForUser(user.getId());
        stats.setRecentActivity(history);
        stats.setAssessmentHistory(user.getAssessmentHistory());

        int totalCompletedAcrossPaths = allPaths.stream()
                .mapToInt(LearningPath::getCompletedModules)
                .sum();
        int completedForXp = Math.max(totalCompletedAcrossPaths, history != null ? history.size() : 0);
        int points = completedForXp * 150 + user.getAssessmentHistory().size() * 300;
        stats.setSkillPoints(points);
        stats.setLearningStreakDays(calculateLearningStreak(user, history));

        return stats;
    }

    private Map<String, Integer> getBaselineScores(User user, String roleId) {
        if (user.getAssessmentHistory() == null) return Map.of();
        return user.getAssessmentHistory().stream()
                .filter(item -> Objects.equals(roleId, item.getRoleId()))
                .min(Comparator.comparing(
                        User.AssessmentHistoryItem::getTakenAt,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .map(this::scoresFromAssessment)
                .orElse(Map.of());
    }

    private Map<String, Integer> scoresFromAssessment(User.AssessmentHistoryItem assessment) {
        if (assessment.getCompetencyScores() != null && !assessment.getCompetencyScores().isEmpty()) {
            return new HashMap<>(assessment.getCompetencyScores());
        }
        Map<String, int[]> counts = new HashMap<>();
        if (assessment.getQuestionReviews() != null) {
            for (QuizResult.QuestionReview review : assessment.getQuestionReviews()) {
                if (review.getCompetency() == null) continue;
                int[] count = counts.computeIfAbsent(review.getCompetency(), ignored -> new int[2]);
                count[1]++;
                if (review.isCorrect()) count[0]++;
            }
        }
        Map<String, Integer> scores = new HashMap<>();
        counts.forEach((competency, count) -> scores.put(competency,
                (int) Math.round(100.0 * count[0] / count[1])));
        return scores;
    }

    private List<DashboardStats.RoleTrackSummary> buildRoleTracks(User user, List<LearningPath> allPaths) {
        Map<String, DashboardStats.RoleTrackSummary> tracks = new LinkedHashMap<>();

        if (user.getRoleProfiles() != null) {
            for (User.RoleProgress rp : user.getRoleProfiles().values()) {
                if (rp.getRoleId() == null) continue;
                DashboardStats.RoleTrackSummary summary = tracks.computeIfAbsent(rp.getRoleId(), k -> new DashboardStats.RoleTrackSummary());
                summary.setRoleId(rp.getRoleId());
                summary.setRoleName(rp.getRoleName());
                summary.setOverallLevel(rp.getOverallLevel());
            }
        }

        for (LearningPath lp : allPaths) {
            if (lp.getRoleId() == null) continue;
            DashboardStats.RoleTrackSummary summary = tracks.computeIfAbsent(lp.getRoleId(), k -> new DashboardStats.RoleTrackSummary());
            summary.setRoleId(lp.getRoleId());
            if (summary.getRoleName() == null) summary.setRoleName(lp.getRoleName());
            if (summary.getOverallLevel() == null) summary.setOverallLevel(lp.getLearnerOverallLevel());
            summary.setHasLearningPath(true);
            summary.setCompletedModules(lp.getCompletedModules());
            summary.setTotalModules(lp.getTotalModules());
            summary.setProgressPercentage(lp.getProgressPercentage());
        }

        if (user.getAssessmentHistory() != null) {
            for (User.AssessmentHistoryItem item : user.getAssessmentHistory()) {
                String resolvedRoleId = item.getRoleId() != null ? item.getRoleId() : resolveRoleIdByName(item.getRoleName());
                if (resolvedRoleId == null) continue;
                DashboardStats.RoleTrackSummary summary = tracks.computeIfAbsent(resolvedRoleId, k -> new DashboardStats.RoleTrackSummary());
                summary.setRoleId(resolvedRoleId);
                if (summary.getRoleName() == null) summary.setRoleName(item.getRoleName());
                if (summary.getOverallLevel() == null) summary.setOverallLevel(item.getResultLevel());
                summary.setLatestQuizId(item.getQuizId());
                summary.setLatestScore(item.getOverallScore());
            }
        }

        return new ArrayList<>(tracks.values());
    }

    private String resolveRoleIdByName(String roleName) {
        if (roleName == null) return null;
        return dataStore.getRoles().values().stream()
                .filter(r -> roleName.equalsIgnoreCase(r.getName()))
                .map(Role::getId)
                .findFirst()
                .orElse(null);
    }

    /**
     * Calculates the daily learning streak based on distinct consecutive active calendar days.
     * Completing multiple modules or assessments on the same day counts as 1 active day.
     */
    private int calculateLearningStreak(User user, List<ProgressRecord> history) {
        Set<LocalDate> activeDates = new HashSet<>();

        if (history != null) {
            for (ProgressRecord pr : history) {
                if (pr.getCompletedAt() != null) {
                    activeDates.add(pr.getCompletedAt().toLocalDate());
                }
            }
        }

        if (user.getAssessmentHistory() != null) {
            for (User.AssessmentHistoryItem ah : user.getAssessmentHistory()) {
                if (ah.getTakenAt() != null) {
                    activeDates.add(ah.getTakenAt().toLocalDate());
                }
            }
        }

        if (activeDates.isEmpty()) {
            return 0;
        }

        LocalDate today = LocalDate.now();
        LocalDate yesterday = today.minusDays(1);

        LocalDate checkDate;
        if (activeDates.contains(today)) {
            checkDate = today;
        } else if (activeDates.contains(yesterday)) {
            checkDate = yesterday;
        } else {
            return 0;
        }

        int streak = 0;
        while (activeDates.contains(checkDate)) {
            streak++;
            checkDate = checkDate.minusDays(1);
        }

        return streak;
    }
}
