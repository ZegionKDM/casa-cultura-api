package CasaCulturaAPI.feature.ai.service;

import CasaCulturaAPI.feature.ai.config.AiLlmProperties;
import CasaCulturaAPI.feature.ai.domain.AiConversationState;
import CasaCulturaAPI.feature.ai.domain.AiUserRole;
import CasaCulturaAPI.feature.ai.domain.ChatMessage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AiConversationMemoryService {

    private static final int MAX_CACHED_KEYWORDS = 20;

    private final AiMemoryCacheStore cacheStore;
    private final AiLlmProperties properties;

    public AiConversationState getState(Long userId, AiUserRole role) {
        AiConversationState state = cacheStore.get(userId, role);
        return state != null ? state : AiConversationState.empty();
    }

    public List<ChatMessage> getHistory(Long userId, AiUserRole role) {
        return getState(userId, role).messages();
    }

    public List<String> getActiveModules(Long userId, AiUserRole role) {
        return getState(userId, role).activeModules();
    }

    public Set<String> getActiveKeywords(Long userId, AiUserRole role) {
        return getState(userId, role).activeKeywords();
    }

    public List<ChatMessage> appendExchange(Long userId, AiUserRole role, String userMessage, String assistantReply) {
        return appendExchange(userId, role, userMessage, assistantReply, List.of(), Set.of()).messages();
    }

    public AiConversationState appendExchange(
            Long userId,
            AiUserRole role,
            String userMessage,
            String assistantReply,
            List<String> resolvedModules,
            Set<String> detectedKeywords) {

        int maxMessages = Math.max(2, Math.min(properties.getMaxHistoryMessages(), 12));
        AiConversationState current = getState(userId, role);

        List<ChatMessage> updatedMessages = new ArrayList<>(current.messages());
        LocalDateTime now = LocalDateTime.now();
        updatedMessages.add(new ChatMessage("user", userMessage, now));
        updatedMessages.add(new ChatMessage("assistant", assistantReply, now));

        if (updatedMessages.size() > maxMessages) {
            updatedMessages = new ArrayList<>(updatedMessages.subList(updatedMessages.size() - maxMessages, updatedMessages.size()));
        }

        List<String> updatedModules = (resolvedModules != null && !resolvedModules.isEmpty())
                ? List.copyOf(resolvedModules)
                : current.activeModules();

        Set<String> updatedKeywords;
        if (detectedKeywords != null && !detectedKeywords.isEmpty()) {
            LinkedHashSet<String> bounded = new LinkedHashSet<>();
            for (String kw : detectedKeywords) {
                if (kw != null && !kw.isBlank()) {
                    bounded.add(kw);
                    if (bounded.size() >= MAX_CACHED_KEYWORDS) {
                        break;
                    }
                }
            }
            updatedKeywords = Set.copyOf(bounded);
        } else {
            updatedKeywords = current.activeKeywords();
        }

        AiConversationState nextState = new AiConversationState(
                List.copyOf(updatedMessages),
                updatedModules,
                updatedKeywords
        );
        return cacheStore.put(userId, role, nextState);
    }

    public void clearMemory(Long userId, AiUserRole role) {
        cacheStore.evict(userId, role);
    }
}
