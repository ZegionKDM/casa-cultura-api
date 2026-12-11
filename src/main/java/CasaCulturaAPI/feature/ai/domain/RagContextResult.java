package CasaCulturaAPI.feature.ai.domain;

import java.util.List;
import java.util.Set;

public record RagContextResult(
        String contextText,
        List<String> sourcesConsulted,
        List<String> resolvedModules,
        Set<String> detectedKeywords,
        String prioritizedView,
        boolean restrictedTopicOnly,
        String restrictedTopicReason
) {
}
