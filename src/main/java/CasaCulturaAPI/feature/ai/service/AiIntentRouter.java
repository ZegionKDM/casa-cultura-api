package CasaCulturaAPI.feature.ai.service;

import CasaCulturaAPI.feature.ai.domain.AiUserRole;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.*;

/**
 * Clasificador ligero basado en palabras clave (Selective RAG) que decide ANTES de consultar PostgreSQL:
 * 1) Si el mensaje es un saludo o está fuera de tema (Off-Topic) -> respuesta inmediata sin BD ni LLM.
 * 2) Si un Supervisor solicita un módulo exclusivo de Super Admin -> bloqueo determinístico sin BD ni LLM.
 * 3) Qué 1 o 2 módulos exactos de PostgreSQL deben consultarse (NUNCA todos los módulos por defecto).
 */
@Component
public class AiIntentRouter {

    public static final int MAX_SELECTED_MODULES = 2;

    public static final String OFF_TOPIC_REPLY =
            "Soy el asistente institucional de la Casa de la Cultura de Tlaxiaco. "
                    + "Solo puedo ayudarte con consultas y resúmenes sobre la información registrada en el sistema.";

    public static final String GREETING_REPLY =
            "Hola, soy el asistente institucional de la Casa de la Cultura de Tlaxiaco. "
                    + "Indícame qué módulo deseas consultar (por ejemplo: pagos, alumnos, talleres, horarios o inscripciones) y con gusto analizo los datos registrados.";

    public static final String SUPERVISOR_RESTRICTED_REPLY =
            "Lo siento, tu rol de Supervisor no tiene permisos para consultar información exclusiva de Super Administrador "
                    + "(como Monetización global, Roles del sistema, Bitácora de actividad, gestión de Docentes o cuentas de Administradores). "
                    + "Con gusto puedo ayudarte con información de Alumnos, Usuarios de Alumnos, Cursos y Talleres, Horarios, Inscripciones, Control de Pagos, Credenciales y Diplomas.";

    private static final Set<String> SUPERVISOR_ALLOWED_MODULES = Set.of(
            "pagos", "alumnos", "inscripciones", "talleres", "horarios", "credenciales", "usuarios-alumnos"
    );

    private static final Set<String> SUPER_ADMIN_ONLY_MODULES = Set.of(
            "docentes", "asistencias", "usuarios", "roles", "bitacora", "monetizacion"
    );

    private static final Map<String, List<String>> MODULE_KEYWORDS = buildModuleKeywords();

    private static final List<String> GENERIC_VIEW_TRIGGERS = List.of(
            "resumen", "esta vista", "aqui", "reporte", "reportes", "totales", "total",
            "indicadores", "panorama", "estado actual", "estado general", "informe",
            "metricas", "estadisticas", "alertas", "focos de atencion", "situacion actual",
            "resumen operativo", "resumen ejecutivo", "cuantos hay"
    );

    private static final List<String> FOLLOW_UP_PHRASES = List.of(
            "y cuantos", "cuantos estan", "cuantos son", "cuantas son", "cuantos faltan",
            "y los ", "y las ", "de eso", "de ellos", "de ellas", "mas detalle", "detallalo",
            "desglosa", "desglose", "cuales son", "quienes son", "y pendientes", "y vencidos",
            "y activos", "y inactivos", "que mas", "en resumen", "redacta un resumen"
    );

    private static final Set<String> GREETING_WORDS = Set.of(
            "hola", "buenas", "buenos", "dias", "tardes", "noches", "saludos",
            "hey", "que", "tal", "gracias", "muchas", "adios", "hasta", "luego", "ok", "vale"
    );

    private static final Set<String> STOP_WORDS = Set.of(
            "de", "la", "el", "los", "las", "un", "una", "unos", "unas", "en", "por", "para",
            "con", "sin", "que", "del", "al", "se", "su", "sus", "es", "son", "hay", "como",
            "cuantos", "cuantas", "cual", "cuales", "dame", "muestra", "lista", "resumen",
            "sobre", "todos", "todas", "este", "esta", "estos", "estas", "quien", "quienes",
            "eres", "tienes", "puedes", "hacer", "dime", "quiero", "saber", "ver"
    );

    public enum IntentType {
        DOMAIN_QUERY,
        OFF_TOPIC,
        GREETING,
        RESTRICTED_FOR_ROLE
    }

    public record IntentDecision(
            IntentType type,
            List<String> targetModules,
            Set<String> matchedKeywords,
            String effectiveView,
            String directReply,
            boolean usedMemoryFallback
    ) {
        public boolean requiresDatabaseAndLlm() {
            return type == IntentType.DOMAIN_QUERY && !targetModules.isEmpty();
        }
    }

    public IntentDecision route(
            AiUserRole role,
            String rawMessage,
            String requestedView,
            List<String> cachedModules,
            Set<String> cachedKeywords) {

        String normalized = normalizeText(rawMessage);
        Set<String> tokens = tokenize(normalized);
        String effectiveView = resolveEffectiveView(role, requestedView);

        // 0. Saludo puro (ej. "Hola", "Hola buenos días", "Buenas tardes") -> respuesta inmediata sin BD ni LLM
        if (isPureGreeting(tokens)) {
            return new IntentDecision(
                    IntentType.GREETING,
                    List.of(),
                    Set.of(),
                    effectiveView,
                    GREETING_REPLY,
                    false
            );
        }

        // 1. Detectar coincidencias exactas de palabras clave por módulo
        Map<String, Integer> scores = new LinkedHashMap<>();
        Set<String> matchedKeywords = new LinkedHashSet<>();

        for (Map.Entry<String, List<String>> entry : MODULE_KEYWORDS.entrySet()) {
            String module = entry.getKey();
            int score = 0;
            for (String keyword : entry.getValue()) {
                if (matchesKeyword(normalized, tokens, keyword)) {
                    score += keyword.contains(" ") ? 2 : 1;
                    matchedKeywords.add(keyword);
                }
            }
            if (score > 0) {
                scores.put(module, score);
            }
        }

        // Caso especial: "credencial(es) qr" pertenece a credenciales, no a asistencias
        if (scores.containsKey("credenciales") && scores.containsKey("asistencias")
                && !matchesKeyword(normalized, tokens, "asistencia")
                && !matchesKeyword(normalized, tokens, "asistencias")
                && !matchesKeyword(normalized, tokens, "falta")
                && !matchesKeyword(normalized, tokens, "faltas")) {
            scores.remove("asistencias");
        }

        // Caso especial: Supervisor preguntando por "usuarios/cuentas de alumnos" -> usuarios-alumnos
        if (role == AiUserRole.SUPERVISOR
                && scores.containsKey("usuarios")
                && (scores.containsKey("alumnos") || "usuarios-alumnos".equals(effectiveView))
                && !normalized.contains("administrador")) {
            int combined = scores.remove("usuarios") + scores.getOrDefault("usuarios-alumnos", 0);
            scores.put("usuarios-alumnos", combined);
        }

        // 2. Separar módulos permitidos vs restringidos para Supervisor
        if (role == AiUserRole.SUPERVISOR) {
            boolean hasRestricted = scores.keySet().stream().anyMatch(SUPER_ADMIN_ONLY_MODULES::contains);
            boolean hasAllowed = scores.keySet().stream().anyMatch(SUPERVISOR_ALLOWED_MODULES::contains);

            if (hasRestricted && !hasAllowed) {
                return new IntentDecision(
                        IntentType.RESTRICTED_FOR_ROLE,
                        List.of(),
                        Set.of(),
                        effectiveView,
                        SUPERVISOR_RESTRICTED_REPLY,
                        false
                );
            }
            scores.keySet().removeIf(SUPER_ADMIN_ONLY_MODULES::contains);
        }

        // 3. Si hubo coincidencia explícita de módulos, seleccionar los 1 o 2 más relevantes
        if (!scores.isEmpty()) {
            String viewModule = mapViewToPrimaryModule(role, effectiveView);
            List<String> ranked = scores.entrySet().stream()
                    .sorted((a, b) -> {
                        int cmp = Integer.compare(b.getValue(), a.getValue());
                        if (cmp != 0) return cmp;
                        boolean aMatchesView = a.getKey().equals(viewModule);
                        boolean bMatchesView = b.getKey().equals(viewModule);
                        return Boolean.compare(bMatchesView, aMatchesView);
                    })
                    .map(Map.Entry::getKey)
                    .limit(MAX_SELECTED_MODULES)
                    .toList();

            Set<String> searchTerms = mergeKeywords(matchedKeywords, extractContentTokens(tokens));
            return new IntentDecision(
                    IntentType.DOMAIN_QUERY,
                    ranked,
                    searchTerms,
                    effectiveView,
                    null,
                    false
            );
        }

        // 4. Seguimiento conversacional corto usando los módulos guardados en Spring Cache
        List<String> safeCachedModules = filterModulesByRole(role, cachedModules);
        if (!safeCachedModules.isEmpty() && isFollowUpQuestion(normalized, tokens, cachedKeywords)) {
            List<String> reused = safeCachedModules.stream().limit(MAX_SELECTED_MODULES).toList();
            Set<String> searchTerms = mergeKeywords(
                    extractContentTokens(tokens),
                    cachedKeywords != null ? cachedKeywords : Set.of()
            );
            return new IntentDecision(
                    IntentType.DOMAIN_QUERY,
                    reused,
                    searchTerms,
                    effectiveView,
                    null,
                    true
            );
        }

        // 5. Disparo genérico ("resumen", "esta vista", "aquí", "reporte", "totales") -> usa vistaActual (máx 1-2 módulos)
        if (containsGenericTrigger(normalized, tokens)) {
            List<String> fromView = resolveModulesForGenericView(role, effectiveView);
            Set<String> searchTerms = extractContentTokens(tokens);
            return new IntentDecision(
                    IntentType.DOMAIN_QUERY,
                    fromView,
                    searchTerms,
                    effectiveView,
                    null,
                    false
            );
        }

        // 6. Mensaje fuera de tema (Off-Topic): NO consultar PostgreSQL ni invocar Gemma 4 E2B
        return new IntentDecision(
                IntentType.OFF_TOPIC,
                List.of(),
                Set.of(),
                effectiveView,
                OFF_TOPIC_REPLY,
                false
        );
    }

    public String normalizeText(String input) {
        if (input == null) return "";
        String nfd = Normalizer.normalize(input.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return nfd.replaceAll("\\p{InCombiningDiacriticalMarks}+", "").trim();
    }

    public String resolveEffectiveView(AiUserRole role, String requestedView) {
        String key = normalizeViewKey(requestedView);
        if (key.isBlank()) {
            return "dashboard";
        }
        if (role == AiUserRole.SUPERVISOR) {
            return SUPERVISOR_ALLOWED_MODULES.contains(key) || "dashboard".equals(key) || "resumen".equals(key)
                    ? ("resumen".equals(key) ? "dashboard" : key)
                    : "dashboard";
        }
        return key;
    }

    public String normalizeViewKey(String raw) {
        if (raw == null || raw.isBlank()) return "";
        String normalized = normalizeText(raw).replaceAll("[^a-z0-9\\s_-]", "").trim();
        normalized = normalized.replace('_', '-').replaceAll("\\s+", "-");
        if (normalized.contains("pago")) return "pagos";
        if (normalized.contains("monetiz")) return "monetizacion";
        if (normalized.contains("reporte")) return "reportes";
        if (normalized.contains("bitacora") || normalized.contains("auditoria")) return "bitacora";
        if (normalized.contains("horario")) return "horarios";
        if (normalized.contains("inscripcion")) return "inscripciones";
        if (normalized.contains("taller") || normalized.contains("curso") || normalized.contains("grupo")) return "talleres";
        if (normalized.contains("docente") || normalized.contains("profesor")) return "docentes";
        if (normalized.contains("credencial") || normalized.contains("diploma")) return "credenciales";
        if (normalized.contains("asistencia")) return "asistencias";
        if (normalized.contains("rol")) return "roles";
        if (normalized.contains("usuario") && normalized.contains("alumno")) return "usuarios-alumnos";
        if (normalized.contains("usuario")) return "usuarios";
        if (normalized.contains("alumno")) return "alumnos";
        if (normalized.contains("dashboard") || normalized.contains("resumen")) return "dashboard";
        return normalized;
    }

    private List<String> resolveModulesForGenericView(AiUserRole role, String effectiveView) {
        String primary = mapViewToPrimaryModule(role, effectiveView);
        if (primary != null) {
            if ("dashboard".equals(effectiveView) || "reportes".equals(effectiveView) || "configuracion".equals(effectiveView)) {
                return role == AiUserRole.SUPER_ADMIN
                        ? List.of("alumnos", "pagos")
                        : List.of("alumnos", "pagos");
            }
            return List.of(primary);
        }
        // Snapshot ejecutivo compacto (solo 2 módulos, NUNCA los 12)
        return List.of("alumnos", "pagos");
    }

    private String mapViewToPrimaryModule(AiUserRole role, String view) {
        if (view == null || view.isBlank()) return null;
        return switch (view) {
            case "pagos" -> "pagos";
            case "alumnos" -> "alumnos";
            case "usuarios-alumnos" -> role == AiUserRole.SUPERVISOR ? "usuarios-alumnos" : "usuarios";
            case "talleres", "cursos" -> "talleres";
            case "horarios" -> "horarios";
            case "inscripciones" -> "inscripciones";
            case "credenciales", "diplomas" -> "credenciales";
            case "docentes" -> role == AiUserRole.SUPER_ADMIN ? "docentes" : null;
            case "usuarios" -> role == AiUserRole.SUPER_ADMIN ? "usuarios" : "usuarios-alumnos";
            case "roles" -> role == AiUserRole.SUPER_ADMIN ? "roles" : null;
            case "asistencias" -> role == AiUserRole.SUPER_ADMIN ? "asistencias" : null;
            case "monetizacion", "reportes" -> role == AiUserRole.SUPER_ADMIN ? "monetizacion" : null;
            case "bitacora" -> role == AiUserRole.SUPER_ADMIN ? "bitacora" : null;
            default -> null;
        };
    }

    private List<String> filterModulesByRole(AiUserRole role, List<String> modules) {
        if (modules == null || modules.isEmpty()) return List.of();
        if (role == AiUserRole.SUPER_ADMIN) {
            return modules.stream().filter(Objects::nonNull).distinct().toList();
        }
        return modules.stream()
                .filter(SUPERVISOR_ALLOWED_MODULES::contains)
                .distinct()
                .toList();
    }

    private boolean isPureGreeting(Set<String> tokens) {
        if (tokens.isEmpty() || tokens.size() > 5) return false;
        boolean hasGreeting = false;
        for (String t : tokens) {
            if (!GREETING_WORDS.contains(t)) {
                return false;
            }
            if ("hola".equals(t) || "buenas".equals(t) || "buenos".equals(t) || "saludos".equals(t) || "hey".equals(t) || "gracias".equals(t)) {
                hasGreeting = true;
            }
        }
        return hasGreeting;
    }

    private boolean isFollowUpQuestion(String normalized, Set<String> tokens, Set<String> cachedKeywords) {
        for (String phrase : FOLLOW_UP_PHRASES) {
            if (normalized.contains(phrase)) {
                return true;
            }
        }
        if (cachedKeywords != null && !cachedKeywords.isEmpty()) {
            for (String kw : cachedKeywords) {
                if (kw.length() >= 4 && tokens.contains(kw)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean containsGenericTrigger(String normalized, Set<String> tokens) {
        for (String trigger : GENERIC_VIEW_TRIGGERS) {
            if (matchesKeyword(normalized, tokens, trigger)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesKeyword(String normalized, Set<String> tokens, String keyword) {
        if (keyword.contains(" ") || keyword.endsWith("-")) {
            return normalized.contains(keyword);
        }
        return tokens.contains(keyword);
    }

    private Set<String> tokenize(String normalized) {
        if (normalized == null || normalized.isBlank()) return Set.of();
        Set<String> set = new LinkedHashSet<>();
        for (String part : normalized.split("[^a-z0-9-]+")) {
            if (!part.isBlank()) {
                set.add(part);
            }
        }
        return set;
    }

    private Set<String> extractContentTokens(Set<String> tokens) {
        Set<String> result = new LinkedHashSet<>();
        for (String t : tokens) {
            if (t.length() >= 3 && !STOP_WORDS.contains(t)) {
                result.add(t);
            }
        }
        return result;
    }

    private Set<String> mergeKeywords(Set<String> first, Set<String> second) {
        Set<String> merged = new LinkedHashSet<>();
        if (first != null) merged.addAll(first);
        if (second != null) merged.addAll(second);
        return merged;
    }

    private static Map<String, List<String>> buildModuleKeywords() {
        Map<String, List<String>> map = new LinkedHashMap<>();

        map.put("pagos", List.of(
                "pago", "pagos", "adeudo", "adeudos", "cobro", "cobros", "cobranza",
                "mensualidad", "mensualidades", "recaudacion", "vencido", "vencidos",
                "pendiente", "pendientes", "ingreso", "ingresos", "dinero", "recargo",
                "recargos", "folio", "pag-", "cartera", "monto", "montos"
        ));

        map.put("alumnos", List.of(
                "alumno", "alumnos", "estudiante", "estudiantes", "matricula", "matriculas",
                "padron", "alu-", "alumnado", "inscrito", "inscritos"
        ));

        map.put("inscripciones", List.of(
                "inscripcion", "inscripciones", "inscrito", "inscritos", "inscrita", "inscritas"
        ));

        map.put("docentes", List.of(
                "docente", "docentes", "maestro", "maestros", "profesor", "profesores",
                "instructor", "instructores", "tallerista", "talleristas", "doc-", "planta docente"
        ));

        map.put("talleres", List.of(
                "taller", "talleres", "curso", "cursos", "grupo", "grupos", "cupo", "cupos",
                "disciplina", "disciplinas", "ciclo", "oferta", "ofertas", "ocupacion"
        ));

        map.put("horarios", List.of(
                "horario", "horarios", "clase", "clases", "dia", "dias", "hora", "horas",
                "programacion", "lunes", "martes", "miercoles", "jueves", "viernes", "sabado", "domingo"
        ));

        map.put("asistencias", List.of(
                "asistencia", "asistencias", "falta", "faltas", "qr", "escaneo",
                "entrada", "retardo", "retardos", "inasistencia", "inasistencias"
        ));

        map.put("credenciales", List.of(
                "credencial", "credenciales", "diploma", "diplomas", "constancia", "constancias"
        ));

        map.put("usuarios", List.of(
                "usuario", "usuarios", "cuenta", "cuentas", "acceso", "accesos",
                "administrador", "administradores", "super admin", "super administrador"
        ));

        map.put("roles", List.of(
                "rol", "roles", "permiso", "permisos", "gobernanza"
        ));

        map.put("bitacora", List.of(
                "bitacora", "auditoria", "actividad reciente", "registro de actividad", "eventos"
        ));

        map.put("monetizacion", List.of(
                "monetizacion", "finanzas", "financiero", "financieros",
                "ingresos globales", "ingresos totales", "recaudacion total", "reporte financiero"
        ));

        return Collections.unmodifiableMap(map);
    }
}
