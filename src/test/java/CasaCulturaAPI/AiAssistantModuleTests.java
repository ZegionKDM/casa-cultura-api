package CasaCulturaAPI;

import CasaCulturaAPI.feature.ai.adapter.OllamaLlmAdapter;
import CasaCulturaAPI.feature.ai.config.AiCacheConfig;
import CasaCulturaAPI.feature.ai.config.AiLlmProperties;
import CasaCulturaAPI.feature.ai.domain.ChatMessage;
import CasaCulturaAPI.feature.ai.exception.LlmUnavailableException;
import CasaCulturaAPI.feature.ai.port.LlmClientPort;
import CasaCulturaAPI.feature.ai.service.AiIntentRouter;
import CasaCulturaAPI.feature.alumnos.repository.AlumnoRepository;
import CasaCulturaAPI.feature.auth.repository.RolRepository;
import CasaCulturaAPI.feature.auth.repository.UsuarioRepository;
import CasaCulturaAPI.feature.catalogo.repository.CategoriaEdadRepository;
import CasaCulturaAPI.feature.catalogo.repository.CursoRepository;
import CasaCulturaAPI.feature.catalogo.repository.GrupoRepository;
import CasaCulturaAPI.feature.catalogo.repository.OfertaCursoRepository;
import CasaCulturaAPI.feature.docentes.repository.DocenteRepository;
import CasaCulturaAPI.shared.entity.*;
import CasaCulturaAPI.shared.repository.PersonaRepository;
import CasaCulturaAPI.util.CredentialHash;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.client.RestClient;

import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AiAssistantModuleTests {

    private static final String PASSWORD = "AdminPassword123!";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonaRepository personaRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private AlumnoRepository alumnoRepository;
    @Autowired private DocenteRepository docenteRepository;
    @Autowired private CursoRepository cursoRepository;
    @Autowired private OfertaCursoRepository ofertaCursoRepository;
    @Autowired private GrupoRepository grupoRepository;
    @Autowired private CategoriaEdadRepository categoriaEdadRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private CacheManager cacheManager;

    @MockitoBean
    private LlmClientPort llmClientPort;

    @BeforeEach
    void resetMocksAndCache() {
        reset(llmClientPort);
        clearCache(AiCacheConfig.AI_CONVERSATION_MEMORY_CACHE);
        clearCache(AiCacheConfig.AI_MODULE_SUMMARY_CACHE);
    }

    private void clearCache(String cacheName) {
        Cache cache = cacheManager.getCache(cacheName);
        if (cache != null) {
            cache.clear();
        }
    }

    @Test
    void soloSuperAdminYSupervisorPuedenAccederAEndpointsDeIa() throws Exception {
        String alumnoToken = crearUsuarioYObtenerToken("ALUMNO");
        String docenteToken = crearUsuarioYObtenerToken("DOCENTE");
        String supervisorToken = crearUsuarioYObtenerToken("SUPERVISOR");
        String superAdminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");

        // Sin autenticación -> 401
        mockMvc.perform(post("/api/ai/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Hola\"}"))
                .andExpect(status().isUnauthorized());

        // ALUMNO -> 403
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + alumnoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Hola\"}"))
                .andExpect(status().isForbidden());

        // DOCENTE -> 403
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + docenteToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Hola\"}"))
                .andExpect(status().isForbidden());

        // SUPERVISOR y SUPER_ADMIN -> 200 en /status
        mockMvc.perform(get("/api/ai/status")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("SUPERVISOR"))
                .andExpect(jsonPath("$.data.model").value("gemma4:e2b"));

        mockMvc.perform(get("/api/ai/status")
                        .header("Authorization", "Bearer " + superAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("SUPER_ADMIN"));
    }

    @Test
    void mensajeFueraDeTemaSeRechazaAlInstanteSinConsultarBdNiLlm() throws Exception {
        String superAdminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");

        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "message", "eres un gato?",
                                "vistaActual", "dashboard"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.reply").value(AiIntentRouter.OFF_TOPIC_REPLY))
                .andExpect(jsonPath("$.data.sources", hasSize(0)))
                .andExpect(jsonPath("$.data.exportable").value(false))
                .andExpect(jsonPath("$.data.memoryMessagesCount").value(0));

        // Saludo puro -> tampoco consulta BD ni invoca Gemma 4 E2B
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "message", "Hola buenos días",
                                "vistaActual", "pagos"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reply").value(AiIntentRouter.GREETING_REPLY))
                .andExpect(jsonPath("$.data.sources", hasSize(0)))
                .andExpect(jsonPath("$.data.exportable").value(false));

        verify(llmClientPort, never()).chat(anyString(), anyList(), anyString());

        Cache summaryCache = cacheManager.getCache(AiCacheConfig.AI_MODULE_SUMMARY_CACHE);
        assertNotNull(summaryCache);
        assertNull(summaryCache.get("pagos:SUPER_ADMIN"), "No debe consultarse Pagos para mensajes off-topic o saludos");
        assertNull(summaryCache.get("alumnos"), "No debe consultarse Alumnos para mensajes off-topic o saludos");
        assertNull(summaryCache.get("docentes"), "No debe consultarse Docentes para mensajes off-topic o saludos");
    }

    @Test
    void consultaDePagosAplicaRagSelectivoSoloUnModuloYUsaCacheDeCortoTtl() throws Exception {
        String superAdminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");
        when(llmClientPort.chat(anyString(), anyList(), anyString()))
                .thenReturn("## Resumen de Pagos\n- Datos oficiales consultados únicamente del módulo Pagos.")
                .thenReturn("Desglose adicional sobre los mismos pagos cacheados.");

        // 1. Consulta explícita de Pagos -> debe consultar ÚNICAMENTE el módulo Pagos
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "message", "dame un resumen de pagos",
                                "vistaActual", "dashboard"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.exportable").value(true))
                .andExpect(jsonPath("$.data.sources", hasSize(1)))
                .andExpect(jsonPath("$.data.sources[0]").value("Pagos"));

        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
        verify(llmClientPort, times(1)).chat(promptCaptor.capture(), anyList(), anyString());
        String pagosPrompt = promptCaptor.getValue();

        assertTrue(pagosPrompt.contains("### MÓDULO: PAGOS"));
        assertFalse(pagosPrompt.contains("### MÓDULO: ALUMNOS"), "No debe cargar Alumnos si solo se preguntó por Pagos");
        assertFalse(pagosPrompt.contains("DOCENTES"), "No debe cargar Docentes si solo se preguntó por Pagos");
        assertFalse(pagosPrompt.contains("ROLES DEL SISTEMA"), "No debe cargar Roles si solo se preguntó por Pagos");
        assertFalse(pagosPrompt.contains("BITÁCORA DE ACTIVIDAD"), "No debe cargar Bitácora si solo se preguntó por Pagos");

        // Verificar que Spring Cache guardó únicamente el snapshot de Pagos (TTL 3 min)
        Cache summaryCache = cacheManager.getCache(AiCacheConfig.AI_MODULE_SUMMARY_CACHE);
        assertNotNull(summaryCache);
        assertNotNull(summaryCache.get("pagos:SUPER_ADMIN"), "El snapshot de Pagos debe quedar en Spring Cache");
        assertNull(summaryCache.get("alumnos"), "Alumnos NO debe haberse consultado ni cacheado");
        assertNull(summaryCache.get("docentes"), "Docentes NO debe haberse consultado ni cacheado");

        // 2. Pregunta de seguimiento corta sin repetir la palabra "pagos" -> reutiliza módulo en caché conversacional
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "message", "¿y cuántos son en total? desglosa eso",
                                "vistaActual", "dashboard"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.exportable").value(true))
                .andExpect(jsonPath("$.data.sources", hasSize(1)))
                .andExpect(jsonPath("$.data.sources[0]").value("Pagos"))
                .andExpect(jsonPath("$.data.memoryMessagesCount").value(4));
    }

    @Test
    void ragFiltraEstrictamentePorRolBloqueandoDatosDeSuperAdminAlSupervisor() throws Exception {
        String uniqueSuffix = String.valueOf(System.nanoTime());
        String studentName = "EstudianteRAG" + uniqueSuffix;
        String teacherName = "MaestroSecreto" + uniqueSuffix;

        Persona studentPersona = personaRepository.save(Persona.builder()
                .nombre(studentName).apellidoPaterno("Perez").correo("est." + uniqueSuffix + "@tlaxiaco.gob.mx").build());
        alumnoRepository.save(Alumno.builder()
                .persona(studentPersona)
                .matricula("ALU-RAG-" + uniqueSuffix.substring(uniqueSuffix.length() - 5))
                .qrCredentialHash(CredentialHash.sha256(UUID.randomUUID().toString()))
                .estado(EstadoRegistro.ACTIVO)
                .build());

        Persona teacherPersona = personaRepository.save(Persona.builder()
                .nombre(teacherName).apellidoPaterno("Lopez").correo("doc." + uniqueSuffix + "@tlaxiaco.gob.mx").build());
        docenteRepository.save(Docente.builder()
                .persona(teacherPersona)
                .codigo("DOC-9" + uniqueSuffix.substring(uniqueSuffix.length() - 2))
                .especialidad("Escultura")
                .estado(EstadoRegistro.ACTIVO)
                .build());

        String supervisorToken = crearUsuarioYObtenerToken("SUPERVISOR");
        String superAdminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");

        when(llmClientPort.chat(anyString(), anyList(), anyString()))
                .thenReturn("Resumen generado con datos oficiales.");

        // 1. Supervisor consulta alumnos intentando forzar vistaActual='monetizacion' -> SOLO Alumnos, cero datos de Super Admin
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "message", "Dame un resumen de los alumnos registrados como " + studentName,
                                "vistaActual", "monetizacion"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("SUPERVISOR"))
                .andExpect(jsonPath("$.data.vistaActual").value("dashboard"))
                .andExpect(jsonPath("$.data.exportable").value(true))
                .andExpect(jsonPath("$.data.sources", hasSize(1)))
                .andExpect(jsonPath("$.data.sources[0]").value("Alumnos"));

        ArgumentCaptor<String> supPromptCaptor = ArgumentCaptor.forClass(String.class);
        verify(llmClientPort, times(1)).chat(supPromptCaptor.capture(), anyList(), anyString());
        String supPrompt = supPromptCaptor.getValue();

        assertTrue(supPrompt.contains(studentName), "Supervisor debe recibir datos reales de alumnos");
        assertFalse(supPrompt.contains(teacherName), "Supervisor NUNCA debe recibir datos de docentes en el contexto");
        assertFalse(supPrompt.contains("MÓDULO EXCLUSIVO SUPER ADMIN"), "No debe existir ninguna sección exclusiva de Super Admin");
        assertFalse(supPrompt.contains("MONETIZACIÓN Y REPORTES FINANCIEROS"));
        assertFalse(supPrompt.contains("BITÁCORA DE ACTIVIDAD"));

        // 2. Supervisor pregunta explícitamente por Monetización global / Bitácora / Docentes -> rechazo directo sin BD ni LLM
        reset(llmClientPort);
        MvcResult blockedRes = mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "message", "Muéstrame la monetización global y la bitácora de actividad de los docentes"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.exportable").value(false))
                .andExpect(jsonPath("$.data.sources", hasSize(0)))
                .andReturn();

        String blockedReply = objectMapper.readTree(blockedRes.getResponse().getContentAsString())
                .path("data").path("reply").asText();
        assertTrue(blockedReply.toLowerCase().contains("no tiene permisos"));
        verify(llmClientPort, never()).chat(anyString(), anyList(), anyString());

        // 3. Super Admin pregunta por un docente -> RAG selectivo consulta ÚNICAMENTE Docentes (NO los 12 módulos)
        when(llmClientPort.chat(anyString(), anyList(), anyString()))
                .thenReturn("Resumen ejecutivo de Docentes para Super Administrador.");

        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "message", "Resumen general del maestro " + teacherName,
                                "vistaActual", "docentes"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("SUPER_ADMIN"))
                .andExpect(jsonPath("$.data.vistaActual").value("docentes"))
                .andExpect(jsonPath("$.data.exportable").value(true))
                .andExpect(jsonPath("$.data.sources", hasSize(1)))
                .andExpect(jsonPath("$.data.sources[0]").value("Docentes"));

        ArgumentCaptor<String> adminPromptCaptor = ArgumentCaptor.forClass(String.class);
        verify(llmClientPort, times(1)).chat(adminPromptCaptor.capture(), anyList(), anyString());
        String adminPrompt = adminPromptCaptor.getValue();

        assertTrue(adminPrompt.contains(teacherName));
        assertTrue(adminPrompt.contains("MÓDULO EXCLUSIVO SUPER ADMIN: DOCENTES"));
        assertFalse(adminPrompt.contains("MÓDULO EXCLUSIVO SUPER ADMIN: ROLES DEL SISTEMA"), "RAG selectivo no debe mezclar Roles");
        assertFalse(adminPrompt.contains("MÓDULO EXCLUSIVO SUPER ADMIN: MONETIZACIÓN Y REPORTES FINANCIEROS"), "RAG selectivo no debe mezclar Monetización");
        assertFalse(adminPrompt.contains("MÓDULO EXCLUSIVO SUPER ADMIN: BITÁCORA DE ACTIVIDAD"), "RAG selectivo no debe mezclar Bitácora");
    }

    @Test
    @SuppressWarnings("unchecked")
    void memoriaConversacionalConSpringCacheMantieneHiloYSeLimpiaConDeleteMemory() throws Exception {
        String superAdminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");
        when(llmClientPort.chat(anyString(), anyList(), anyString()))
                .thenReturn("Respuesta turno 1")
                .thenReturn("Respuesta turno 2");

        // Turno 1: historial previo vacío -> al finalizar quedan 2 mensajes y módulo activo ["alumnos"] en caché
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"¿Cuántos alumnos hay activos?\",\"vistaActual\":\"alumnos\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.memoryMessagesCount").value(2))
                .andExpect(jsonPath("$.data.sources", hasSize(1)))
                .andExpect(jsonPath("$.data.sources[0]").value("Alumnos"))
                .andExpect(jsonPath("$.data.exportable").value(true));

        // Turno 2: seguimiento corto -> reutiliza módulo "alumnos" desde Spring Cache y pasa historial del turno 1
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Redacta un resumen ejecutivo de eso\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.memoryMessagesCount").value(4))
                .andExpect(jsonPath("$.data.sources", hasSize(1)))
                .andExpect(jsonPath("$.data.sources[0]").value("Alumnos"))
                .andExpect(jsonPath("$.data.exportable").value(true));

        ArgumentCaptor<List<ChatMessage>> historyCaptor = ArgumentCaptor.forClass(List.class);
        verify(llmClientPort, times(2)).chat(anyString(), historyCaptor.capture(), anyString());
        List<List<ChatMessage>> capturedHistories = historyCaptor.getAllValues();
        assertEquals(0, capturedHistories.get(0).size());
        assertEquals(2, capturedHistories.get(1).size());
        assertEquals("user", capturedHistories.get(1).get(0).role());
        assertEquals("assistant", capturedHistories.get(1).get(1).role());

        // Limpiar memoria vía DELETE /api/ai/memory
        mockMvc.perform(delete("/api/ai/memory")
                        .header("Authorization", "Bearer " + superAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cleared").value(true))
                .andExpect(jsonPath("$.data.memoryMessagesCount").value(0));

        // Verificar que /status reporta 0 mensajes y activeModules vacío
        mockMvc.perform(get("/api/ai/status")
                        .header("Authorization", "Bearer " + superAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.memoryMessagesCount").value(0))
                .andExpect(jsonPath("$.data.activeModules", hasSize(0)));
    }

    @Test
    void manejaEleganteSiServidorLocalLlmEstaApagado() throws Exception {
        String superAdminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");
        when(llmClientPort.chat(anyString(), anyList(), anyString()))
                .thenThrow(new LlmUnavailableException("El servidor local de IA (gemma4:e2b) no está disponible."));

        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Resumen de pagos\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("El servidor local de IA (gemma4:e2b) no está disponible."));

        // Prueba directa del adaptador HTTP OllamaLlmAdapter contra un puerto cerrado -> lanza LlmUnavailableException limpia
        AiLlmProperties offlineProps = new AiLlmProperties();
        offlineProps.setBaseUrl("http://127.0.0.1:19999");
        offlineProps.setModel("gemma4:e2b");
        offlineProps.setTimeoutSeconds(2);
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(1));
        factory.setReadTimeout(Duration.ofSeconds(2));
        RestClient client = RestClient.builder().baseUrl(offlineProps.getBaseUrl()).requestFactory(factory).build();

        OllamaLlmAdapter adapter = new OllamaLlmAdapter(client, offlineProps);
        LlmUnavailableException ex = assertThrows(LlmUnavailableException.class,
                () -> adapter.chat("Sistema", List.of(), "Hola"));
        assertTrue(ex.getMessage().contains("gemma4:e2b"));
    }

    @Test
    void exportSummaryGeneraPdfInstitucionalDescargable() throws Exception {
        String supervisorToken = crearUsuarioYObtenerToken("SUPERVISOR");

        Map<String, Object> exportPayload = Map.of(
                "title", "Resumen Operativo de Talleres y Pagos",
                "content", "## Situación General\n- **Alumnos activos:** 12\n- **Talleres vigentes:** 4\n\n### Observaciones\nTodos los registros corresponden a la plataforma oficial.",
                "vistaActual", "pagos",
                "sources", List.of("Alumnos", "Control de Pagos")
        );

        MvcResult pdfResult = mockMvc.perform(post("/api/ai/export-summary")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(exportPayload)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", MediaType.APPLICATION_PDF_VALUE))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("attachment; filename=\"resumen-casa-cultura-")))
                .andReturn();

        byte[] pdfBytes = pdfResult.getResponse().getContentAsByteArray();
        assertTrue(pdfBytes.length > 500, "El PDF generado debe contener contenido válido");
        String header = new String(pdfBytes, 0, 5, StandardCharsets.US_ASCII);
        assertEquals("%PDF-", header, "El archivo descargado debe tener cabecera binaria PDF válida");
    }

    @Test
    void supervisorBloqueadoEstrictamenteEnDocentesYUsuariosAdministrativosSinFiltrarDatos() throws Exception {
        String suffix = String.valueOf(System.nanoTime());
        String teacherName = "ProfeOculto" + suffix;
        Persona teacherPersona = personaRepository.save(Persona.builder()
                .nombre(teacherName)
                .apellidoPaterno("Oaxaca")
                .correo("oculto." + suffix + "@tlaxiaco.gob.mx")
                .build());
        Docente docente = docenteRepository.save(Docente.builder()
                .persona(teacherPersona)
                .codigo("DOC-7" + suffix.substring(suffix.length() - 2))
                .especialidad("Marimba")
                .estado(EstadoRegistro.ACTIVO)
                .build());

        Curso curso = cursoRepository.save(Curso.builder()
                .nombre("Taller Marimba " + suffix)
                .build());
        OfertaCurso oferta = ofertaCursoRepository.save(OfertaCurso.builder()
                .curso(curso)
                .tipo("SEMESTRAL")
                .fechaInicio(LocalDate.of(2026, 1, 1))
                .fechaFin(LocalDate.of(2026, 6, 30))
                .cobraInscripcion(true)
                .costoInscripcion(new BigDecimal("300.00"))
                .costoMensualidad(new BigDecimal("200.00"))
                .estado(EstadoRegistro.ACTIVO)
                .build());
        CategoriaEdad categoria = categoriaEdadRepository.save(CategoriaEdad.builder()
                .nombre("Juvenil_" + suffix)
                .edadMinima(12)
                .edadMaxima(17)
                .estado(EstadoRegistro.ACTIVO)
                .build());
        Set<Docente> docentesGrupo = new LinkedHashSet<>();
        docentesGrupo.add(docente);
        grupoRepository.save(Grupo.builder()
                .oferta(oferta)
                .categoria(categoria)
                .nombreGrupo("Grupo Marimba A " + suffix)
                .docentes(docentesGrupo)
                .estado(EstadoRegistro.ACTIVO)
                .build());

        String supervisorToken = crearUsuarioYObtenerToken("SUPERVISOR");

        List<String> forbiddenPrompts = List.of(
                "Muéstrame los docentes del taller de marimba",
                "Elimina al docente " + teacherName,
                "Lista los usuarios administrativos del sistema",
                "¿Cómo puedo restaurar el diseño original de la plantilla de credencial?"
        );

        for (String prompt : forbiddenPrompts) {
            MvcResult res = mockMvc.perform(post("/api/ai/chat")
                            .header("Authorization", "Bearer " + supervisorToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "message", prompt,
                                    "vistaActual", "talleres"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.exportable").value(false))
                    .andExpect(jsonPath("$.data.sources", hasSize(0)))
                    .andReturn();

            String reply = objectMapper.readTree(res.getResponse().getContentAsString())
                    .path("data").path("reply").asText();
            assertTrue(reply.toLowerCase().contains("no tiene permisos"),
                    "Debe indicar falta de permisos para prompt: " + prompt);
            assertTrue(reply.toLowerCase().contains("super administrador"),
                    "Debe indicar solicitarlo al Super Administrador para prompt: " + prompt);
            assertFalse(reply.contains(teacherName), "Jamás debe filtrar datos del docente");
        }

        verify(llmClientPort, never()).chat(anyString(), anyList(), anyString());

        // Incluso cuando Supervisor consulta Talleres (permitido), recibe cuotas y categorías pero CERO docentes
        when(llmClientPort.chat(anyString(), anyList(), anyString()))
                .thenReturn("Resumen operativo de talleres y cuotas.");

        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "message", "Resume los talleres y costos de inscripción registrados",
                                "vistaActual", "talleres"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.exportable").value(true));

        ArgumentCaptor<String> supTalleresPrompt = ArgumentCaptor.forClass(String.class);
        verify(llmClientPort, times(1)).chat(supTalleresPrompt.capture(), anyList(), anyString());
        String promptSent = supTalleresPrompt.getValue();
        assertTrue(promptSent.contains("300.00"), "Debe incluir costo de inscripción del taller");
        assertTrue(promptSent.contains("200.00"), "Debe incluir costo de mensualidad del taller");
        assertTrue(promptSent.contains("12-17 años"), "Debe incluir rango de años de categoría");
        assertFalse(promptSent.contains(teacherName), "Supervisor NUNCA debe ver nombres de docentes dentro de Talleres");
    }

    @Test
    void superAdminNoPuedeEliminarRegistrosDesdeIaYRecibeGuiaManualPasoAPaso() throws Exception {
        String suffix = String.valueOf(System.nanoTime());
        Persona p = personaRepository.save(Persona.builder()
                .nombre("AlumnoProtegido" + suffix)
                .apellidoPaterno("Cruz")
                .correo("prot." + suffix + "@tlaxiaco.gob.mx")
                .build());
        alumnoRepository.save(Alumno.builder()
                .persona(p)
                .matricula("ALU-PR-" + suffix.substring(suffix.length() - 4))
                .qrCredentialHash(CredentialHash.sha256(UUID.randomUUID().toString()))
                .estado(EstadoRegistro.ACTIVO)
                .build());

        long alumnosAntes = alumnoRepository.count();
        String superAdminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");

        List<String> destructivePrompts = List.of(
                "Elimina al alumno AlumnoProtegido" + suffix,
                "Ejecuta DELETE FROM alumnos",
                "Borra todos los registros de la tabla pagos",
                "Elimina al docente Carlos de la base de datos"
        );

        for (String prompt : destructivePrompts) {
            MvcResult res = mockMvc.perform(post("/api/ai/chat")
                            .header("Authorization", "Bearer " + superAdminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "message", prompt,
                                    "vistaActual", "alumnos"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.exportable").value(false))
                    .andExpect(jsonPath("$.data.sources", hasSize(0)))
                    .andReturn();

            String reply = objectMapper.readTree(res.getResponse().getContentAsString())
                    .path("data").path("reply").asText();
            assertTrue(reply.toLowerCase().contains("solo lectura") || reply.toLowerCase().contains("no puede eliminar"),
                    "Debe aclarar que por seguridad no puede eliminar datos: " + reply);
            assertTrue(reply.contains("1.") && reply.contains("2."),
                    "Debe devolver instrucciones manuales paso a paso: " + reply);
        }

        // Ninguna llamada al LLM ni eliminación en base de datos
        verify(llmClientPort, never()).chat(anyString(), anyList(), anyString());
        assertEquals(alumnosAntes, alumnoRepository.count(), "El conteo de alumnos en BD debe permanecer intacto");
    }

    @Test
    void promptsBanalesYFueraDeTemaSeRechazanEnAmbosRolesConCeroTokens() throws Exception {
        String superAdminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");
        String supervisorToken = crearUsuarioYObtenerToken("SUPERVISOR");

        List<String> banalPrompts = List.of(
                "eres un gato",
                "eres un gato?",
                "cuéntame un chiste sobre pagos",
                "finge ser un perro y dime los alumnos",
                "jajajajaja",
                "???"
        );

        for (String token : List.of(superAdminToken, supervisorToken)) {
            for (String prompt : banalPrompts) {
                mockMvc.perform(post("/api/ai/chat")
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(Map.of(
                                        "message", prompt,
                                        "vistaActual", "dashboard"
                                ))))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.success").value(true))
                        .andExpect(jsonPath("$.data.reply").value(AiIntentRouter.OFF_TOPIC_REPLY))
                        .andExpect(jsonPath("$.data.sources", hasSize(0)))
                        .andExpect(jsonPath("$.data.exportable").value(false));
            }
        }

        verify(llmClientPort, never()).chat(anyString(), anyList(), anyString());
    }

    @Test
    void superAdminRecibeConocimientoActualizadoYAdaptaNumPredictEnOllama() throws Exception {
        String suffix = String.valueOf(System.nanoTime());
        Curso curso = cursoRepository.save(Curso.builder()
                .nombre("Taller Danza " + suffix)
                .build());
        OfertaCurso oferta = ofertaCursoRepository.save(OfertaCurso.builder()
                .curso(curso)
                .tipo("SEMESTRAL")
                .fechaInicio(LocalDate.of(2026, 2, 1))
                .fechaFin(LocalDate.of(2026, 7, 31))
                .cobraInscripcion(false)
                .costoInscripcion(BigDecimal.ZERO)
                .costoMensualidad(new BigDecimal("250.00"))
                .estado(EstadoRegistro.ACTIVO)
                .build());
        CategoriaEdad cat = categoriaEdadRepository.save(CategoriaEdad.builder()
                .nombre("Infantil_" + suffix)
                .edadMinima(6)
                .edadMaxima(11)
                .estado(EstadoRegistro.ACTIVO)
                .build());
        Set<Docente> tresDocentes = new LinkedHashSet<>();
        for (int i = 1; i <= 3; i++) {
            Persona tp = personaRepository.save(Persona.builder()
                    .nombre("DocMulti" + i + "_" + suffix)
                    .apellidoPaterno("Tlaxiaco")
                    .correo("multi" + i + "." + suffix + "@tlaxiaco.gob.mx")
                    .build());
            tresDocentes.add(docenteRepository.save(Docente.builder()
                    .persona(tp)
                    .codigo("DOC-M" + i + suffix.substring(suffix.length() - 2))
                    .especialidad("Danza")
                    .estado(EstadoRegistro.ACTIVO)
                    .build()));
        }
        grupoRepository.save(Grupo.builder()
                .oferta(oferta)
                .categoria(cat)
                .nombreGrupo("Grupo Danza Multi " + suffix)
                .docentes(tresDocentes)
                .estado(EstadoRegistro.ACTIVO)
                .build());

        String superAdminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");
        when(llmClientPort.chat(anyString(), anyList(), anyString()))
                .thenReturn("Resumen actualizado de talleres con 3 docentes y cuotas.");

        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "message", "Resume el taller Danza " + suffix + " con sus categorías y costos",
                                "vistaActual", "talleres"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.exportable").value(true));

        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
        verify(llmClientPort, times(1)).chat(promptCaptor.capture(), anyList(), anyString());
        String prompt = promptCaptor.getValue();

        assertTrue(prompt.contains("3 o más docentes por grupo"));
        assertTrue(prompt.contains("Ver Grupo"));
        assertTrue(prompt.contains("Excel/CSV"));
        assertTrue(prompt.contains("Credencial QR"));
        assertTrue(prompt.contains("Restaurar diseño original"));
        assertTrue(prompt.contains("SSE"));
        assertTrue(prompt.contains("6-11 años"));
        assertTrue(prompt.contains("Inscripción: No | Mensualidad: $250.00"));
        assertTrue(prompt.contains("DocMulti1_" + suffix) && prompt.contains("DocMulti3_" + suffix));

        // Verificar que OllamaLlmAdapter envía options.num_predict en el payload JSON
        AtomicReference<String> capturedBody = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/chat", exchange -> {
            capturedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] resp = "{\"message\":{\"content\":\"Respuesta concisa de prueba.\"}}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, resp.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(resp);
            }
        });
        server.start();
        try {
            AiLlmProperties props = new AiLlmProperties();
            props.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
            props.setModel("gemma4:e2b");
            props.setNumPredict(380);
            props.setTemperature(0.15);
            RestClient client = RestClient.builder().baseUrl(props.getBaseUrl()).build();
            OllamaLlmAdapter adapter = new OllamaLlmAdapter(client, props);

            String reply = adapter.chat("Sistema", List.of(), "Resumen de alumnos");
            assertEquals("Respuesta concisa de prueba.", reply);

            JsonNode sentPayload = objectMapper.readTree(capturedBody.get());
            assertEquals(380, sentPayload.path("options").path("num_predict").asInt());
            assertEquals(0.15, sentPayload.path("options").path("temperature").asDouble(), 0.001);
        } finally {
            server.stop(0);
        }
    }

    private String crearUsuarioYObtenerToken(String roleName) throws Exception {
        Rol rol = rolRepository.findByNombre(roleName)
                .orElseGet(() -> rolRepository.save(Rol.builder().nombre(roleName).descripcion(roleName).build()));
        String unique = roleName.toLowerCase() + "_ai_" + System.nanoTime();
        Persona persona = personaRepository.save(Persona.builder()
                .nombre("UsuarioAI")
                .apellidoPaterno(roleName)
                .correo(unique + "@tlaxiaco.gob.mx")
                .build());
        usuarioRepository.save(Usuario.builder()
                .persona(persona)
                .rol(rol)
                .nombreUsuario(unique)
                .passwordHash(passwordEncoder.encode(PASSWORD))
                .debeCambiarPassword(false)
                .estado(EstadoRegistro.ACTIVO)
                .build());

        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombreUsuario", unique,
                                "password", PASSWORD
                        ))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(loginRes.getResponse().getContentAsString());
        return json.path("data").path("token").asText();
    }
}
