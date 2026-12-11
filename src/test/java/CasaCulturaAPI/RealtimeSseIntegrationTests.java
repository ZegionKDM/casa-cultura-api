package CasaCulturaAPI;

import CasaCulturaAPI.feature.auth.repository.RolRepository;
import CasaCulturaAPI.feature.auth.repository.UsuarioRepository;
import CasaCulturaAPI.feature.realtime.dto.RealtimeEvent;
import CasaCulturaAPI.feature.realtime.service.RealtimeEventService;
import CasaCulturaAPI.shared.entity.EstadoRegistro;
import CasaCulturaAPI.shared.entity.Persona;
import CasaCulturaAPI.shared.entity.Rol;
import CasaCulturaAPI.shared.entity.Usuario;
import CasaCulturaAPI.shared.repository.PersonaRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class RealtimeSseIntegrationTests {

    private static final String PASSWORD = "RealtimePass123!";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonaRepository personaRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private RealtimeEventService realtimeEventService;

    @Test
    void sseStreamRequiereJwtYValidaRolesPermitidos() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String adminToken = crearUsuarioYObtenerToken("sse_adm_" + suffix, "SUPER_ADMIN");
        String supervisorToken = crearUsuarioYObtenerToken("sse_sup_" + suffix, "SUPERVISOR");
        String docenteToken = crearUsuarioYObtenerToken("sse_doc_" + suffix, "DOCENTE");
        String alumnoToken = crearUsuarioYObtenerToken("sse_alu_" + suffix, "ALUMNO");

        // Sin JWT -> 401
        mockMvc.perform(get("/api/v1/events/stream"))
                .andExpect(status().isUnauthorized());

        // ALUMNO -> 403
        mockMvc.perform(get("/api/v1/events/stream")
                        .header("Authorization", "Bearer " + alumnoToken))
                .andExpect(status().isForbidden());

        // SUPER_ADMIN, SUPERVISOR y DOCENTE -> 200 text/event-stream (async started) + headers anti-buffering
        for (String token : List.of(adminToken, supervisorToken, docenteToken)) {
            MvcResult res = mockMvc.perform(get("/api/v1/events/stream")
                            .header("Authorization", "Bearer " + token)
                            .accept(MediaType.TEXT_EVENT_STREAM))
                    .andExpect(request().asyncStarted())
                    .andExpect(status().isOk())
                    .andExpect(header().string("X-Accel-Buffering", "no"))
                    .andReturn();

            String cacheControl = res.getResponse().getHeader("Cache-Control");
            assertNotNull(cacheControl);
            assertTrue(cacheControl.contains("no-cache"), "Cache-Control debe incluir no-cache");
        }
    }

    @Test
    void operacionesDeEscrituraPublicanEventosSseParaModulosCorrespondientes() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String adminUsername = "sse_mut_" + suffix;
        String adminToken = crearUsuarioYObtenerToken(adminUsername, "SUPER_ADMIN");

        List<RealtimeEvent> captured = new CopyOnWriteArrayList<>();
        Runnable unregister = realtimeEventService.registerListener(captured::add);

        try {
            // 1. Alta de alumno -> ALUMNOS / CREATED
            String alumnoJson = """
                    {
                      "nombre": "Valeria",
                      "apellidoPaterno": "Sse",
                      "apellidoMaterno": "Test",
                      "fechaNacimiento": "2010-05-12",
                      "telefono": "9531112233",
                      "direccion": "Centro",
                      "correo": "valeria_%s@test.mx",
                      "matricula": "SSE-%s"
                    }
                    """.formatted(suffix, suffix.toUpperCase());

            MvcResult createAlumnoRes = mockMvc.perform(post("/api/v1/alumnos")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(alumnoJson))
                    .andExpect(status().isCreated())
                    .andReturn();

            long alumnoId = objectMapper.readTree(createAlumnoRes.getResponse().getContentAsString())
                    .path("data").path("alumno").path("id").asLong();
            assertTrue(alumnoId > 0);
            assertTrue(captured.stream().anyMatch(e ->
                    "ALUMNOS".equals(e.modulo())
                            && "CREATED".equals(e.accion())
                            && adminUsername.equals(e.actor())
                            && e.timestamp() != null));

            // 2. Baja y reactivación de alumno -> ALUMNOS / DEACTIVATED y ACTIVATED
            captured.clear();
            mockMvc.perform(patch("/api/v1/alumnos/" + alumnoId + "/desactivar")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk());
            assertTrue(captured.stream().anyMatch(e ->
                    "ALUMNOS".equals(e.modulo()) && "DEACTIVATED".equals(e.accion())));

            captured.clear();
            mockMvc.perform(patch("/api/v1/alumnos/" + alumnoId + "/activar")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk());
            assertTrue(captured.stream().anyMatch(e ->
                    "ALUMNOS".equals(e.modulo()) && "ACTIVATED".equals(e.accion())));

            // 3. Visualizar credencial NO debe disparar evento de mutación
            captured.clear();
            mockMvc.perform(post("/api/v1/alumnos/" + alumnoId + "/credencial")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk());
            assertTrue(captured.isEmpty(), "Consultar credencial no debe emitir evento de escritura SSE");

            // 4. Crear usuario de alumno -> emite ALUMNOS y USUARIOS
            captured.clear();
            mockMvc.perform(post("/api/v1/alumnos/" + alumnoId + "/usuario")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"nombreUsuario\":\"alu_sse_" + suffix + "\"}"))
                    .andExpect(status().isCreated());
            assertTrue(captured.stream().anyMatch(e -> "ALUMNOS".equals(e.modulo())));
            assertTrue(captured.stream().anyMatch(e -> "USUARIOS".equals(e.modulo())));

            // 5. Crear taller/curso -> emite TALLERES / CREATED
            captured.clear();
            mockMvc.perform(post("/api/v1/cursos")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"nombre\":\"Pintura SSE " + suffix + "\",\"descripcion\":\"Taller de prueba\"}"))
                    .andExpect(status().isCreated());
            assertTrue(captured.stream().anyMatch(e ->
                    "TALLERES".equals(e.modulo()) && "CREATED".equals(e.accion())));

            // 6. Actualizar configuración/plantilla -> emite PLANTILLAS / UPDATED
            captured.clear();
            mockMvc.perform(put("/api/v1/configuracion/institucion")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "nombreInstitucion": "Casa de la Cultura de Tlaxiaco",
                                      "nombreCorto": "SIGEC Tlaxiaco",
                                      "cicloActivo": "2026-A",
                                      "direccion": "Fray Lucero #1",
                                      "telefono": "9535520214",
                                      "correo": "casacultura@tlaxiaco.gob.mx",
                                      "director": "Dirección Cultural",
                                      "horarioAtencion": "L-V 8:00-18:00"
                                    }
                                    """))
                    .andExpect(status().isOk());
            assertTrue(captured.stream().anyMatch(e ->
                    "PLANTILLAS".equals(e.modulo()) && "UPDATED".equals(e.accion())));
        } finally {
            unregister.run();
        }
    }

    @Test
    void multiplesClientesRecibenEventoBroadcastEnTiempoReal() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String adminToken = crearUsuarioYObtenerToken("sse_b1_" + suffix, "SUPER_ADMIN");
        String supervisorToken = crearUsuarioYObtenerToken("sse_b2_" + suffix, "SUPERVISOR");

        MvcResult adminStream = mockMvc.perform(get("/api/v1/events/stream")
                        .header("Authorization", "Bearer " + adminToken)
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted())
                .andReturn();

        MvcResult supervisorStream = mockMvc.perform(get("/api/v1/events/stream")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted())
                .andReturn();

        assertTrue(realtimeEventService.getActiveConnectionsCount() >= 2);

        realtimeEventService.publish("PAGOS", "CREATED", "sse_b1_" + suffix);

        String adminBody = adminStream.getResponse().getContentAsString();
        String supervisorBody = supervisorStream.getResponse().getContentAsString();

        assertTrue(adminBody.contains("event:connected"), "Super Admin debe recibir evento connected");
        assertTrue(adminBody.contains("event:mutation"), "Super Admin debe recibir evento mutation");
        assertTrue(adminBody.contains("\"modulo\":\"PAGOS\""), "Super Admin debe recibir modulo PAGOS");

        assertTrue(supervisorBody.contains("event:connected"), "Supervisor debe recibir evento connected");
        assertTrue(supervisorBody.contains("event:mutation"), "Supervisor debe recibir evento mutation");
        assertTrue(supervisorBody.contains("\"modulo\":\"PAGOS\""), "Supervisor debe recibir modulo PAGOS");
    }

    @Test
    void superAdminYSupervisorSincronizanBidireccionalmentePorSseEnTiempoReal() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String adminUser = "sse_bi_adm_" + suffix;
        String supervisorUser = "sse_bi_sup_" + suffix;
        String adminToken = crearUsuarioYObtenerToken(adminUser, "SUPER_ADMIN");
        String supervisorToken = crearUsuarioYObtenerToken(supervisorUser, "SUPERVISOR");

        MvcResult adminStream = mockMvc.perform(get("/api/v1/events/stream")
                        .header("Authorization", "Bearer " + adminToken)
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted())
                .andExpect(status().isOk())
                .andReturn();

        MvcResult supervisorStream = mockMvc.perform(get("/api/v1/events/stream")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted())
                .andExpect(status().isOk())
                .andReturn();

        // 1. Super Admin crea un alumno -> Supervisor recibe ALUMNOS y BITACORA en su stream SSE
        MvcResult createAlumnoRes = mockMvc.perform(post("/api/v1/alumnos")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombre": "Sofia",
                                  "apellidoPaterno": "Realtime",
                                  "apellidoMaterno": "Sync",
                                  "fechaNacimiento": "2011-03-20",
                                  "telefono": "9531234567",
                                  "direccion": "Centro Tlaxiaco",
                                  "correo": "sofia_%s@test.mx",
                                  "matricula": "BI-%s"
                                }
                                """.formatted(suffix, suffix.toUpperCase())))
                .andExpect(status().isCreated())
                .andReturn();

        long alumnoId = objectMapper.readTree(createAlumnoRes.getResponse().getContentAsString())
                .path("data").path("alumno").path("id").asLong();

        // 2. Super Admin crea taller y categoría -> Supervisor recibe TALLERES y CATEGORIAS
        mockMvc.perform(post("/api/v1/cursos")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Escultura SSE " + suffix + "\",\"descripcion\":\"Taller bidireccional\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/categorias-edad")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Juvenil SSE " + suffix + "\",\"edadMinima\":12,\"edadMaxima\":17}"))
                .andExpect(status().isCreated());

        // 3. Supervisor edita el alumno -> Super Admin recibe ALUMNOS (UPDATED) con actor = supervisorUser
        mockMvc.perform(put("/api/v1/alumnos/" + alumnoId)
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombre": "Sofia Actualizada",
                                  "apellidoPaterno": "Realtime",
                                  "apellidoMaterno": "Sync",
                                  "fechaNacimiento": "2011-03-20",
                                  "telefono": "9531234567",
                                  "direccion": "Centro Tlaxiaco",
                                  "correo": "sofia_%s@test.mx",
                                  "matricula": "BI-%s"
                                }
                                """.formatted(suffix, suffix.toUpperCase())))
                .andExpect(status().isOk());

        String supervisorBody = supervisorStream.getResponse().getContentAsString();
        String adminBody = adminStream.getResponse().getContentAsString();

        assertTrue(supervisorBody.contains("\"modulo\":\"ALUMNOS\""), "Supervisor debe recibir evento ALUMNOS de Super Admin");
        assertTrue(supervisorBody.contains("\"modulo\":\"TALLERES\""), "Supervisor debe recibir evento TALLERES de Super Admin");
        assertTrue(supervisorBody.contains("\"modulo\":\"CATEGORIAS\""), "Supervisor debe recibir evento CATEGORIAS de Super Admin");
        assertTrue(supervisorBody.contains("\"modulo\":\"BITACORA\""), "Supervisor debe recibir evento BITACORA");
        assertTrue(supervisorBody.contains("\"actor\":\"" + adminUser + "\""), "Supervisor debe recibir actor Super Admin");

        assertTrue(adminBody.contains("\"modulo\":\"ALUMNOS\""), "Super Admin debe recibir evento ALUMNOS de Supervisor");
        assertTrue(adminBody.contains("\"accion\":\"UPDATED\""), "Super Admin debe recibir accion UPDATED");
        assertTrue(adminBody.contains("\"actor\":\"" + supervisorUser + "\""), "Super Admin debe recibir actor Supervisor");
    }

    private String crearUsuarioYObtenerToken(String username, String roleName) throws Exception {
        Rol rol = rolRepository.findByNombre(roleName)
                .orElseGet(() -> rolRepository.save(Rol.builder()
                        .nombre(roleName)
                        .descripcion("Rol " + roleName)
                        .build()));

        Persona persona = personaRepository.save(Persona.builder()
                .nombre("Usuario")
                .apellidoPaterno(roleName)
                .apellidoMaterno("SSE")
                .fechaNacimiento(LocalDate.of(1992, 1, 15))
                .telefono("9530000000")
                .direccion("Tlaxiaco")
                .correo(username + "@test.mx")
                .build());

        usuarioRepository.save(Usuario.builder()
                .persona(persona)
                .rol(rol)
                .nombreUsuario(username)
                .passwordHash(passwordEncoder.encode(PASSWORD))
                .estado(EstadoRegistro.ACTIVO)
                .build());

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombreUsuario\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode root = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        return root.path("data").path("token").asText();
    }
}
