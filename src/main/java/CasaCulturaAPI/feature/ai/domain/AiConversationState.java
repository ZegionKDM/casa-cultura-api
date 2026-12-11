package CasaCulturaAPI.feature.ai.domain;

import java.util.List;
import java.util.Set;

/**
 * Estado conversacional de corto plazo almacenado en Spring Cache (Caffeine)
 * por usuario y rol: historial reciente, módulos activos y palabras clave detectadas.
 */
public record AiConversationState(
        List<ChatMessage> messages,
        List<String> activeModules,
        Set<String> activeKeywords
) {
    public static AiConversationState empty() {
        return new AiConversationState(List.of(), List.of(), Set.of());
    }
}
