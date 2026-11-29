package com.adaptivelearning.service;

import com.adaptivelearning.model.ChatMessage;
import com.adaptivelearning.model.LearningModule;
import com.adaptivelearning.model.User;
import com.adaptivelearning.repository.ChatMessageRepository;
import com.adaptivelearning.repository.DataStore;
import com.adaptivelearning.service.ai.AIGatewayService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class ModuleChatService {
    private static final Logger logger = LoggerFactory.getLogger(ModuleChatService.class);
    private final ChatMessageRepository chatMessageRepository;
    private final DataStore dataStore;
    private final AIGatewayService aiGatewayService;
    private final ConcurrentHashMap<String, List<ChatMessage>> fallbackMessages = new ConcurrentHashMap<>();

    public ModuleChatService(ChatMessageRepository chatMessageRepository, DataStore dataStore, AIGatewayService aiGatewayService) {
        this.chatMessageRepository = chatMessageRepository;
        this.dataStore = dataStore;
        this.aiGatewayService = aiGatewayService;
    }

    public List<ChatMessage> getHistory(String userId, String moduleId) {
        try {
            return chatMessageRepository.findByUserIdAndModuleIdOrderByTimestampAsc(userId, moduleId);
        } catch (Exception e) {
            logger.warn("Could not load module chat history from MongoDB: {}", e.getMessage());
            return new ArrayList<>(fallbackMessages.getOrDefault(key(userId, moduleId), List.of()));
        }
    }

    public List<ChatMessage> ask(String userId, LearningModule module, String message) {
        String cleanMessage = message == null ? "" : message.trim();
        if (cleanMessage.isEmpty() || cleanMessage.length() > 2000) {
            throw new IllegalArgumentException("Message must contain 1 to 2000 characters.");
        }

        List<ChatMessage> history = getHistory(userId, module.getId());
        String learnerLevel = learnerLevel(userId, module);
        String transcript = history.stream().skip(Math.max(0, history.size() - 12L))
                .map(m -> ("assistant".equals(m.getRole()) ? "Mentor" : "Learner") + ": " + m.getContent())
                .reduce((a, b) -> a + "\n" + b).orElse("(No earlier messages)");
        String context = module.getContent() == null ? "" : module.getContent();
        if (context.length() > 12000) context = context.substring(0, 12000);

        String prompt = """
                Answer the learner's latest question as a patient, accurate learning mentor.
                Ground the answer in the module material below. If the material does not answer the question,
                say so and offer a brief general explanation without pretending it came from the module.
                Adapt vocabulary and depth to the learner's competency level. Keep the answer focused and useful.

                Module: %s
                Competency: %s
                Learner level: %s
                Module content:
                %s

                Recent conversation:
                %s

                Learner's latest question:
                %s
                """.formatted(module.getTitle(), module.getCompetency(), learnerLevel, context, transcript, cleanMessage);

        String answer = aiGatewayService.generateContent("You are AdaptIQ's in-module AI learning mentor.", prompt);
        if (answer == null || answer.isBlank()) {
            throw new IllegalStateException("The AI mentor could not respond right now. Please try again.");
        }

        ChatMessage userMessage = new ChatMessage(userId, module.getId(), "user", cleanMessage);
        ChatMessage assistantMessage = new ChatMessage(userId, module.getId(), "assistant", answer.trim());
        persist(userMessage);
        persist(assistantMessage);
        List<ChatMessage> updated = new ArrayList<>(history);
        updated.add(userMessage);
        updated.add(assistantMessage);
        return updated;
    }

    private String learnerLevel(String userId, LearningModule module) {
        User user = dataStore.getUser(userId);
        if (user == null) return module.getLevel() == null ? "NOVICE" : module.getLevel();
        String level = user.getCompetencyLevels() == null ? null : user.getCompetencyLevels().get(module.getCompetency());
        if (level == null && user.getRoleProfiles() != null) {
            String roleId = dataStore.getLearningPathsByUserId(userId).stream()
                    .filter(path -> path.getModules() != null && path.getModules().stream().anyMatch(item -> module.getId().equals(item.getId())))
                    .map(path -> path.getRoleId()).findFirst().orElse(null);
            User.RoleProgress profile = roleId == null ? null : user.getRoleProfiles().get(roleId);
            if (profile != null && profile.getCompetencyLevels() != null) {
                level = profile.getCompetencyLevels().get(module.getCompetency());
            }
        }
        return level == null ? (module.getLevel() == null ? "NOVICE" : module.getLevel()) : level;
    }

    private void persist(ChatMessage message) {
        try {
            chatMessageRepository.save(message);
        } catch (Exception e) {
            logger.warn("Could not persist module chat message to MongoDB: {}", e.getMessage());
            fallbackMessages.computeIfAbsent(key(message.getUserId(), message.getModuleId()), ignored -> new ArrayList<>()).add(message);
        }
    }

    private String key(String userId, String moduleId) { return userId + ":" + moduleId; }
}
