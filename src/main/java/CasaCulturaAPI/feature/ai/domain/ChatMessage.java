package CasaCulturaAPI.feature.ai.domain;

import java.time.LocalDateTime;

public record ChatMessage(
        String role,
        String content,
        LocalDateTime timestamp
) {
}
