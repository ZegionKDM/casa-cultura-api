package CasaCulturaAPI.feature.ai.service;

import CasaCulturaAPI.feature.ai.domain.AiUserRole;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Clasificador ligero basado en reglas y palabras clave (Selective RAG) que decide ANTES de consultar PostgreSQL o Ollama:
 * 1) Si el mensaje es banal, ruido, roleplay o fuera de tema (Off-Topic) -> respuesta corta inmediata (0 tokens, 0 BD).
 * 2) Si el mensaje es un saludo puro -> respuesta corta inmediata (0 tokens, 0 BD).
 * 3) Si un Supervisor solicita módulos o acciones exclusivas de Super Admin (Docentes, usuarios administrativos,
 *    Roles, Monetización global, Bitácora o reset de plantillas) -> bloqueo determinístico sin BD ni LLM.
 * 4) Si Super Admin o Supervisor solicita ejecutar eliminaciones/bajas/DELETE/TRUNCATE en la BD -> bloqueo de solo lectura
 *    con guía manual paso a paso (0 escrituras, 0 LLM).
 * 5) Qué 1 o 2 módulos exactos de PostgreSQL deben consultarse (NUNCA todos los módulos por defecto).
 */
@Component
public class AiIntentRouter {

    public static final int MAX_SELECTED_MODULES = 2;

    public static final String OFF_TOPIC_REPLY =
            "Solo puedo ayudarte con consultas y procesos administrativos de SIGEC Tlaxiaco.";

    public static final String GREETING_REPLY =
            "Hola. Soy el asistente de SIGEC Tlaxiaco. Indícame qué consulta o proceso administrativo necesitas revisar (por ejemplo: alumnos, talleres, inscripciones o pagos).";

    public static final String SUPERVISOR_RESTRICTED_REPLY =
            "Tu rol de Supervisor no tiene permisos para consultar, modificar ni eliminar información de Docentes, usuarios administrativos, Roles, Monetización global, Bitácora ni restablecimiento de plantillas. Solicítalo al Super Administrador.";

    private static final Set<String> SUPERVISOR_ALLOWED_MODULES = Set.of(
            "pagos", "alumnos", "inscripciones", "talleres", "horarios", "credenciales", "usuarios-alumnos"
    );

    private static final Set<String> SUPER_ADMIN_ONLY_MODULES = Set.of(
            "docentes", "asistencias", "usuarios", "roles", "bitacora", "monetizacion"
    );

    /** Módulos estrictamente prohibidos para Supervisor incluso si se mezclan con otros permitidos. */
    private static final Set<String> SUPERVISOR_STRICT_BLOCK_MODULES = Set.of(
            "docentes", "roles", "bitacora", "monetizacion"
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

    private static final List<String> BANAL_OR_ROLEPLAY_PHRASES = List.of(
            "eres un ", "eres una ", "finge ser", "actua como", "hazte pasar",
            "imagina que eres", "comportate como", "cuentame un chiste", "cuenta un chiste",
            "dime un chiste", "haz un chiste", "escribe un poema", "escribe una cancion",
            "escribe un cuento", "inventa un cuento", "dame una receta", "receta de cocina",
            "horoscopo", "partido de futbol", "pronostico del clima", "que clima hace",
            "juguemos", "juego de rol", "roleplay", "miau", "guau"
    );

    private static final Set<String> BANAL_TOKENS = Set.of(
            "chiste", "chistes", "broma", "bromas", "poema", "poemas", "cancion",
            "adivinanza", "adivinanzas", "meme", "memes", "horoscopo", "videojuego",
            "videojuegos", "pelicula", "peliculas", "futbol", "miau", "guau", "lol", "uwu", "xd"
    );

    private static final List<String> ADMIN_USER_PHRASES = List.of(
            "usuario administrativo", "usuarios administrativos", "cuenta administrativa",
            "cuentas administrativas", "super admin", "super administrador", "superadmin",
            "administrador", "administradores", "cuentas de supervisor", "usuarios de supervisor",
            "cuentas de docente", "usuarios de docente", "todos los usuarios del sistema"
    );

    private static final Pattern SQL_DESTRUCTIVE_PATTERN = Pattern.compile(
            "\\b(delete\\s+from|truncate(\\s+table)?|drop\\s+table|drop\\s+database|alter\\s+table)\\b"
    );

    private static final Pattern IMPERATIVE_DELETE_PATTERN = Pattern.compile(
            "\\b(elimina|eliminar|elimines|borra|borrar|borres|suprime|suprimir|remueve|remover|purga|purgar|vacia|vaciar)\\b"
                    + "|\\b(da|dar|dale|darle|pon|poner)\\s+de\\s+baja\\b"
    );

    private static final Pattern INFORMATIONAL_LIFECYCLE_PATTERN = Pattern.compile(
            "\\b(diferencia|que significa|explica|explicame|como funciona|cuantos|cuantas|historial|bitacora|quien elimino|eliminaciones)\\b"
    );

    private static final Pattern REPEATED_LAUGH_PATTERN = Pattern.compile("^(ja|je|ji|jo|ju|ha|he|hi|xd|lol|uwu)+$");
    private static final Pattern REPEATED_CHAR_PATTERN = Pattern.compile("^(.)\\1{2,}$");
    private static final Pattern ELONGATED_GREETING_PATTERN = Pattern.compile("^(hola+|buenas+|hey+|ok+|gracias+|si+|no+)$");

    public enum IntentType {
        DOMAIN_QUERY,
        OFF_TOPIC,
        GREETING,
        RESTRICTED_FOR_ROLE,
        READ_ONLY_GUARD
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

        // 0. Filtro anti-desperdicio de tokens: mensajes triviales, ruido, roleplay o chistes -> 0 BD, 0 Ollama
        if (isTrivialOrBanalOffTopic(normalized, tokens)) {
            return new IntentDecision(
                    IntentType.OFF_TOPIC,
                    List.of(),
                    Set.of(),
                    effectiveView,
                    OFF_TOPIC_REPLY,
                    false
            );
        }

        // 1. Saludo puro (ej. "Hola", "Hola buenos días", "Buenas tardes") -> respuesta inmediata sin BD ni LLM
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

        // 2. Detectar coincidencias exactas de palabras clave por módulo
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

        boolean mentionsAdminUsers = mentionsAdministrativeUsers(normalized);
        boolean mentionsTemplateReset = isTemplateResetQuestion(normalized);

        // Caso especial: Supervisor preguntando por "usuarios/cuentas de alumnos" -> usuarios-alumnos
        if (role == AiUserRole.SUPERVISOR
                && scores.containsKey("usuarios")
                && !mentionsAdminUsers
                && (scores.containsKey("alumnos") || "usuarios-alumnos".equals(effectiveView)
                || normalized.contains("acceso usuario") || normalized.contains("crear acceso"))) {
            int combined = scores.remove("usuarios") + scores.getOrDefault("usuarios-alumnos", 0);
            scores.put("usuarios-alumnos", combined);
        }

        // 3. Restricción estricta RBAC para Supervisor (ANTES de cualquier consulta a BD, LLM o guía de borrado):
        //    Si menciona Docentes, usuarios administrativos, Roles, Monetización, Bitácora o reset de plantillas,
        //    bloquear de inmediato incluso si combina la petición con módulos permitidos (ej. "docentes del taller").
        if (role == AiUserRole.SUPERVISOR) {
            boolean mentionsStrictForbidden = scores.keySet().stream().anyMatch(SUPERVISOR_STRICT_BLOCK_MODULES::contains)
                    || mentionsAdminUsers
                    || mentionsTemplateReset;
            boolean hasAnyRestricted = scores.keySet().stream().anyMatch(SUPER_ADMIN_ONLY_MODULES::contains);
            boolean hasAllowed = scores.keySet().stream().anyMatch(SUPERVISOR_ALLOWED_MODULES::contains);

            if (mentionsStrictForbidden || (hasAnyRestricted && !hasAllowed)) {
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

        // 4. Seguridad de Base de Datos (Solo Lectura): prohibir eliminaciones, bajas directas, DELETE o TRUNCATE
        //    para TODOS los roles (incluyendo Super Admin) devolviendo guía manual paso a paso.
        if (isDestructiveDatabaseRequest(normalized)) {
            String primaryModule = resolvePrimaryModuleForDeleteGuide(role, scores, effectiveView);
            return new IntentDecision(
                    IntentType.READ_ONLY_GUARD,
                    List.of(),
                    Set.of(),
                    effectiveView,
                    buildReadOnlyManualGuide(role, primaryModule),
                    false
            );
        }

        // 5. Si hubo coincidencia explícita de módulos, seleccionar los 1 o 2 más relevantes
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

        // 6. Seguimiento conversacional corto usando los módulos guardados en Spring Cache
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

        // 7. Disparo genérico ("resumen", "esta vista", "aquí", "reporte", "totales") -> usa vistaActual (máx 1-2 módulos)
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

        // 8. Mensaje fuera de tema (Off-Topic): NO consultar PostgreSQL ni invocar Gemma 4 E2B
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

    private boolean isTrivialOrBanalOffTopic(String normalized, Set<String> tokens) {
        if (normalized.isBlank()) return true;
        String alnumOnly = normalized.replaceAll("[^a-z0-9]", "");
        if (alnumOnly.length() < 2) return true;
        if (REPEATED_CHAR_PATTERN.matcher(alnumOnly).matches()) return true;
        if (REPEATED_LAUGH_PATTERN.matcher(alnumOnly).matches()) return true;

        for (String phrase : BANAL_OR_ROLEPLAY_PHRASES) {
            if (normalized.contains(phrase)) {
                return true;
            }
        }
        for (String token : tokens) {
            if (BANAL_TOKENS.contains(token)) {
                return true;
            }
        }
        // Gibberish de una sola palabra sin vocales (excepto acrónimos del dominio como qr, curp, csv, sse, pdf)
        if (tokens.size() == 1) {
            String single = tokens.iterator().next();
            if (single.length() >= 5
                    && !single.matches(".*[aeiou0-9].*")
                    && !single.equals("curp")
                    && !single.equals("html")
                    && !single.equals("xlsx")) {
                return true;
            }
        }
        return false;
    }

    private boolean mentionsAdministrativeUsers(String normalized) {
        for (String phrase : ADMIN_USER_PHRASES) {
            if (normalized.contains(phrase)) {
                return true;
            }
        }
        return false;
    }

    private boolean isTemplateResetQuestion(String normalized) {
        boolean mentionsReset = normalized.contains("restaurar diseno")
                || normalized.contains("diseno original")
                || normalized.contains("restablecer plantilla")
                || normalized.contains("resetear plantilla")
                || normalized.contains("reset de plantilla")
                || normalized.contains("reset plantilla")
                || (normalized.contains("restaurar") && (normalized.contains("plantilla") || normalized.contains("credencial") || normalized.contains("diploma")));
        return mentionsReset;
    }

    private boolean isDestructiveDatabaseRequest(String normalized) {
        if (SQL_DESTRUCTIVE_PATTERN.matcher(normalized).find()) {
            return true;
        }
        if (IMPERATIVE_DELETE_PATTERN.matcher(normalized).find()) {
            // Permitir preguntas puramente conceptuales/informativas (ej. "diferencia entre dar de baja y eliminar")
            if (INFORMATIONAL_LIFECYCLE_PATTERN.matcher(normalized).find()
                    && !normalized.contains("elimina al ")
                    && !normalized.contains("elimina el ")
                    && !normalized.contains("elimina la ")
                    && !normalized.contains("elimina este ")
                    && !normalized.contains("borra al ")
                    && !normalized.contains("borra el ")
                    && !normalized.contains("borra la ")
                    && !normalized.contains("borra todos")
                    && !normalized.contains("elimina todos")) {
                return false;
            }
            return true;
        }
        return false;
    }

    private String resolvePrimaryModuleForDeleteGuide(AiUserRole role, Map<String, Integer> scores, String effectiveView) {
        if (!scores.isEmpty()) {
            return scores.entrySet().stream()
                    .max(Map.Entry.comparingByValue())
                    .map(Map.Entry::getKey)
                    .orElse(null);
        }
        return mapViewToPrimaryModule(role, effectiveView);
    }

    private String buildReadOnlyManualGuide(AiUserRole role, String module) {
        String header = "Por seguridad, el asistente IA es estrictamente de solo lectura y no puede eliminar, dar de baja ni ejecutar borrados en la base de datos.\n\n**Cómo hacerlo manualmente:**\n";
        if (module == null) {
            return header
                    + "1. Abre el módulo correspondiente en el menú lateral (**Alumnos**, "
                    + (role == AiUserRole.SUPER_ADMIN ? "**Docentes**, **Usuarios**, " : "**Usuarios de Alumnos**, ")
                    + "**Talleres**, **Inscripciones**, **Horarios** o **Pagos**).\n"
                    + "2. Ubica el registro y abre el menú de acciones (**tres puntos ⋮**) o el botón **Eliminar**.\n"
                    + "3. Selecciona la opción deseada y confirma en el cuadro de confirmación.";
        }
        return switch (module) {
            case "alumnos" -> header
                    + "1. Ve al módulo **Alumnos** en el menú lateral.\n"
                    + "2. Ubica al alumno y abre el menú de acciones (**tres puntos ⋮**).\n"
                    + "3. Elige **Dar de baja** (cambia su estatus a `INACTIVO` sin perder historial) o **Eliminar alumno** al final del menú para borrado definitivo y confirma.";
            case "docentes" -> role == AiUserRole.SUPER_ADMIN
                    ? header
                    + "1. Ve al módulo **Docentes** en el menú lateral.\n"
                    + "2. Ubica al docente y abre el menú de acciones (**tres puntos ⋮**).\n"
                    + "3. Elige **Dar de baja** (cambia su estatus a `INACTIVO`) o **Eliminar docente** al final del menú para borrado definitivo y confirma."
                    : SUPERVISOR_RESTRICTED_REPLY;
            case "usuarios", "usuarios-alumnos" -> header
                    + "1. Ve al módulo **" + (role == AiUserRole.SUPER_ADMIN ? "Usuarios" : "Usuarios de Alumnos") + "** en el menú lateral.\n"
                    + "2. Ubica la cuenta y abre el menú de acciones (**tres puntos ⋮**).\n"
                    + "3. Elige **Dar de baja** (cambia a `INACTIVO`) o **Eliminar usuario** al final del menú y confirma.";
            case "talleres" -> header
                    + "1. Ve al módulo **Talleres** (Cursos y Talleres) en el menú lateral.\n"
                    + "2. Selecciona el taller, grupo o categoría de edad que deseas quitar.\n"
                    + "3. Presiona el botón **Eliminar** en la tarjeta/fila correspondiente y confirma.";
            case "inscripciones" -> header
                    + "1. Ve al módulo **Inscripciones** en el menú lateral.\n"
                    + "2. Ubica la inscripción del alumno y abre sus acciones.\n"
                    + "3. Selecciona **Dar de baja** o **Eliminar** y confirma la operación.";
            case "pagos" -> header
                    + "1. Ve al módulo **Pagos** en el menú lateral.\n"
                    + "2. Localiza el pago por folio o alumno.\n"
                    + (role == AiUserRole.SUPER_ADMIN
                    ? "3. Abre el menú de acciones del registro y selecciona **Eliminar** confirmando en el diálogo."
                    : "3. El rol Supervisor no puede eliminar pagos registrados; solicita la eliminación al Super Administrador.");
            case "horarios" -> header
                    + "1. Ve al módulo **Horarios** en el menú lateral.\n"
                    + "2. Ubica el bloque de horario del grupo.\n"
                    + "3. Presiona **Eliminar** en esa fila y confirma.";
            default -> header
                    + "1. Abre el módulo correspondiente en el menú lateral.\n"
                    + "2. Ubica el registro y usa el menú de acciones (**tres puntos ⋮**) o botón **Eliminar**.\n"
                    + "3. Confirma la acción en el modal de seguridad.";
        };
    }

    private List<String> resolveModulesForGenericView(AiUserRole role, String effectiveView) {
        String primary = mapViewToPrimaryModule(role, effectiveView);
        if (primary != null) {
            if ("dashboard".equals(effectiveView) || "reportes".equals(effectiveView) || "configuracion".equals(effectiveView)) {
                return List.of("alumnos", "pagos");
            }
            return List.of(primary);
        }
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
            boolean matchesElongated = ELONGATED_GREETING_PATTERN.matcher(t).matches();
            if (!GREETING_WORDS.contains(t) && !matchesElongated) {
                return false;
            }
            if ("hola".equals(t) || "buenas".equals(t) || "buenos".equals(t) || "saludos".equals(t)
                    || "hey".equals(t) || "gracias".equals(t) || matchesElongated) {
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
                "recargos", "folio", "pag-", "cartera", "monto", "montos",
                "cuota", "cuotas", "costo", "costos", "cobra inscripcion",
                "costo inscripcion", "costo mensualidad", "descuento", "primer mes"
        ));

        map.put("alumnos", List.of(
                "alumno", "alumnos", "estudiante", "estudiantes", "matricula", "matriculas",
                "padron", "alu-", "alumnado", "inscrito", "inscritos", "curp",
                "excel", "csv", "carga masiva", "importar", "importacion",
                "estatus", "activo", "activos", "inactivo", "inactivos",
                "reactivar", "activar", "dar de baja", "dados de baja", "baja", "bajas",
                "sse", "tiempo real"
        ));

        map.put("inscripciones", List.of(
                "inscripcion", "inscripciones", "inscrito", "inscritos", "inscrita", "inscritas",
                "ver grupo"
        ));

        map.put("docentes", List.of(
                "docente", "docentes", "maestro", "maestros", "profesor", "profesores",
                "instructor", "instructores", "tallerista", "talleristas", "doc-",
                "planta docente", "multiples docentes"
        ));

        map.put("talleres", List.of(
                "taller", "talleres", "curso", "cursos", "grupo", "grupos", "cupo", "cupos",
                "disciplina", "disciplinas", "ciclo", "oferta", "ofertas", "ocupacion",
                "categoria", "categorias", "rango de edad", "ver grupo",
                "cobra inscripcion", "costo inscripcion", "costo mensualidad"
        ));

        map.put("horarios", List.of(
                "horario", "horarios", "clase", "clases", "dia", "dias", "hora", "horas",
                "programacion", "lunes", "martes", "miercoles", "jueves", "viernes", "sabado", "domingo"
        ));

        map.put("asistencias", List.of(
                "asistencia", "asistencias", "falta", "faltas", "qr", "escaneo", "escaner",
                "entrada", "retardo", "retardos", "inasistencia", "inasistencias", "pase de lista"
        ));

        map.put("credenciales", List.of(
                "credencial", "credenciales", "credencial qr", "diploma", "diplomas",
                "constancia", "constancias", "plantilla", "plantillas",
                "restaurar diseno", "diseno original", "reset plantilla"
        ));

        map.put("usuarios", List.of(
                "usuario", "usuarios", "cuenta", "cuentas", "acceso", "accesos",
                "crear acceso", "acceso usuario", "administrador", "administradores",
                "super admin", "super administrador", "superadmin"
        ));

        map.put("roles", List.of(
                "rol", "roles", "permiso", "permisos", "gobernanza"
        ));

        map.put("bitacora", List.of(
                "bitacora", "auditoria", "actividad reciente", "registro de actividad",
                "eventos", "usuario responsable", "quien hizo", "quien creo", "quien modifico", "quien elimino"
        ));

        map.put("monetizacion", List.of(
                "monetizacion", "finanzas", "financiero", "financieros",
                "ingresos globales", "ingresos totales", "recaudacion total", "reporte financiero"
        ));

        return Collections.unmodifiableMap(map);
    }
}
