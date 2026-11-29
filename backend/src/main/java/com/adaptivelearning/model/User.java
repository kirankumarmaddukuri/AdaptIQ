package com.adaptivelearning.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Document(collection = "users")
public class User {
    @Id
    private String id;
    private String email;
    private String displayName;

    @JsonIgnore
    private String password;

    @Transient
    private String authToken;

    private String roleId;
    private String roleName;
    private String overallLevel; // "UNASSESSED", "NOVICE", "INTERMEDIATE", "EXPERT"
    private Map<String, String> competencyLevels = new HashMap<>(); // Competency -> Level
    private Map<String, Integer> competencyScores = new HashMap<>(); // Competency -> Score (0-100)
    private Map<String, RoleProgress> roleProfiles = new HashMap<>(); // roleId -> per-role profile
    private List<AssessmentHistoryItem> assessmentHistory = new ArrayList<>();
    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();

    public User() {}

    public User(String id, String email, String displayName) {
        this.id = id;
        this.email = email;
        this.displayName = displayName;
        this.overallLevel = "UNASSESSED";
    }

    public static class RoleProgress {
        private String roleId;
        private String roleName;
        private String overallLevel;
        private Map<String, String> competencyLevels = new HashMap<>();
        private Map<String, Integer> competencyScores = new HashMap<>();
        private LocalDateTime lastAssessedAt = LocalDateTime.now();

        public RoleProgress() {}

        public RoleProgress(String roleId, String roleName, String overallLevel,
                            Map<String, String> competencyLevels, Map<String, Integer> competencyScores) {
            this.roleId = roleId;
            this.roleName = roleName;
            this.overallLevel = overallLevel;
            if (competencyLevels != null) this.competencyLevels = new HashMap<>(competencyLevels);
            if (competencyScores != null) this.competencyScores = new HashMap<>(competencyScores);
            this.lastAssessedAt = LocalDateTime.now();
        }

        public String getRoleId() { return roleId; }
        public void setRoleId(String roleId) { this.roleId = roleId; }

        public String getRoleName() { return roleName; }
        public void setRoleName(String roleName) { this.roleName = roleName; }

        public String getOverallLevel() { return overallLevel; }
        public void setOverallLevel(String overallLevel) { this.overallLevel = overallLevel; }

        public Map<String, String> getCompetencyLevels() { return competencyLevels; }
        public void setCompetencyLevels(Map<String, String> competencyLevels) { this.competencyLevels = competencyLevels; }

        public Map<String, Integer> getCompetencyScores() { return competencyScores; }
        public void setCompetencyScores(Map<String, Integer> competencyScores) { this.competencyScores = competencyScores; }

        public LocalDateTime getLastAssessedAt() { return lastAssessedAt; }
        public void setLastAssessedAt(LocalDateTime lastAssessedAt) { this.lastAssessedAt = lastAssessedAt; }
    }

    public static class AssessmentHistoryItem {
        private String quizId;
        private String roleId;
        private String roleName;
        private int overallScore;
        private String resultLevel;
        private int totalQuestions;
        private int correctAnswers;
        private Map<String, Integer> competencyScores = new HashMap<>();
        private List<QuizResult.QuestionReview> questionReviews = new ArrayList<>();
        private LocalDateTime takenAt = LocalDateTime.now();

        public AssessmentHistoryItem() {}

        public AssessmentHistoryItem(String quizId, String roleName, int overallScore, String resultLevel) {
            this.quizId = quizId;
            this.roleName = roleName;
            this.overallScore = overallScore;
            this.resultLevel = resultLevel;
        }

        public String getQuizId() { return quizId; }
        public void setQuizId(String quizId) { this.quizId = quizId; }
        public String getRoleId() { return roleId; }
        public void setRoleId(String roleId) { this.roleId = roleId; }
        public String getRoleName() { return roleName; }
        public void setRoleName(String roleName) { this.roleName = roleName; }
        public int getOverallScore() { return overallScore; }
        public void setOverallScore(int overallScore) { this.overallScore = overallScore; }
        public String getResultLevel() { return resultLevel; }
        public void setResultLevel(String resultLevel) { this.resultLevel = resultLevel; }
        public int getTotalQuestions() { return totalQuestions; }
        public void setTotalQuestions(int totalQuestions) { this.totalQuestions = totalQuestions; }
        public int getCorrectAnswers() { return correctAnswers; }
        public void setCorrectAnswers(int correctAnswers) { this.correctAnswers = correctAnswers; }
        public Map<String, Integer> getCompetencyScores() { return competencyScores; }
        public void setCompetencyScores(Map<String, Integer> competencyScores) { this.competencyScores = competencyScores; }
        public List<QuizResult.QuestionReview> getQuestionReviews() { return questionReviews; }
        public void setQuestionReviews(List<QuizResult.QuestionReview> questionReviews) { this.questionReviews = questionReviews; }
        public LocalDateTime getTakenAt() { return takenAt; }
        public void setTakenAt(LocalDateTime takenAt) { this.takenAt = takenAt; }
    }

    // Getters and Setters
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }

    @JsonIgnore
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public String getAuthToken() { return authToken; }
    public void setAuthToken(String authToken) { this.authToken = authToken; }

    public String getRoleId() { return roleId; }
    public void setRoleId(String roleId) { this.roleId = roleId; }

    public String getRoleName() { return roleName; }
    public void setRoleName(String roleName) { this.roleName = roleName; }

    public String getOverallLevel() { return overallLevel; }
    public void setOverallLevel(String overallLevel) { this.overallLevel = overallLevel; }

    public Map<String, String> getCompetencyLevels() { return competencyLevels; }
    public void setCompetencyLevels(Map<String, String> competencyLevels) { this.competencyLevels = competencyLevels; }

    public Map<String, Integer> getCompetencyScores() { return competencyScores; }
    public void setCompetencyScores(Map<String, Integer> competencyScores) { this.competencyScores = competencyScores; }

    public Map<String, RoleProgress> getRoleProfiles() { return roleProfiles; }
    public void setRoleProfiles(Map<String, RoleProgress> roleProfiles) { this.roleProfiles = roleProfiles; }

    public List<AssessmentHistoryItem> getAssessmentHistory() { return assessmentHistory; }
    public void setAssessmentHistory(List<AssessmentHistoryItem> assessmentHistory) { this.assessmentHistory = assessmentHistory; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
