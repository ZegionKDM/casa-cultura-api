package CasaCulturaAPI.feature.ai.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class AiChatResponse {
    private String reply;
    private String model;
    private String role;
    private String vistaActual;
    private List<String> sources;
    private int memoryMessagesCount;
    private boolean llmAvailable;
    private boolean exportable;
    private LocalDateTime timestamp;
}
