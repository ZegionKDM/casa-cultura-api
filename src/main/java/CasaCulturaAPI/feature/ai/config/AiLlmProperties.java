package CasaCulturaAPI.feature.ai.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "ai.llm")
public class AiLlmProperties {
    private String baseUrl = "http://localhost:11434";
    private String model = "gemma4:e2b";
    private int timeoutSeconds = 60;
    private double temperature = 0.15;
    private int numPredict = 420;
    private int maxHistoryMessages = 8;
}
