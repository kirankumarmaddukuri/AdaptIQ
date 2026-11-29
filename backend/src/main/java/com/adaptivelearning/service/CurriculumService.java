package com.adaptivelearning.service;

import com.adaptivelearning.model.*;
import com.adaptivelearning.repository.DataStore;
import com.adaptivelearning.service.ai.AIGatewayService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class CurriculumService {

    private static final Logger logger = LoggerFactory.getLogger(CurriculumService.class);

    private final AIGatewayService aiGatewayService;
    private final DataStore dataStore;
    private final ObjectMapper objectMapper;

    public CurriculumService(AIGatewayService aiGatewayService, DataStore dataStore, ObjectMapper objectMapper) {
        this.aiGatewayService = aiGatewayService;
        this.dataStore = dataStore;
        this.objectMapper = objectMapper;
    }

    public LearningPath generatePersonalizedPath(String userId) {
        return generatePersonalizedPath(userId, null);
    }

    public LearningPath generatePersonalizedPath(String userId, String requestedRoleId) {
        User user = dataStore.getUser(userId);
        if (user == null) {
            throw new IllegalArgumentException("User not found: " + userId);
        }

        String targetRoleId = (requestedRoleId != null && !requestedRoleId.isBlank())
                ? requestedRoleId
                : user.getRoleId();

        Role role = targetRoleId != null ? dataStore.getRole(targetRoleId) : null;
        if (role == null) {
            throw new IllegalArgumentException("A valid career role is required to generate a learning path.");
        }

        LearningPath previousPath = dataStore.getLearningPathByUserIdAndRole(user.getId(), role.getId());

        // Resolve role-specific level & scores so multi-role switching never bleeds across roles
        User.RoleProgress roleProfile = user.getRoleProfiles() != null
                ? user.getRoleProfiles().get(role.getId())
                : null;
        String overallLevel = roleProfile != null && roleProfile.getOverallLevel() != null
                ? roleProfile.getOverallLevel()
                : (Objects.equals(role.getId(), user.getRoleId()) && user.getOverallLevel() != null
                        ? user.getOverallLevel()
                        : "NOVICE");
        Map<String, String> compLevels = roleProfile != null
                ? roleProfile.getCompetencyLevels()
                : (Objects.equals(role.getId(), user.getRoleId()) ? user.getCompetencyLevels() : Map.of());
        Map<String, Integer> compScores = roleProfile != null
                ? roleProfile.getCompetencyScores()
                : (Objects.equals(role.getId(), user.getRoleId()) ? user.getCompetencyScores() : Map.of());

        // Keep active role aligned with the generated curriculum
        if (!Objects.equals(user.getRoleId(), role.getId())) {
            user.setRoleId(role.getId());
            user.setRoleName(role.getName());
            user.setOverallLevel(overallLevel);
            user.getCompetencyLevels().clear();
            user.getCompetencyLevels().putAll(compLevels);
            user.getCompetencyScores().clear();
            user.getCompetencyScores().putAll(compScores);
            dataStore.saveUser(user);
        }

        String pathId = previousPath != null && previousPath.getId() != null
                ? previousPath.getId()
                : "path-" + UUID.randomUUID().toString().substring(0, 8);
        LearningPath path = new LearningPath();
        path.setId(pathId);
        path.setUserId(user.getId());
        path.setRoleId(role.getId());
        path.setRoleName(role.getName());
        path.setLearnerOverallLevel(overallLevel);

        List<LearningModule> modules = null;

        try {
            modules = generateModulesWithAI(role, overallLevel, compLevels, compScores);
        } catch (Exception e) {
            logger.warn("AI curriculum generation failed: {}. Generating adaptive fallback path.", e.getMessage());
        }

        if (modules == null || modules.isEmpty()) {
            modules = generateFallbackModules(role, overallLevel);
        }

        applyExistingProgress(modules, previousPath, role);

        path.setModules(modules);
        path.setTotalModules(modules.size());
        int completedCount = (int) modules.stream().filter(m -> "COMPLETED".equalsIgnoreCase(m.getStatus())).count();
        path.setCompletedModules(completedCount);
        path.setProgressPercentage((int) Math.round(100.0 * completedCount / Math.max(1, modules.size())));
        path.setPathSummary(String.format(
                "Tailored roadmap for %s level in %s. Curriculum weighted towards competencies requiring reinforcement.",
                path.getLearnerOverallLevel(), role.getName()
        ));

        dataStore.saveLearningPath(path);
        return path;
    }

    private List<LearningModule> generateModulesWithAI(
            Role role,
            String overallLevel,
            Map<String, String> compLevels,
            Map<String, Integer> compScores) {
        String levelsStr = compLevels != null ? compLevels.toString() : "{}";
        String scoresStr = compScores != null ? compScores.toString() : "{}";
        String targetLevel = resolveModuleLevel(overallLevel, null);
        List<String> roleCompetencies = role.getCompetencies() == null ? List.of() : role.getCompetencies();
        int minimumModules = roleCompetencies.size();
        int maximumModules = Math.min(5, minimumModules + 1);
        String competencyScope = roleCompetencies.stream().map(name -> {
            Competency competency = dataStore.getCompetencies().get(name);
            return competency == null ? "- " + name : "- " + name + ": " + competency.getDescription()
                    + " Benchmarks by level: " + competency.getBenchmarks();
        }).reduce((left, right) -> left + "\n" + right).orElse("(No competencies configured)");

        String prompt = String.format("""
            You are a Lead Curriculum Architect at a top tech company.
            Design a personalized micro-learning roadmap of %d to %d focused modules for this employee.
            Role: %s
            Role description and work domain: %s
            Allowed role competencies and their exact scopes:
            %s
            Assessed Overall Level: %s
            Competency Scores: %s
            Competency Levels: %s
            
            MANDATORY LEVEL REQUIREMENT:
            The learner's current assessed level is "%s".
            EVERY single module in this roadmap MUST strictly have "level": "%s".
            Do NOT create modules of any other level. If the learner is NOVICE, all modules MUST be NOVICE.
            
            ROLE RELEVANCE REQUIREMENTS:
            1. Use only the exact competency names listed above; every listed competency must appear at least once.
            2. Titles, descriptions, and objectives must teach that competency as it is used in the named role. Do not borrow curricula from another career track.
            3. If a competency has no score, treat it as an unassessed role skill and teach a relevant foundation; do not substitute another competency.
            4. Prioritize an extra module on the lowest-scoring competency when the roadmap has an additional slot.
            5. Each module must be a concise micro-learning unit (10-25 minutes), with 2-4 specific objectives.
            6. Return strict JSON array matching this schema:
            [
              {
                "id": "mod-1",
                "title": "Module Title",
                "description": "Short 2-sentence summary of practical takeaways",
                "competency": "Exact Competency Name",
                "level": "%s",
                "estimatedMinutes": 15,
                "learningObjectives": [
                  "Objective 1",
                  "Objective 2",
                  "Objective 3"
                ]
              }
            ]
            Return only valid JSON array.
            """, minimumModules, maximumModules, role.getName(), role.getDescription(), competencyScope,
                targetLevel, scoresStr, levelsStr, targetLevel, targetLevel, targetLevel);

        String response = aiGatewayService.generateContent("You strictly output valid JSON arrays representing curriculum roadmaps.", prompt);
        String json = aiGatewayService.extractJson(response);

        if (json != null && !json.isBlank()) {
            try {
                List<LearningModule> list = objectMapper.readValue(json, new TypeReference<List<LearningModule>>() {});
                if (list != null && list.size() >= minimumModules && list.size() <= maximumModules) {
                    Set<String> allowed = new HashSet<>(roleCompetencies);
                    Set<String> covered = new HashSet<>();
                    for (LearningModule m : list) {
                        String canonicalCompetency = roleCompetencies.stream()
                                .filter(name -> name.equalsIgnoreCase(m.getCompetency() == null ? "" : m.getCompetency().trim()))
                                .findFirst().orElse(null);
                        if (canonicalCompetency == null || m.getTitle() == null || m.getTitle().isBlank()
                                || m.getDescription() == null || m.getDescription().isBlank()
                                || m.getLearningObjectives() == null || m.getLearningObjectives().size() < 2) {
                            logger.warn("Rejected AI curriculum for role {} because a module was out of scope or incomplete.", role.getId());
                            return null;
                        }
                        m.setCompetency(canonicalCompetency);
                        covered.add(canonicalCompetency);
                        m.setId("mod-" + UUID.randomUUID().toString().substring(0, 8));
                        m.setLevel(targetLevel);
                    }
                    if (covered.containsAll(allowed)) return list;
                    logger.warn("Rejected AI curriculum for role {} because it omitted one or more role competencies.", role.getId());
                }
            } catch (Exception e) {
                logger.warn("Failed to parse AI curriculum JSON: {}", e.getMessage());
            }
        }
        return null;
    }

    private List<LearningModule> generateFallbackModules(Role role, String overallLevel) {
        List<LearningModule> modules = new ArrayList<>();
        List<String> comps = role.getCompetencies();

        String targetLevel = resolveModuleLevel(overallLevel, null);

        for (String comp : comps) {
            LearningModule m = new LearningModule();
            m.setId("mod-" + UUID.randomUUID().toString().substring(0, 8));
            m.setCompetency(comp);
            m.setLevel(targetLevel);
            m.setEstimatedMinutes(15);

            if ("role-security-engineer".equals(role.getId())) {
                setSecurityFallback(m, comp);
            } else if (comp.contains("HTML") || comp.contains("CSS")) {
                m.setTitle("Modern CSS Architecture & Responsive Layout Systems");
                m.setDescription("Master modern Flexbox, Grid auto-placement mechanics, and CSS custom property design tokens.");
                m.setLearningObjectives(List.of(
                        "Understand Grid template repeat and auto-fit syntax",
                        "Build resilient responsive components without fragile media queries",
                        "Implement fluid typography and spacing tokens"
                ));
            } else if (comp.contains("JavaScript") || comp.contains("TypeScript")) {
                m.setTitle("Mastering Asynchronous JavaScript & Modern Event Loop");
                m.setDescription("Demystify promises, async/await microtask queues, closure memory leaks, and TypeScript strict types.");
                m.setLearningObjectives(List.of(
                        "Trace Macrotask vs Microtask execution in the JS runtime",
                        "Handle asynchronous race conditions cleanly with AbortController",
                        "Design reusable TypeScript generic utility interfaces"
                ));
            } else if (comp.contains("React")) {
                m.setTitle("React Component Performance & State Synchronization");
                m.setDescription("Deep dive into React reconciliation, hooks dependency hygiene, and optimal state lifecycles.");
                m.setLearningObjectives(List.of(
                        "Prevent unnecessary re-renders with strategic memoization",
                        "Implement custom reducer hooks for predictable state machines",
                        "Structure contextual data trees without performance penalties"
                ));
            } else if (comp.contains("Performance") || comp.contains("Vitals")) {
                m.setTitle("Optimizing Core Web Vitals (LCP, CLS, and INP)");
                m.setDescription("Audit and eliminate web bottlenecks to achieve 90+ Lighthouse performance benchmarks in production.");
                m.setLearningObjectives(List.of(
                        "Identify and optimize Largest Contentful Paint critical paths",
                        "Eliminate Cumulative Layout Shift through aspect-ratio bounding boxes",
                        "Profile and fix Interaction to Next Paint long tasks"
                ));
            } else if (comp.contains("SQL") || comp.contains("Data Modeling")) {
                m.setTitle("Relational & Dimensional Data Modeling with SQL");
                m.setDescription("Design normalized schemas, star schemas, window-function analytics, and index-backed query plans.");
                m.setLearningObjectives(List.of(
                        "Separate fact and dimension tables for analytical workloads",
                        "Write window functions for ranking and rolling aggregations",
                        "Analyze execution plans and select effective composite indexes"
                ));
            } else if (comp.contains("ETL") || comp.contains("Data Pipelines")) {
                m.setTitle("Idempotent ETL & Resilient Data Pipeline Orchestration");
                m.setDescription("Build reliable incremental batch and streaming pipelines with validation checks, retries, and backfills.");
                m.setLearningObjectives(List.of(
                        "Implement idempotent upserts with stable business keys",
                        "Handle late-arriving records and dead-letter queues safely",
                        "Automate schema and row-count quality gates across stages"
                ));
            } else if (comp.contains("Snowflake") || comp.contains("Cloud Data Warehousing")) {
                m.setTitle("Snowflake Architecture, Virtual Warehouses & Cost Control");
                m.setDescription("Configure compute/storage separation, staged data loading, clustering keys, and resource monitors.");
                m.setLearningObjectives(List.of(
                        "Right-size virtual warehouses and isolate BI vs ETL workloads",
                        "Load semi-structured and columnar data cleanly via stages",
                        "Use clustering, time travel, and resource monitors effectively"
                ));
            } else if (comp.contains("Power BI") || comp.contains("Analytics")) {
                m.setTitle("Power BI Semantic Models & DAX Evaluation Context");
                m.setDescription("Build performant star-schema semantic models, accurate DAX measures, and row-level security policies.");
                m.setLearningObjectives(List.of(
                        "Reason clearly about filter context vs row context in DAX",
                        "Avoid bidirectional relationship pitfalls in star schemas",
                        "Configure incremental refresh and row-level security roles"
                ));
            } else if (comp.contains("Cloud") || comp.contains("Microservices")) {
                m.setTitle("Resilient Microservices Architecture & Fault Tolerance");
                m.setDescription("Design stateless, scalable APIs with circuit breaking, rate limiting, and robust health checks.");
                m.setLearningObjectives(List.of(
                        "Implement Circuit Breaker and Retry with exponential backoff",
                        "Enforce stateless JWT security validation",
                        "Structure Dockerized container deployments with zero-downtime health probes"
                ));
            } else {
                m.setTitle("Enterprise LLM Orchestration & Prompt System Design");
                m.setDescription("Build context-grounded AI applications using structured outputs, few-shot prompts, and token safety.");
                m.setLearningObjectives(List.of(
                        "Enforce reliable JSON schemas from frontier LLMs",
                        "Engineer system instructions with deterministic guardrails",
                        "Minimize latency and token cost using dynamic context windows"
                ));
            }

            modules.add(m);
            if (modules.size() >= 5) break;
        }

        return modules;
    }

    private void setSecurityFallback(LearningModule module, String competency) {
        switch (competency) {
            case "Application Security & OWASP" -> {
                module.setTitle("Threat Modeling and OWASP API Defense");
                module.setDescription("Identify injection, broken access control, and unsafe input paths, then apply validation and authorization controls to a realistic service.");
                module.setLearningObjectives(List.of("Map a request flow to trust boundaries and likely OWASP risks", "Apply input validation, output encoding, and authorization checks", "Create focused security tests for abuse cases"));
            }
            case "Identity & Access Management" -> {
                module.setTitle("OAuth2, JWT Validation, and Least-Privilege Access");
                module.setDescription("Harden authentication and authorization flows with safe token validation, scoped permissions, and protected secret handling.");
                module.setLearningObjectives(List.of("Distinguish authentication from authorization in an API", "Validate token issuer, audience, expiry, and signature", "Apply least privilege and safe credential rotation"));
            }
            case "Cloud Security & Infrastructure" -> {
                module.setTitle("Cloud Infrastructure Hardening and Incident Readiness");
                module.setDescription("Reduce cloud attack surface through network boundaries, encryption, resource hardening, monitoring, and practical incident response.");
                module.setLearningObjectives(List.of("Find risky public exposure and excessive cloud permissions", "Apply network segmentation and encryption controls", "Triage a cloud security alert and contain the affected resource"));
            }
            case "AI Security & LLM Threat Defense" -> {
                module.setTitle("Prompt Injection, Data Leakage, and AI Agent Controls");
                module.setDescription("Threat-model LLM features and defend prompts, retrieval data, and tools against injection, exfiltration, and unsafe actions.");
                module.setLearningObjectives(List.of("Identify prompt injection paths in user input and retrieved content", "Constrain agent tools and prevent secrets from entering model context", "Evaluate LLM defenses with adversarial test cases"));
            }
            default -> {
                module.setTitle("Security Engineering Foundations for " + competency);
                module.setDescription("Apply security engineering principles to " + competency + " through threat analysis, risk reduction, and practical validation.");
                module.setLearningObjectives(List.of("Identify trust boundaries and likely threats", "Apply role-appropriate preventative controls", "Validate the controls with a focused security test"));
            }
        }
    }

    private void applyExistingProgress(List<LearningModule> modules, LearningPath previousPath, Role role) {
        Map<String, String> legacySecurityCompetencies = Map.of(
                "Cloud APIs & Microservices", "Identity & Access Management",
                "JavaScript & TypeScript", "Application Security & OWASP",
                "AI Engineering & LLM Integration", "AI Security & LLM Threat Defense"
        );
        Map<String, LearningModule> completedByCompetency = new HashMap<>();
        if (previousPath != null && previousPath.getModules() != null) {
            for (LearningModule oldModule : previousPath.getModules()) {
                if (!"COMPLETED".equalsIgnoreCase(oldModule.getStatus())) continue;
                String competency = oldModule.getCompetency();
                if ("role-security-engineer".equals(role.getId())) {
                    competency = legacySecurityCompetencies.getOrDefault(competency, competency);
                }
                if (competency != null) {
                    completedByCompetency.putIfAbsent(competency, oldModule);
                }
            }
        }

        // Keep completed skills at the front after a curriculum refresh so the
        // remaining AVAILABLE/LOCKED sequence still follows the module order.
        modules.sort(Comparator.comparing(module -> !completedByCompetency.containsKey(module.getCompetency())));

        boolean availableAssigned = false;
        for (int i = 0; i < modules.size(); i++) {
            LearningModule module = modules.get(i);
            module.setOrderIndex(i + 1);
            LearningModule prior = completedByCompetency.remove(module.getCompetency());
            if (prior != null) {
                module.setStatus("COMPLETED");
                module.setCompletedAt(prior.getCompletedAt());
            } else if (!availableAssigned) {
                module.setStatus("AVAILABLE");
                availableAssigned = true;
            } else {
                module.setStatus("LOCKED");
            }
        }
    }

    private String resolveModuleLevel(String overallLevel, String competencyLevel) {
        String overall = normalizeLevel(overallLevel);
        if ("UNASSESSED".equals(overall)) {
            return "NOVICE";
        }
        return overall;
    }

    private String normalizeLevel(String level) {
        if ("EXPERT".equalsIgnoreCase(level)) return "EXPERT";
        if ("INTERMEDIATE".equalsIgnoreCase(level)) return "INTERMEDIATE";
        if ("NOVICE".equalsIgnoreCase(level)) return "NOVICE";
        return "UNASSESSED";
    }

    public LearningPath getPathForUser(String userId) {
        return getPathForUser(userId, null);
    }

    public LearningPath getPathForUser(String userId, String requestedRoleId) {
        User user = dataStore.getUser(userId);
        String targetRoleId = (requestedRoleId != null && !requestedRoleId.isBlank())
                ? requestedRoleId
                : (user != null ? user.getRoleId() : null);

        Role role = targetRoleId == null ? null : dataStore.getRole(targetRoleId);
        if (targetRoleId != null && role == null) {
            throw new IllegalArgumentException("Unknown career role: " + targetRoleId);
        }

        LearningPath path = targetRoleId != null
                ? dataStore.getLearningPathByUserIdAndRole(userId, targetRoleId)
                : dataStore.getLearningPathByUserId(userId);

        boolean hasOutOfRoleModules = path != null && role != null && (path.getModules() == null
                || path.getModules().isEmpty()
                || path.getModules().stream().anyMatch(module -> !role.getCompetencies().contains(module.getCompetency())));
        if (path == null || hasOutOfRoleModules) {
            if (hasOutOfRoleModules) {
                logger.info("Regenerating stale {} curriculum for user {} while preserving completed competency progress.", role.getName(), userId);
            }
            path = generatePersonalizedPath(userId, targetRoleId);
        } else {
            // Align uncompleted modules with this specific role's assessed level
            User.RoleProgress roleProfile = (user != null && user.getRoleProfiles() != null && targetRoleId != null)
                    ? user.getRoleProfiles().get(targetRoleId)
                    : null;
            String roleLevel = roleProfile != null && roleProfile.getOverallLevel() != null
                    ? roleProfile.getOverallLevel()
                    : path.getLearnerOverallLevel();
            String targetLevel = (roleLevel != null && !"UNASSESSED".equalsIgnoreCase(roleLevel))
                    ? roleLevel
                    : "NOVICE";
            boolean modified = false;
            for (LearningModule m : path.getModules()) {
                if (!targetLevel.equalsIgnoreCase(m.getLevel()) && !"COMPLETED".equalsIgnoreCase(m.getStatus())) {
                    m.setLevel(targetLevel);
                    m.setContent(null); // Clear cached content so it re-synthesizes for targetLevel
                    dataStore.saveModule(m);
                    modified = true;
                }
            }
            if (modified) {
                dataStore.saveLearningPath(path);
            }
        }
        return path;
    }

    public List<LearningPath> getAllPathsForUser(String userId) {
        return dataStore.getLearningPathsByUserId(userId);
    }
}
