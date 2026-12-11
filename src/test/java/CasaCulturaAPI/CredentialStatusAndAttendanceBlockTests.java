package CasaCulturaAPI;

import CasaCulturaAPI.feature.alumnos.repository.AlumnoRepository;
import CasaCulturaAPI.feature.asistencias.repository.AsistenciaRepository;
import CasaCulturaAPI.feature.auth.repository.RolRepository;
import CasaCulturaAPI.feature.auth.repository.UsuarioRepository;
import CasaCulturaAPI.feature.catalogo.repository.CategoriaEdadRepository;
import CasaCulturaAPI.feature.catalogo.repository.CursoRepository;
import CasaCulturaAPI.feature.catalogo.repository.GrupoRepository;
import CasaCulturaAPI.feature.catalogo.repository.HorarioRepository;
import CasaCulturaAPI.feature.catalogo.repository.OfertaCursoRepository;
import CasaCulturaAPI.feature.docentes.repository.AsignacionDocenteRepository;
import CasaCulturaAPI.feature.docentes.repository.DocenteRepository;
import CasaCulturaAPI.feature.inscripciones.repository.InscripcionRepository;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CredentialStatusAndAttendanceBlockTests {

    private static final String PASSWORD = "SyncTestPass123!";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonaRepository personaRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private AlumnoRepository alumnoRepository;
    @Autowired private DocenteRepository docenteRepository;
    @Autowired private CursoRepository cursoRepository;
    @Autowired private OfertaCursoRepository ofertaCursoRepository;
    @Autowired private CategoriaEdadRepository categoriaEdadRepository;
    @Autowired private GrupoRepository grupoRepository;
    @Autowired private HorarioRepository horarioRepository;
    @Autowired private InscripcionRepository inscripcionRepository;
    @Autowired private AsignacionDocenteRepository asignacionDocenteRepository;
    @Autowired private AsistenciaRepository asistenciaRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void credencialReflejaEstadoEnTiempoRealAlDarDeBajaYReactivar() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String adminToken = crearUsuarioYObtenerToken("adm_cred_" + suffix, "SUPER_ADMIN", "Ana", "Admin");
        String supervisorToken = crearUsuarioYObtenerToken("sup_cred_" + suffix, "SUPERVISOR", "Luis", "Supervisor");

        long alumnoId = crearAlumno(adminToken, "Camila", suffix);

        // 1. Credencial inicial debe reflejar ACTIVO
        JsonNode credActiva = obtenerCredencial(adminToken, alumnoId);
        assertEquals("ACTIVO", credActiva.path("alumno").path("estado").asText());

        // 2. Dar de baja -> credencial en Super Admin y Supervisor refleja INACTIVO
        mockMvc.perform(patch("/api/v1/alumnos/" + alumnoId + "/desactivar")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk());

        JsonNode credInactivaAdmin = obtenerCredencial(adminToken, alumnoId);
        JsonNode credInactivaSup = obtenerCredencial(supervisorToken, alumnoId);
        assertEquals("INACTIVO", credInactivaAdmin.path("alumno").path("estado").asText());
        assertEquals("INACTIVO", credInactivaSup.path("alumno").path("estado").asText());

        // 3. Reactivar -> credencial refleja ACTIVO automáticamente
        mockMvc.perform(patch("/api/v1/alumnos/" + alumnoId + "/activar")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        JsonNode credReactivada = obtenerCredencial(supervisorToken, alumnoId);
        assertEquals("ACTIVO", credReactivada.path("alumno").path("estado").asText());
    }

    @Test
    void asistenciaQrManualYBatchBloqueadaParaAlumnoInactivoYPermitidaAlReactivar() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String adminToken = crearUsuarioYObtenerToken("adm_asist_" + suffix, "SUPER_ADMIN", "Clara", "Admin");
        String supervisorToken = crearUsuarioYObtenerToken("sup_asist_" + suffix, "SUPERVISOR", "Raul", "Sup");
        String docenteUsername = "doc_asist_" + suffix;
        Docente docente = crearDocenteConUsuario(docenteUsername, "Profe", "Arte", suffix);
        String docenteToken = loginYObtenerToken(docenteUsername);

        // Crear alumno, grupo, horario en ventana actual e inscripción activa
        long alumnoId = crearAlumno(adminToken, "Diego", suffix);
        Alumno alumno = alumnoRepository.findById(alumnoId).orElseThrow();

        Curso curso = cursoRepository.save(Curso.builder()
                .nombre("Pintura Sync " + suffix)
                .build());
        OfertaCurso oferta = ofertaCursoRepository.save(OfertaCurso.builder()
                .curso(curso)
                .tipo("SEMESTRAL")
                .fechaInicio(LocalDate.now().minusDays(10))
                .fechaFin(LocalDate.now().plusDays(60))
                .cobraInscripcion(true)
                .costoInscripcion(new BigDecimal("300.00"))
                .costoMensualidad(new BigDecimal("200.00"))
                .estado(EstadoRegistro.ACTIVO)
                .build());
        CategoriaEdad categoria = categoriaEdadRepository.save(CategoriaEdad.builder()
                .nombre("General " + suffix)
                .edadMinima(6)
                .edadMaxima(99)
                .estado(EstadoRegistro.ACTIVO)
                .build());
        Grupo grupo = grupoRepository.save(Grupo.builder()
                .oferta(oferta)
                .categoria(categoria)
                .nombreGrupo("Grupo Sync " + suffix)
                .estado(EstadoRegistro.ACTIVO)
                .build());

        LocalDateTime now = LocalDateTime.now();
        LocalTime start = now.toLocalTime().isAfter(LocalTime.of(0, 15))
                ? now.toLocalTime().minusMinutes(10)
                : LocalTime.of(0, 0);
        LocalTime end = now.toLocalTime().isBefore(LocalTime.of(23, 30))
                ? now.toLocalTime().plusMinutes(25)
                : LocalTime.of(23, 59);

        Horario horario = horarioRepository.save(Horario.builder()
                .grupo(grupo)
                .dia(now.getDayOfWeek())
                .horaInicio(start)
                .horaFin(end)
                .build());

        asignacionDocenteRepository.save(AsignacionDocente.builder()
                .docente(docente)
                .grupo(grupo)
                .fechaInicio(LocalDate.now().minusDays(5))
                .build());

        Inscripcion inscripcion = inscripcionRepository.save(Inscripcion.builder()
                .alumno(alumno)
                .grupo(grupo)
                .fechaInscripcion(LocalDate.now().minusDays(2))
                .estado(EstadoInscripcion.ACTIVA)
                .build());

        // Obtener credencial QR UUID antes de dar de baja
        JsonNode credNode = obtenerCredencial(adminToken, alumnoId);
        String qrUuid = credNode.path("qrCredential").asText();
        assertFalse(qrUuid.isBlank());

        // Dar de baja al alumno
        mockMvc.perform(patch("/api/v1/alumnos/" + alumnoId + "/desactivar")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // 1. Bloqueo QR por matrícula (Super Admin, Supervisor y Docente)
        for (String token : new String[]{adminToken, supervisorToken, docenteToken}) {
            MvcResult qrRes = mockMvc.perform(post("/api/v1/asistencias/qr")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    { "credential": "%s" }
                                    """.formatted(alumno.getMatricula())))
                    .andExpect(status().isBadRequest())
                    .andReturn();
            String msg = objectMapper.readTree(qrRes.getResponse().getContentAsString()).path("message").asText();
            assertTrue(msg.contains("Asistencia bloqueada"), "Mensaje esperado con 'Asistencia bloqueada', recibido: " + msg);
            assertTrue(msg.contains("INACTIVO"), "Mensaje debe indicar INACTIVO, recibido: " + msg);
        }

        // 2. Bloqueo QR por credencial UUID (no debe devolver 404 sino 400 con bloqueo INACTIVO)
        MvcResult qrUuidRes = mockMvc.perform(post("/api/v1/asistencias/qr")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "credential": "%s" }
                                """.formatted(qrUuid)))
                .andExpect(status().isBadRequest())
                .andReturn();
        String uuidMsg = objectMapper.readTree(qrUuidRes.getResponse().getContentAsString()).path("message").asText();
        assertTrue(uuidMsg.contains("Asistencia bloqueada"));
        assertTrue(uuidMsg.contains("INACTIVO"));

        // 3. Bloqueo pase de lista manual (Super Admin, Supervisor y Docente)
        for (String token : new String[]{adminToken, supervisorToken, docenteToken}) {
            MvcResult manualRes = mockMvc.perform(post("/api/v1/asistencias/manual")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "inscripcionId": %d,
                                      "horarioId": %d,
                                      "fecha": "%s",
                                      "estado": "PRESENTE"
                                    }
                                    """.formatted(inscripcion.getId(), horario.getId(), LocalDate.now())))
                    .andExpect(status().isBadRequest())
                    .andReturn();
            String msg = objectMapper.readTree(manualRes.getResponse().getContentAsString()).path("message").asText();
            assertTrue(msg.contains("Asistencia bloqueada"), "Manual debe bloquear alumno INACTIVO, recibido: " + msg);
        }

        // 4. Bloqueo pase de lista batch del portal docente + roster refleja estadoAlumno INACTIVO
        MvcResult rosterRes = mockMvc.perform(get("/api/v1/portal/docente/grupos/" + grupo.getId() + "/alumnos")
                        .header("Authorization", "Bearer " + docenteToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode roster = objectMapper.readTree(rosterRes.getResponse().getContentAsString()).path("data");
        assertEquals("INACTIVO", roster.get(0).path("estadoAlumno").asText());

        MvcResult batchRes = mockMvc.perform(post("/api/v1/portal/docente/grupos/" + grupo.getId() + "/asistencias/batch")
                        .header("Authorization", "Bearer " + docenteToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "grupoId": %d,
                                  "horarioId": %d,
                                  "fecha": "%s",
                                  "asistencias": [
                                    { "inscripcionId": %d, "estado": "PRESENTE" }
                                  ]
                                }
                                """.formatted(grupo.getId(), horario.getId(), LocalDate.now(), inscripcion.getId())))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertTrue(objectMapper.readTree(batchRes.getResponse().getContentAsString()).path("message").asText()
                .contains("Asistencia bloqueada"));

        // Confirmar que NO se guardó ninguna asistencia en BD mientras estuvo INACTIVO
        assertTrue(asistenciaRepository.findByInscripcionAlumnoIdOrderByFechaDescHoraRegistroDesc(alumnoId).isEmpty());

        // 5. Reactivar al alumno -> asistencia QR y manual funcionan normalmente
        mockMvc.perform(patch("/api/v1/alumnos/" + alumnoId + "/activar")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/asistencias/qr")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "credential": "%s" }
                                """.formatted(alumno.getMatricula())))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/asistencias/manual")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "inscripcionId": %d,
                                  "horarioId": %d,
                                  "fecha": "%s",
                                  "estado": "PRESENTE"
                                }
                                """.formatted(inscripcion.getId(), horario.getId(), LocalDate.now())))
                .andExpect(status().isOk());

        assertFalse(asistenciaRepository.findByInscripcionAlumnoIdOrderByFechaDescHoraRegistroDesc(alumnoId).isEmpty());
    }

    @Test
    void crearYReactivarAccesoUsuarioParaAlumnoYDocente() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String adminToken = crearUsuarioYObtenerToken("adm_acc_" + suffix, "SUPER_ADMIN", "Sofia", "Admin");
        String supervisorToken = crearUsuarioYObtenerToken("sup_acc_" + suffix, "SUPERVISOR", "Mateo", "Supervisor");

        // 1. Supervisor crea acceso de alumno
        long alumnoId = crearAlumno(supervisorToken, "Valeria", suffix);
        MvcResult createStudentUserRes = mockMvc.perform(post("/api/v1/alumnos/" + alumnoId + "/usuario")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombreUsuario": "alu_val_%s",
                                  "password": "PasswordVal123!"
                                }
                                """.formatted(suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        long studentUserId = objectMapper.readTree(createStudentUserRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();
        assertEquals("ACTIVO", usuarioRepository.findById(studentUserId).orElseThrow().getEstado().name());

        // 2. Desactivar cuenta y volver a usar "Crear Acceso Usuario" -> debe reactivarla sin error
        mockMvc.perform(patch("/api/v1/auth/usuarios/" + studentUserId + "/desactivar")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk());
        assertEquals(EstadoRegistro.INACTIVO, usuarioRepository.findById(studentUserId).orElseThrow().getEstado());

        mockMvc.perform(post("/api/v1/alumnos/" + alumnoId + "/usuario")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombreUsuario": "alu_val_%s",
                                  "password": "PasswordVal456!"
                                }
                                """.formatted(suffix)))
                .andExpect(status().isCreated());
        assertEquals(EstadoRegistro.ACTIVO, usuarioRepository.findById(studentUserId).orElseThrow().getEstado());

        // 3. Super Admin crea acceso de docente
        MvcResult createTeacherRes = mockMvc.perform(post("/api/v1/docentes")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombre": "Hector",
                                  "apellidoPaterno": "Sosa",
                                  "apellidoMaterno": "Paz",
                                  "especialidad": "Danza",
                                  "fechaNacimiento": "1986-04-12",
                                  "telefono": "9537778899",
                                  "direccion": "Tlaxiaco",
                                  "correo": "hector.%s@sigec.local"
                                }
                                """.formatted(suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        long docenteId = objectMapper.readTree(createTeacherRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        mockMvc.perform(post("/api/v1/docentes/" + docenteId + "/usuario")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombreUsuario": "doc_hec_%s",
                                  "password": "PasswordDoc123!"
                                }
                                """.formatted(suffix)))
                .andExpect(status().isCreated());
    }

    private JsonNode obtenerCredencial(String token, long alumnoId) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/alumnos/" + alumnoId + "/credencial")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
    }

    private long crearAlumno(String token, String nombre, String suffix) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/alumnos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombre": "%s",
                                  "apellidoPaterno": "Lopez",
                                  "apellidoMaterno": "Mendez",
                                  "matricula": "ALU-SYNC-%s",
                                  "fechaNacimiento": "2010-08-15",
                                  "telefono": "9534445566",
                                  "direccion": "Tlaxiaco",
                                  "correo": "alu.%s@sigec.local"
                                }
                                """.formatted(nombre, suffix.toUpperCase(), suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode data = objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
        return data.has("alumno") ? data.path("alumno").path("id").asLong() : data.path("id").asLong();
    }

    private Docente crearDocenteConUsuario(String username, String nombre, String apellido, String suffix) {
        Rol rol = rolRepository.findByNombre("DOCENTE").orElseThrow();
        Persona persona = personaRepository.save(Persona.builder()
                .nombre(nombre)
                .apellidoPaterno(apellido)
                .apellidoMaterno("Test")
                .fechaNacimiento(LocalDate.of(1988, 3, 10))
                .telefono("9531112233")
                .direccion("Tlaxiaco")
                .correo(username + "@sigec.local")
                .build());
        Docente docente = docenteRepository.save(Docente.builder()
                .persona(persona)
                .codigo("DOC-" + suffix.toUpperCase())
                .especialidad("Pintura")
                .estado(EstadoRegistro.ACTIVO)
                .build());
        usuarioRepository.save(Usuario.builder()
                .persona(persona)
                .rol(rol)
                .nombreUsuario(username)
                .passwordHash(passwordEncoder.encode(PASSWORD))
                .debeCambiarPassword(false)
                .estado(EstadoRegistro.ACTIVO)
                .build());
        return docente;
    }

    private String crearUsuarioYObtenerToken(String username, String rolNombre, String nombre, String apellido) throws Exception {
        Rol rol = rolRepository.findByNombre(rolNombre).orElseThrow();
        Persona persona = personaRepository.save(Persona.builder()
                .nombre(nombre)
                .apellidoPaterno(apellido)
                .apellidoMaterno("Test")
                .fechaNacimiento(LocalDate.of(1990, 1, 1))
                .telefono("9530001122")
                .direccion("Tlaxiaco")
                .correo(username + "@sigec.local")
                .build());
        usuarioRepository.save(Usuario.builder()
                .persona(persona)
                .rol(rol)
                .nombreUsuario(username)
                .passwordHash(passwordEncoder.encode(PASSWORD))
                .debeCambiarPassword(false)
                .estado(EstadoRegistro.ACTIVO)
                .build());
        return loginYObtenerToken(username);
    }

    private String loginYObtenerToken(String username) throws Exception {
        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombreUsuario": "%s",
                                  "password": "%s"
                                }
                                """.formatted(username, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(loginRes.getResponse().getContentAsString()).path("data").path("token").asText();
    }
}
