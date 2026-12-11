package CasaCulturaAPI.feature.ai.service;

import CasaCulturaAPI.feature.ai.domain.AiUserRole;
import CasaCulturaAPI.feature.ai.domain.RagContextResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Constructor de contexto RAG Selectivo.
 * NUNCA escanea los 12 módulos de la base de datos por defecto: consulta ÚNICAMENTE los 1 o 2 módulos
 * resueltos por {@link AiIntentRouter} a través de {@link AiModuleSummaryCacheService} (cacheado 3 min).
 */
@Service
@RequiredArgsConstructor
public class AiRagContextService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final int MAX_LINES_PER_MODULE = 15;

    private static final Set<String> SUPERVISOR_ALLOWED_MODULES = Set.of(
            "pagos", "alumnos", "inscripciones", "talleres", "horarios", "credenciales", "usuarios-alumnos"
    );

    private final AiModuleSummaryCacheService moduleSummaryCacheService;

    public RagContextResult buildSelectiveContext(AiUserRole role, AiIntentRouter.IntentDecision decision) {
        if (decision == null || !decision.requiresDatabaseAndLlm()) {
            return new RagContextResult(
                    "",
                    List.of(),
                    List.of(),
                    Set.of(),
                    decision != null ? decision.effectiveView() : "dashboard",
                    decision != null && decision.type() == AiIntentRouter.IntentType.RESTRICTED_FOR_ROLE,
                    decision != null ? decision.directReply() : null
            );
        }

        // Doble barrera RBAC: incluso si se invocara directamente, SUPERVISOR jamás consulta módulos exclusivos
        List<String> allowedTargets = decision.targetModules().stream()
                .filter(Objects::nonNull)
                .distinct()
                .filter(module -> role == AiUserRole.SUPER_ADMIN || SUPERVISOR_ALLOWED_MODULES.contains(module))
                .limit(AiIntentRouter.MAX_SELECTED_MODULES)
                .toList();

        if (allowedTargets.isEmpty()) {
            return new RagContextResult(
                    "",
                    List.of(),
                    List.of(),
                    Set.of(),
                    decision.effectiveView(),
                    role == AiUserRole.SUPERVISOR,
                    role == AiUserRole.SUPERVISOR ? AiIntentRouter.SUPERVISOR_RESTRICTED_REPLY : null
            );
        }

        List<String> sources = new ArrayList<>();
        List<String> resolvedModules = new ArrayList<>();
        Set<String> keywords = decision.matchedKeywords() != null ? decision.matchedKeywords() : Set.of();

        StringBuilder contextBuilder = new StringBuilder();
        contextBuilder.append("Institución: Casa de la Cultura de Tlaxiaco\n");
        contextBuilder.append("Fecha actual del sistema: ").append(LocalDate.now().format(DATE_FMT)).append("\n");
        contextBuilder.append("Rol autenticado: ").append(role.getDisplayName()).append("\n");
        contextBuilder.append("Vista actual: ").append(decision.effectiveView()).append("\n\n");

        for (String moduleKey : allowedTargets) {
            AiModuleSummaryCacheService.ModuleSnapshot snapshot = fetchModuleSnapshot(role, moduleKey);
            if (snapshot == null) {
                continue;
            }
            sources.add(snapshot.sourceLabel());
            resolvedModules.add(moduleKey);

            contextBuilder.append(snapshot.sectionTitle()).append("\n");
            contextBuilder.append(snapshot.summaryHeader()).append("\n");

            List<String> rankedLines = rankLinesByKeywords(snapshot.detailLines(), keywords, MAX_LINES_PER_MODULE);
            if (!rankedLines.isEmpty()) {
                contextBuilder.append("Registros relevantes:\n");
                for (String line : rankedLines) {
                    contextBuilder.append("- ").append(line).append("\n");
                }
            }
            contextBuilder.append("\n");
        }

        return new RagContextResult(
                contextBuilder.toString().trim(),
                List.copyOf(sources),
                List.copyOf(resolvedModules),
                Set.copyOf(keywords),
                decision.effectiveView(),
                false,
                null
        );
    }

    private AiModuleSummaryCacheService.ModuleSnapshot fetchModuleSnapshot(AiUserRole role, String moduleKey) {
        return switch (moduleKey) {
            case "alumnos" -> moduleSummaryCacheService.getAlumnosSnapshot();
            case "usuarios-alumnos" -> moduleSummaryCacheService.getUsuariosAlumnosSnapshot();
            case "talleres" -> moduleSummaryCacheService.getTalleresSnapshot(role);
            case "horarios" -> moduleSummaryCacheService.getHorariosSnapshot();
            case "inscripciones" -> moduleSummaryCacheService.getInscripcionesSnapshot();
            case "pagos" -> moduleSummaryCacheService.getPagosSnapshot(role);
            case "credenciales" -> moduleSummaryCacheService.getCredencialesSnapshot();
            // Módulos exclusivos de SUPER_ADMIN: estrictamente bloqueados para cualquier otro rol
            case "docentes" -> role == AiUserRole.SUPER_ADMIN ? moduleSummaryCacheService.getDocentesSnapshot() : null;
            case "usuarios" -> role == AiUserRole.SUPER_ADMIN
                    ? moduleSummaryCacheService.getUsuariosSistemaSnapshot()
                    : moduleSummaryCacheService.getUsuariosAlumnosSnapshot();
            case "roles" -> role == AiUserRole.SUPER_ADMIN ? moduleSummaryCacheService.getRolesSnapshot() : null;
            case "asistencias" -> role == AiUserRole.SUPER_ADMIN ? moduleSummaryCacheService.getAsistenciasSnapshot() : null;
            case "monetizacion" -> role == AiUserRole.SUPER_ADMIN ? moduleSummaryCacheService.getMonetizacionSnapshot() : null;
            case "bitacora" -> role == AiUserRole.SUPER_ADMIN ? moduleSummaryCacheService.getBitacoraSnapshot() : null;
            default -> null;
        };
    }

    private List<String> rankLinesByKeywords(List<String> lines, Set<String> keywords, int limit) {
        if (lines == null || lines.isEmpty()) {
            return List.of();
        }
        if (keywords == null || keywords.isEmpty()) {
            return lines.stream().limit(limit).toList();
        }
        return lines.stream()
                .sorted((a, b) -> Integer.compare(matchScore(b, keywords), matchScore(a, keywords)))
                .limit(limit)
                .toList();
    }

    private int matchScore(String text, Set<String> keywords) {
        String norm = normalizeText(text);
        int score = 0;
        for (String kw : keywords) {
            if (kw != null && kw.length() >= 3 && norm.contains(kw)) {
                score++;
            }
        }
        return score;
    }

    private String normalizeText(String input) {
        if (input == null) return "";
        String nfd = Normalizer.normalize(input.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return nfd.replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
    }
}
