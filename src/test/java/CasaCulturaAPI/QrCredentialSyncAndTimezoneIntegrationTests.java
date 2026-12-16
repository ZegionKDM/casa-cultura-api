package CasaCulturaAPI;

import CasaCulturaAPI.config.QrCredentialSyncRunner;
import CasaCulturaAPI.config.TimeConfig;
import CasaCulturaAPI.feature.alumnos.repository.AlumnoRepository;
import CasaCulturaAPI.feature.auth.repository.RolRepository;
import CasaCulturaAPI.feature.auth.repository.UsuarioRepository;
import CasaCulturaAPI.feature.catalogo.repository.*;
import CasaCulturaAPI.feature.inscripciones.repository.InscripcionRepository;
import CasaCulturaAPI.shared.entity.*;
import CasaCulturaAPI.shared.repository.PersonaRepository;
import CasaCulturaAPI.util.CredentialHash;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class QrCredentialSyncAndTimezoneIntegrationTests {

    private static final String PASSWORD = "QrSyncPassword123!";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonaRepository personaRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private AlumnoRepository alumnoRepository;
    @Autowired private CursoRepository cursoRepository;
    @Autowired private OfertaCursoRepository ofertaCursoRepository;
    @Autowired private CategoriaEdadRepository categoriaEdadRepository;
    @Autowired private GrupoRepository grupoRepository;
    @Autowired private HorarioRepository horarioRepository;
    @Autowired private InscripcionRepository inscripcionRepository;
    @Autowired private QrCredentialSyncRunner qrCredentialSyncRunner;

    @Test
    void qrDelPortalDelAlumnoCoincideConCredencialYEsReconocidoCon200OkPorElEscanerDeAsistencias() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        String adminToken = crearUsuarioYObtenerToken("admin.qrsync." + suffix, "SUPER_ADMIN");
        String matricula = "ALU-SYNC-" + suffix.toUpperCase();

        // 1. Crear alumno manualmente vía API
        MvcResult createRes = mockMvc.perform(post("/api/v1/alumnos")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Valeria",
                                "apellidoPaterno", "Mendoza",
                                "apellidoMaterno", "Cruz",
                                "fechaNacimiento", "2010-05-14",
                                "telefono", "9531002233",
                                "direccion", "Centro Tlaxiaco",
                                "correo", "valeria." + suffix + "@example.com",
                                "matricula", matricula
                        ))))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode createdData = objectMapper.readTree(createRes.getResponse().getContentAsString()).path("data");
        long alumnoId = createdData.path("alumno").path("id").asLong();
        String qrOnCreate = createdData.path("qrCredential").asText();
        assertEquals(matricula, qrOnCreate);

        // Verificar que qr_credential_hash en BD corresponde a SHA-256(matricula)
        Alumno dbAlumno = alumnoRepository.findById(alumnoId).orElseThrow();
        assertEquals(CredentialHash.sha256(matricula), dbAlumno.getQrCredentialHash());

        // 2. Consultar "Ver Credencial QR" (POST /credencial) y GET /alumnos -> mismo valor, NO invalida el QR previo
        MvcResult credRes = mockMvc.perform(post("/api/v1/alumnos/" + alumnoId + "/credencial")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        String qrFromCredModal = objectMapper.readTree(credRes.getResponse().getContentAsString())
                .path("data").path("qrCredential").asText();
        assertEquals(matricula, qrFromCredModal);

        MvcResult getAluRes = mockMvc.perform(get("/api/v1/alumnos/" + alumnoId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(matricula, objectMapper.readTree(getAluRes.getResponse().getContentAsString())
                .path("data").path("qrCredential").asText());

        // 3. Crear cuenta de usuario para el alumno e iniciar sesión en Portal del Alumno
        String studentUsername = "alu.qrsync." + suffix;
        mockMvc.perform(post("/api/v1/alumnos/" + alumnoId + "/usuario")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombreUsuario", studentUsername,
                                "password", PASSWORD
                        ))))
                .andExpect(status().isCreated());

        // Quitar debeCambiarPassword para poder consultar el portal en la prueba
        Usuario studentUser = usuarioRepository.findByNombreUsuario(studentUsername).orElseThrow();
        studentUser.setDebeCambiarPassword(false);
        usuarioRepository.save(studentUser);
        String studentToken = loginYObtenerToken(studentUsername);

        // 4. Inscribir al alumno en una clase activa AHORA MISMO en hora de America/Mexico_City
        LocalDateTime nowMexico = LocalDateTime.now(TimeConfig.MEXICO_CITY_ZONE);
        LocalTime nowTime = nowMexico.toLocalTime();
        LocalTime startTime = nowTime.isAfter(LocalTime.of(0, 10)) ? nowTime.minusMinutes(5) : LocalTime.of(0, 0);
        LocalTime endTime = nowTime.isBefore(LocalTime.of(23, 30)) ? nowTime.plusMinutes(25) : LocalTime.of(23, 59);

        Curso curso = cursoRepository.save(Curso.builder().nombre("Guitarra QR " + suffix).build());
        OfertaCurso oferta = ofertaCursoRepository.save(OfertaCurso.builder()
                .curso(curso).tipo("SEMESTRAL")
                .fechaInicio(nowMexico.toLocalDate().minusDays(10))
                .fechaFin(nowMexico.toLocalDate().plusDays(60))
                .cobraInscripcion(true)
                .costoInscripcion(new BigDecimal("300.00"))
                .costoMensualidad(new BigDecimal("200.00"))
                .build());
        CategoriaEdad cat = categoriaEdadRepository.save(CategoriaEdad.builder().nombre("Cat-Sync-" + suffix).build());
        Grupo grupo = grupoRepository.save(Grupo.builder()
                .oferta(oferta).categoria(cat).nombreGrupo("Grupo Sync " + suffix)
                .estado(EstadoRegistro.ACTIVO).build());
        horarioRepository.save(Horario.builder()
                .grupo(grupo).dia(nowMexico.getDayOfWeek())
                .horaInicio(startTime).horaFin(endTime).build());
        inscripcionRepository.save(Inscripcion.builder()
                .alumno(dbAlumno).grupo(grupo)
                .fechaInscripcion(nowMexico.toLocalDate().minusDays(5))
                .estado(EstadoInscripcion.ACTIVA).build());

        // 5. Obtener exactamente el qrCredential que renderiza la ventana del Alumno (dashboard y perfil)
        MvcResult dashRes = mockMvc.perform(get("/api/v1/portal/alumno")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andReturn();
        String qrInStudentPortal = objectMapper.readTree(dashRes.getResponse().getContentAsString())
                .path("data").path("alumno").path("qrCredential").asText();

        MvcResult perfilRes = mockMvc.perform(get("/api/v1/portal/alumno/perfil")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andReturn();
        String qrInStudentPerfil = objectMapper.readTree(perfilRes.getResponse().getContentAsString())
                .path("data").path("qrCredential").asText();

        assertEquals(matricula, qrInStudentPortal);
        assertEquals(qrInStudentPortal, qrInStudentPerfil);
        assertEquals(qrFromCredModal, qrInStudentPortal);

        // 6. Escanear exactamente ese valor en POST /api/v1/asistencias/qr -> 200 OK
        mockMvc.perform(post("/api/v1/asistencias/qr")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("credential", qrInStudentPortal))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.matricula").value(matricula))
                .andExpect(jsonPath("$.data.estado").value("PRESENTE"));
    }

    @Test
    void importacionMasivaCsvYRunnerDeArranqueSincronizanQrCredentialHashEnBaseDeDatos() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        String adminToken = crearUsuarioYObtenerToken("admin.impqr." + suffix, "SUPER_ADMIN");

        // 1. Carga masiva CSV -> debe persistir qr_credential_hash = SHA-256(matricula)
        String csv = "Nombres,Apellido Paterno,Apellido Materno,Fecha Nacimiento,CURP,Correo,Telefono,Direccion\n"
                + "Mateo,Rojas,Silva,2011-08-20,,mateo." + suffix + "@example.com,9531112233,Centro\n";
        MockMultipartFile file = new MockMultipartFile(
                "archivo", "alumnos.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        MvcResult impRes = mockMvc.perform(multipart("/api/v1/alumnos/importacion")
                        .file(file)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.importados").value(1))
                .andReturn();

        long importedId = objectMapper.readTree(impRes.getResponse().getContentAsString())
                .path("data").path("alumnosCreados").get(0).path("id").asLong();
        Alumno imported = alumnoRepository.findById(importedId).orElseThrow();
        assertNotNull(imported.getMatricula());
        assertEquals(
                CredentialHash.sha256(imported.getMatricula().trim().toUpperCase()),
                imported.getQrCredentialHash(),
                "Los alumnos importados por CSV/Excel deben tener qr_credential_hash sincronizado con su matrícula"
        );

        // 2. Simular un alumno histórico con hash viejo aleatorio -> QrCredentialSyncRunner lo repara
        imported.setQrCredentialHash(CredentialHash.sha256("OLD-BROKEN-HASH-" + suffix));
        alumnoRepository.save(imported);

        qrCredentialSyncRunner.run(new DefaultApplicationArguments());

        Alumno repaired = alumnoRepository.findById(importedId).orElseThrow();
        assertEquals(
                CredentialHash.sha256(repaired.getMatricula().trim().toUpperCase()),
                repaired.getQrCredentialHash(),
                "QrCredentialSyncRunner debe reparar hashes antiguos desfasados en BD"
        );
    }

    private String crearUsuarioYObtenerToken(String username, String roleName) throws Exception {
        Rol rol = rolRepository.findByNombre(roleName)
                .orElseGet(() -> rolRepository.save(Rol.builder().nombre(roleName).descripcion(roleName).build()));
        Persona persona = personaRepository.save(Persona.builder()
                .nombre("User").apellidoPaterno(roleName).apellidoMaterno("Sync")
                .correo(username + "@example.com").telefono("9531234567").build());
        usuarioRepository.save(Usuario.builder()
                .persona(persona).rol(rol).nombreUsuario(username)
                .passwordHash(passwordEncoder.encode(PASSWORD))
                .debeCambiarPassword(false).estado(EstadoRegistro.ACTIVO).build());
        return loginYObtenerToken(username);
    }

    private String loginYObtenerToken(String username) throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombreUsuario", username,
                                "password", PASSWORD
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .path("data").path("token").asText();
    }
}
