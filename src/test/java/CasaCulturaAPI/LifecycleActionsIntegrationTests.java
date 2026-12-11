package CasaCulturaAPI;

import CasaCulturaAPI.feature.alumnos.repository.AlumnoRepository;
import CasaCulturaAPI.feature.auth.repository.RolRepository;
import CasaCulturaAPI.feature.auth.repository.UsuarioRepository;
import CasaCulturaAPI.feature.docentes.repository.DocenteRepository;
import CasaCulturaAPI.shared.entity.*;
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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class LifecycleActionsIntegrationTests {

    private static final String PASSWORD = "LifecyclePass123!";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonaRepository personaRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private AlumnoRepository alumnoRepository;
    @Autowired private DocenteRepository docenteRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void docentesBajaReactivacionYEliminacionSeparadasYBitacora() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String adminUser = "adm_doc_" + suffix;
        String adminToken = crearUsuarioYObtenerToken(adminUser, "SUPER_ADMIN", "Elena", "Admin");

        // 1. Crear docente
        MvcResult createRes = mockMvc.perform(post("/api/v1/docentes")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombre": "Roberto",
                                  "apellidoPaterno": "Mendoza",
                                  "apellidoMaterno": "Cruz",
                                  "especialidad": "Guitarra",
                                  "fechaNacimiento": "1985-05-10",
                                  "telefono": "9532223344",
                                  "direccion": "Centro Tlaxiaco",
                                  "correo": "roberto.%s@sigec.local"
                                }
                                """.formatted(suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        long docenteId = objectMapper.readTree(createRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        // 2. Dar de baja (PATCH /desactivar) -> debe quedar INACTIVO y seguir existiendo en listado
        mockMvc.perform(patch("/api/v1/docentes/" + docenteId + "/desactivar")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        Docente afterDeactivate = docenteRepository.findById(docenteId).orElseThrow();
        assertEquals(EstadoRegistro.INACTIVO, afterDeactivate.getEstado());

        MvcResult listAfterDeactivate = mockMvc.perform(get("/api/v1/docentes")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode listNodes = objectMapper.readTree(listAfterDeactivate.getResponse().getContentAsString()).path("data");
        boolean foundInactive = false;
        for (JsonNode n : listNodes) {
            if (n.path("id").asLong() == docenteId) {
                assertEquals("INACTIVO", n.path("estado").asText());
                foundInactive = true;
            }
        }
        assertTrue(foundInactive, "Dar de baja NO debe eliminar al docente del listado");

        // 3. Activar (PATCH /activar) -> vuelve a ACTIVO
        mockMvc.perform(patch("/api/v1/docentes/" + docenteId + "/activar")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        assertEquals(EstadoRegistro.ACTIVO, docenteRepository.findById(docenteId).orElseThrow().getEstado());

        // 4. Eliminar definitivamente (DELETE) -> desaparece de BD
        mockMvc.perform(delete("/api/v1/docentes/" + docenteId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        assertTrue(docenteRepository.findById(docenteId).isEmpty());

        // 5. Verificar eventos en Bitácora
        JsonNode bitacora = fetchBitacora(adminToken, "DOCENTES");
        assertTrue(hasBitacoraEvent(bitacora, "BAJA DE DOCENTE", adminUser));
        assertTrue(hasBitacoraEvent(bitacora, "REACTIVACIÓN DE DOCENTE", adminUser));
        assertTrue(hasBitacoraEvent(bitacora, "ELIMINACIÓN DE DOCENTE", adminUser));
    }

    @Test
    void alumnosBajaReactivacionYEliminacionSeguraParaSuperAdminYSupervisor() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String adminUser = "adm_alu_" + suffix;
        String supUser = "sup_alu_" + suffix;
        String adminToken = crearUsuarioYObtenerToken(adminUser, "SUPER_ADMIN", "Laura", "Admin");
        String supervisorToken = crearUsuarioYObtenerToken(supUser, "SUPERVISOR", "Marco", "Supervisor");

        // 1. Crear alumno limpio (sin inscripciones ni pagos)
        long cleanAlumnoId = crearAlumno(supervisorToken, "Limpio", suffix + "A");

        // Supervisor da de baja -> INACTIVO, sigue existiendo
        mockMvc.perform(patch("/api/v1/alumnos/" + cleanAlumnoId + "/desactivar")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk());
        assertEquals(EstadoRegistro.INACTIVO, alumnoRepository.findById(cleanAlumnoId).orElseThrow().getEstado());

        // Supervisor reactiva -> ACTIVO
        mockMvc.perform(patch("/api/v1/alumnos/" + cleanAlumnoId + "/activar")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk());
        assertEquals(EstadoRegistro.ACTIVO, alumnoRepository.findById(cleanAlumnoId).orElseThrow().getEstado());

        // Crear cuenta de usuario para este alumno y luego eliminar al alumno definitivamente como Supervisor
        mockMvc.perform(post("/api/v1/alumnos/" + cleanAlumnoId + "/usuario")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "nombreUsuario": "alu_del_%s", "password": "%s" }
                                """.formatted(suffix, PASSWORD)))
                .andExpect(status().isCreated());
        assertTrue(usuarioRepository.findByNombreUsuario("alu_del_" + suffix).isPresent());

        mockMvc.perform(delete("/api/v1/alumnos/" + cleanAlumnoId)
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk());
        assertTrue(alumnoRepository.findById(cleanAlumnoId).isEmpty());
        assertTrue(usuarioRepository.findByNombreUsuario("alu_del_" + suffix).isEmpty());

        // 2. Alumno con inscripción activa y pago NO debe poder eliminarse (400 Bad Request)
        long enrolledAlumnoId = crearAlumno(adminToken, "Inscrito", suffix + "B");
        long catId = crearCategoria(adminToken, "CatLife-" + suffix);
        long cursoId = crearCurso(adminToken, "CursoLife-" + suffix);
        long ofertaId = crearOferta(adminToken, cursoId);
        long grupoId = crearGrupo(adminToken, ofertaId, catId, "GrupoLife-" + suffix);

        MvcResult insRes = mockMvc.perform(post("/api/v1/inscripciones")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "alumnoId": %d, "grupoId": %d }
                                """.formatted(enrolledAlumnoId, grupoId)))
                .andExpect(status().isCreated())
                .andReturn();
        long inscripcionId = objectMapper.readTree(insRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Bloqueado por inscripción activa
        MvcResult blockedActiveRes = mockMvc.perform(delete("/api/v1/alumnos/" + enrolledAlumnoId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertTrue(blockedActiveRes.getResponse().getContentAsString().contains("inscripciones activas"));

        // Registrar un pago y luego dar de baja la inscripción -> sigue bloqueado por historial de pagos
        mockMvc.perform(post("/api/v1/pagos")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "inscripcionId": %d,
                                  "tipoPago": "INSCRIPCION",
                                  "estado": "PAGADO",
                                  "monto": 300.00,
                                  "metodoPago": "EFECTIVO",
                                  "fechaVencimiento": "2026-05-01"
                                }
                                """.formatted(inscripcionId)))
                .andExpect(status().isCreated());

        mockMvc.perform(patch("/api/v1/inscripciones/" + inscripcionId + "/baja")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        MvcResult blockedPagoRes = mockMvc.perform(delete("/api/v1/alumnos/" + enrolledAlumnoId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertTrue(blockedPagoRes.getResponse().getContentAsString().contains("pagos registrados"));

        // 3. Verificar bitácora de Alumnos atribuida al Supervisor
        JsonNode bitacora = fetchBitacora(adminToken, "ALUMNOS");
        assertTrue(hasBitacoraEvent(bitacora, "BAJA DE ALUMNO", supUser));
        assertTrue(hasBitacoraEvent(bitacora, "REACTIVACIÓN DE ALUMNO", supUser));
        assertTrue(hasBitacoraEvent(bitacora, "ELIMINACIÓN DE ALUMNO", supUser));
    }

    @Test
    void usuariosBajaReactivacionEliminacionYReglasDeSeguridad() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String adminUser = "adm_usr_" + suffix;
        String supUser = "sup_usr_" + suffix;
        String adminToken = crearUsuarioYObtenerToken(adminUser, "SUPER_ADMIN", "Ana", "Super");
        String supervisorToken = crearUsuarioYObtenerToken(supUser, "SUPERVISOR", "Luis", "Sup");

        Usuario adminEntity = usuarioRepository.findByNombreUsuario(adminUser).orElseThrow();

        // 1. SUPER_ADMIN no puede darse de baja ni eliminarse a sí mismo (400)
        mockMvc.perform(patch("/api/v1/auth/usuarios/" + adminEntity.getId() + "/desactivar")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(delete("/api/v1/auth/usuarios/" + adminEntity.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());

        // 2. SUPERVISOR NO puede dar de baja, activar ni eliminar a un SUPER_ADMIN (403)
        mockMvc.perform(patch("/api/v1/auth/usuarios/" + adminEntity.getId() + "/desactivar")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/auth/usuarios/" + adminEntity.getId())
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isForbidden());

        // 3. SUPERVISOR sí puede dar de baja, reactivar y eliminar la cuenta de un ALUMNO (conservando al alumno)
        long alumnoId = crearAlumno(supervisorToken, "ConCuenta", suffix);
        MvcResult createAluUserRes = mockMvc.perform(post("/api/v1/alumnos/" + alumnoId + "/usuario")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "nombreUsuario": "alu_usr_%s", "password": "%s" }
                                """.formatted(suffix, PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn();
        long aluUserId = objectMapper.readTree(createAluUserRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Dar de baja
        mockMvc.perform(patch("/api/v1/auth/usuarios/" + aluUserId + "/desactivar")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk());
        assertEquals(EstadoRegistro.INACTIVO, usuarioRepository.findById(aluUserId).orElseThrow().getEstado());

        // Reactivar
        mockMvc.perform(patch("/api/v1/auth/usuarios/" + aluUserId + "/activar")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk());
        assertEquals(EstadoRegistro.ACTIVO, usuarioRepository.findById(aluUserId).orElseThrow().getEstado());

        // Eliminar usuario (alumno debe seguir existiendo en tabla alumnos)
        mockMvc.perform(delete("/api/v1/auth/usuarios/" + aluUserId)
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk());
        assertTrue(usuarioRepository.findById(aluUserId).isEmpty());
        assertTrue(alumnoRepository.findById(alumnoId).isPresent(), "Eliminar el usuario del alumno debe preservar el expediente del alumno");

        // 4. Verificar Bitácora de Seguridad
        JsonNode bitacora = fetchBitacora(adminToken, "SEGURIDAD");
        assertTrue(hasBitacoraEvent(bitacora, "BAJA DE USUARIO", supUser));
        assertTrue(hasBitacoraEvent(bitacora, "REACTIVACIÓN DE USUARIO", supUser));
        assertTrue(hasBitacoraEvent(bitacora, "ELIMINACIÓN DE USUARIO", supUser));
    }

    private String crearUsuarioYObtenerToken(String username, String rolNombre, String nombre, String apellido) throws Exception {
        Rol rol = rolRepository.findByNombre(rolNombre)
                .orElseGet(() -> rolRepository.save(Rol.builder().nombre(rolNombre).descripcion("Rol " + rolNombre).build()));
        Persona persona = personaRepository.save(Persona.builder()
                .nombre(nombre)
                .apellidoPaterno(apellido)
                .correo(username + "@sigec.local")
                .telefono("9530001122")
                .direccion("Tlaxiaco")
                .fechaNacimiento(LocalDate.of(1992, 2, 2))
                .build());
        usuarioRepository.save(Usuario.builder()
                .persona(persona)
                .rol(rol)
                .nombreUsuario(username)
                .passwordHash(passwordEncoder.encode(PASSWORD))
                .estado(EstadoRegistro.ACTIVO)
                .debeCambiarPassword(false)
                .build());

        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "nombreUsuario": "%s", "password": "%s" }
                                """.formatted(username, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(loginRes.getResponse().getContentAsString()).path("data").path("token").asText();
    }

    private long crearAlumno(String token, String nombre, String suffix) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/alumnos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombre": "%s",
                                  "apellidoPaterno": "Prueba",
                                  "apellidoMaterno": "Test",
                                  "fechaNacimiento": "2012-03-15",
                                  "telefono": "9531234567",
                                  "direccion": "Centro Tlaxiaco",
                                  "correo": "alu.%s@sigec.local",
                                  "matricula": "LIF-%s"
                                }
                                """.formatted(nombre, suffix.toLowerCase(), suffix.toUpperCase())))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode data = objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
        return data.has("alumno") ? data.path("alumno").path("id").asLong() : data.path("id").asLong();
    }

    private long crearCategoria(String token, String nombre) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/categorias-edad")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "nombre": "%s", "edadMinima": 6, "edadMaxima": 25 }
                                """.formatted(nombre)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long crearCurso(String token, String nombre) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/cursos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "nombre": "%s" }
                                """.formatted(nombre)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long crearOferta(String token, long cursoId) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/ofertas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "cursoId": %d,
                                  "tipo": "SEMESTRAL",
                                  "fechaInicio": "2026-01-01",
                                  "fechaFin": "2026-06-30",
                                  "cobraInscripcion": true,
                                  "costoInscripcion": 300,
                                  "costoMensualidad": 200
                                }
                                """.formatted(cursoId)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long crearGrupo(String token, long ofertaId, long catId, String nombreGrupo) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/grupos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "ofertaId": %d,
                                  "categoriaId": %d,
                                  "nombreGrupo": "%s"
                                }
                                """.formatted(ofertaId, catId, nombreGrupo)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private JsonNode fetchBitacora(String token, String modulo) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/bitacora?modulo=" + modulo)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
    }

    private boolean hasBitacoraEvent(JsonNode events, String expectedAction, String expectedUsername) {
        if (events == null || !events.isArray()) return false;
        for (JsonNode ev : events) {
            if (expectedAction.equalsIgnoreCase(ev.path("accion").asText())
                    && expectedUsername.equalsIgnoreCase(ev.path("usuarioUsername").asText())) {
                return true;
            }
        }
        return false;
    }
}
