package CasaCulturaAPI.feature.ai.adapter;

import CasaCulturaAPI.feature.ai.config.AiLlmProperties;
import CasaCulturaAPI.feature.ai.domain.ChatMessage;
import CasaCulturaAPI.feature.ai.exception.LlmUnavailableException;
import CasaCulturaAPI.feature.ai.port.LlmClientPort;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class OllamaLlmAdapter implements LlmClientPort {

    private final RestClient restClient;
    private final AiLlmProperties properties;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public OllamaLlmAdapter(
            @Qualifier("aiLlmRestClient") RestClient restClient,
            AiLlmProperties properties) {
        this.restClient = restClient;
        this.properties = properties;
    }

    @Override
    public String chat(String systemPrompt, List<ChatMessage> conversationHistory, String userMessage) {
        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));

        if (conversationHistory != null) {
            for (ChatMessage msg : conversationHistory) {
                if (msg != null && msg.content() != null && !msg.content().isBlank()) {
                    String role = "assistant".equalsIgnoreCase(msg.role()) ? "assistant" : "user";
                    messages.add(Map.of("role", role, "content", msg.content()));
                }
            }
        }
        messages.add(Map.of("role", "user", "content", userMessage));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", properties.getModel());
        payload.put("stream", false);
        payload.put("think", false);
        payload.put("messages", messages);
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("temperature", properties.getTemperature());
        if (properties.getNumPredict() > 0) {
            options.put("num_predict", properties.getNumPredict());
        }
        payload.put("options", options);

        try {
            String rawResponse = restClient.post()
                    .uri("/api/chat")
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(String.class);

            if (rawResponse == null || rawResponse.isBlank()) {
                throw new LlmUnavailableException(
                        "El servidor local de IA (" + properties.getModel() + ") devolvió una respuesta vacía.");
            }

            String content = extractAssistantContent(rawResponse);
            if (content == null || content.isBlank()) {
                throw new LlmUnavailableException(
                        "El modelo local de IA (" + properties.getModel() + ") no generó contenido utilizable.");
            }
            return content.trim();
        } catch (LlmUnavailableException ex) {
            throw ex;
        } catch (ResourceAccessException ex) {
            boolean isTimeout = hasTimeoutCause(ex);
            log.warn("No se pudo comunicar con el servidor local LLM ({}): {}", properties.getBaseUrl(), ex.getMessage());
            if (isTimeout) {
                throw new LlmUnavailableException(
                        "El asistente local de IA (" + properties.getModel() + ") tardó demasiado en responder (límite de "
                                + properties.getTimeoutSeconds() + "s). Intenta con una consulta más breve o verifica el rendimiento del servidor local.", ex);
            }
            throw new LlmUnavailableException(
                    "El servidor local de IA (" + properties.getModel() + ") no está disponible en "
                            + properties.getBaseUrl() + ". Verifica que Ollama esté encendido y el modelo descargado.", ex);
        } catch (RestClientResponseException ex) {
            log.warn("El servidor LLM respondió con estado HTTP {}: {}", ex.getStatusCode(), ex.getResponseBodyAsString());
            if (ex.getStatusCode().value() == 404) {
                throw new LlmUnavailableException(
                        "El modelo configurado '" + properties.getModel() + "' no se encontró en el servidor local de IA ("
                                + properties.getBaseUrl() + "). Ejecuta 'ollama pull " + properties.getModel() + "' o ajusta ai.llm.model.", ex);
            }
            throw new LlmUnavailableException(
                    "El servidor local de IA respondió con un error (HTTP " + ex.getStatusCode().value()
                            + "). Intenta nuevamente en unos momentos.", ex);
        } catch (Exception ex) {
            log.error("Error inesperado al invocar el puente LLM: {}", ex.getMessage(), ex);
            throw new LlmUnavailableException(
                    "Ocurrió un error al procesar la respuesta del asistente local de IA. Intenta nuevamente.", ex);
        }
    }

    private String extractAssistantContent(String rawResponse) throws Exception {
        JsonNode root = objectMapper.readTree(rawResponse);
        // Formato nativo de Ollama /api/chat
        JsonNode ollamaMessage = root.path("message").path("content");
        if (ollamaMessage.isTextual() && !ollamaMessage.asText().isBlank()) {
            return ollamaMessage.asText();
        }
        // Respaldo compatible con /api/generate
        JsonNode generateText = root.path("response");
        if (generateText.isTextual() && !generateText.asText().isBlank()) {
            return generateText.asText();
        }
        // Respaldo compatible con API tipo OpenAI (LM Studio / llama.cpp)
        JsonNode choices = root.path("choices");
        if (choices.isArray() && !choices.isEmpty()) {
            JsonNode openAiContent = choices.get(0).path("message").path("content");
            if (openAiContent.isTextual() && !openAiContent.asText().isBlank()) {
                return openAiContent.asText();
            }
        }
        return null;
    }

    private boolean hasTimeoutCause(Throwable ex) {
        Throwable cursor = ex;
        while (cursor != null) {
            if (cursor instanceof SocketTimeoutException) {
                return true;
            }
            String msg = cursor.getMessage();
            if (msg != null && msg.toLowerCase().contains("timed out")) {
                return true;
            }
            cursor = cursor.getCause();
        }
        return false;
    }
}
