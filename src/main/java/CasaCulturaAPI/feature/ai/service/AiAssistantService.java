package CasaCulturaAPI.feature.ai.service;

import CasaCulturaAPI.feature.ai.config.AiLlmProperties;
import CasaCulturaAPI.feature.ai.domain.AiConversationState;
import CasaCulturaAPI.feature.ai.domain.ChatMessage;
import CasaCulturaAPI.feature.ai.domain.RagContextResult;
import CasaCulturaAPI.feature.ai.dto.AiChatRequest;
import CasaCulturaAPI.feature.ai.dto.AiChatResponse;
import CasaCulturaAPI.feature.ai.dto.AiExportSummaryRequest;
import CasaCulturaAPI.feature.ai.port.LlmClientPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AiAssistantService {

    private final AiAuthenticatedUserResolver userResolver;
    private final AiIntentRouter intentRouter;
    private final AiRagContextService ragContextService;
    private final AiSystemPromptBuilder systemPromptBuilder;
    private final AiConversationMemoryService memoryService;
    private final AiDocumentExportService documentExportService;
    private final LlmClientPort llmClientPort;
    private final AiLlmProperties properties;

    public AiChatResponse chat(AiChatRequest request) {
        AiAuthenticatedUserResolver.AuthenticatedAiUser authUser = userResolver.resolveCurrent();
        String userMessage = request.getMessage().trim();

        AiConversationState conversationState = memoryService.getState(authUser.userId(), authUser.role());
        AiIntentRouter.IntentDecision decision = intentRouter.route(
                authUser.role(),
                userMessage,
                request.getVistaActual(),
                conversationState.activeModules(),
                conversationState.activeKeywords()
        );

        // 1. Filtro rápido ANTES de tocar PostgreSQL o Gemma 4 E2B:
        //    - Mensajes fuera de tema (Off-Topic), saludos puros o módulos restringidos para Supervisor.
        //    - Cero consultas a BD, cero tokens consumidos, sources vacías y exportable = false.
        if (!decision.requiresDatabaseAndLlm()) {
            return AiChatResponse.builder()
                    .reply(decision.directReply())
                    .model(properties.getModel())
                    .role(authUser.role().name())
                    .vistaActual(decision.effectiveView())
                    .sources(List.of())
                    .exportable(false)
                    .memoryMessagesCount(conversationState.messages().size())
                    .llmAvailable(true)
                    .timestamp(LocalDateTime.now())
                    .build();
        }

        // 2. RAG Selectivo: consulta únicamente 1 o 2 módulos exactos (cacheados 3 min en Caffeine)
        RagContextResult ragContext = ragContextService.buildSelectiveContext(authUser.role(), decision);

        if (ragContext.restrictedTopicOnly()) {
            return AiChatResponse.builder()
                    .reply(ragContext.restrictedTopicReason())
                    .model(properties.getModel())
                    .role(authUser.role().name())
                    .vistaActual(ragContext.prioritizedView())
                    .sources(List.of())
                    .exportable(false)
                    .memoryMessagesCount(conversationState.messages().size())
                    .llmAvailable(true)
                    .timestamp(LocalDateTime.now())
                    .build();
        }

        String systemPrompt = systemPromptBuilder.buildSystemPrompt(authUser.role(), ragContext);
        List<ChatMessage> history = conversationState.messages();

        String reply = llmClientPort.chat(systemPrompt, history, userMessage);

        AiConversationState updatedState = memoryService.appendExchange(
                authUser.userId(),
                authUser.role(),
                userMessage,
                reply,
                ragContext.resolvedModules(),
                ragContext.detectedKeywords()
        );

        return AiChatResponse.builder()
                .reply(reply)
                .model(properties.getModel())
                .role(authUser.role().name())
                .vistaActual(ragContext.prioritizedView())
                .sources(ragContext.sourcesConsulted())
                .exportable(true)
                .memoryMessagesCount(updatedState.messages().size())
                .llmAvailable(true)
                .timestamp(LocalDateTime.now())
                .build();
    }

    public Map<String, Object> clearCurrentUserMemory() {
        AiAuthenticatedUserResolver.AuthenticatedAiUser authUser = userResolver.resolveCurrent();
        memoryService.clearMemory(authUser.userId(), authUser.role());
        return Map.of(
                "cleared", true,
                "role", authUser.role().name(),
                "memoryMessagesCount", 0
        );
    }

    public byte[] exportSummaryPdf(AiExportSummaryRequest request) {
        AiAuthenticatedUserResolver.AuthenticatedAiUser authUser = userResolver.resolveCurrent();
        return documentExportService.generateSummaryPdf(request, authUser.displayName(), authUser.role());
    }

    public Map<String, Object> getStatus() {
        AiAuthenticatedUserResolver.AuthenticatedAiUser authUser = userResolver.resolveCurrent();
        AiConversationState state = memoryService.getState(authUser.userId(), authUser.role());
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("model", properties.getModel());
        status.put("role", authUser.role().name());
        status.put("roleLabel", authUser.role().getDisplayName());
        status.put("memoryMessagesCount", state.messages().size());
        status.put("activeModules", state.activeModules());
        status.put("maxHistoryMessages", properties.getMaxHistoryMessages());
        status.put("numPredict", properties.getNumPredict());
        return status;
    }
}
