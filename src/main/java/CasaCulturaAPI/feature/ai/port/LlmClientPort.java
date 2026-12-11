package CasaCulturaAPI.feature.ai.port;

import CasaCulturaAPI.feature.ai.domain.ChatMessage;

import java.util.List;

public interface LlmClientPort {
    String chat(String systemPrompt, List<ChatMessage> conversationHistory, String userMessage);
}
