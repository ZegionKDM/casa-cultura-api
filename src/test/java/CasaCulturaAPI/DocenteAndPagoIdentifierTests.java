package CasaCulturaAPI;

import CasaCulturaAPI.feature.alumnos.repository.AlumnoRepository;
import CasaCulturaAPI.feature.auth.repository.RolRepository;
import CasaCulturaAPI.feature.auth.repository.UsuarioRepository;
import CasaCulturaAPI.feature.catalogo.repository.CategoriaEdadRepository;
import CasaCulturaAPI.feature.catalogo.repository.CursoRepository;
import CasaCulturaAPI.feature.catalogo.repository.GrupoRepository;
import CasaCulturaAPI.feature.catalogo.repository.OfertaCursoRepository;
import CasaCulturaAPI.feature.inscripciones.repository.InscripcionRepository;
import CasaCulturaAPI.shared.entity.*;
import CasaCulturaAPI.shared.repository.PersonaRepository;
import CasaCulturaAPI.util.CredentialHash;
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
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class DocenteAndPagoIdentifierTests {

    private static final String PASSWORD = "AdminPassword123!";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonaRepository personaRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private AlumnoRepository alumnoRepository;
    @Autowired private CursoRepository cursoRepository;
    @Autowired private CategoriaEdadRepository categoriaEdadRepository;
    @Autowired private OfertaCursoRepository ofertaCursoRepository;
    @Autowired private GrupoRepository grupoRepository;
    @Autowired private InscripcionRepository inscripcionRepository;

    @Test
    void docenteSiguienteCodigoCoincideConGuardadoConsideraInactivosYReutilizaHuecos() throws Exception {
        String adminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");
        String supervisorToken = crearUsuarioYObtenerToken("SUPERVISOR");

        String nextForAdmin = obtenerSiguienteCodigoDocente(adminToken);
        String nextForSup = obtenerSiguienteCodigoDocente(supervisorToken);
        assertEquals(nextForAdmin, nextForSup);
        assertTrue(nextForAdmin.matches("^DOC-\\d{3,}$"));

        Map<String, Object> payload = Map.of(
                "nombre", "Carlos",
                "apellidoPaterno", "Ramirez",
                "apellidoMaterno", "Solis",
                "telefono", "9531112233",
                "direccion", "Av. Hidalgo 45",
                "correo", "carlos.docente." + System.nanoTime() + "@example.com",
                "especialidad", "Música"
        );

        MvcResult createdRes = mockMvc.perform(post("/api/v1/docentes")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.codigo").value(nextForAdmin))
                .andReturn();

        long docenteId = objectMapper.readTree(createdRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // El siguiente código debe avanzar para ambos roles
        String nextAfterCreate = obtenerSiguienteCodigoDocente(adminToken);
        assertNotEquals(nextForAdmin, nextAfterCreate);
        assertEquals(nextAfterCreate, obtenerSiguienteCodigoDocente(supervisorToken));

        // Dar de baja lógica (INACTIVO) NO debe liberar el código para evitar colisiones con registros inactivos
        mockMvc.perform(patch("/api/v1/docentes/" + docenteId + "/desactivar")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        assertEquals(nextAfterCreate, obtenerSiguienteCodigoDocente(adminToken));

        // Eliminar físicamente SÍ libera el código y el cálculo debe proponerlo nuevamente
        mockMvc.perform(delete("/api/v1/docentes/" + docenteId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        assertEquals(nextForAdmin, obtenerSiguienteCodigoDocente(adminToken));
    }

    @Test
    void docenteUsuarioSeVinculaConRolDocenteNormalizaUsernameYActualizaPendientes() throws Exception {
        String adminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");

        Map<String, Object> payload = Map.of(
                "nombre", "José Ángel",
                "apellidoPaterno", "Peña",
                "apellidoMaterno", "López",
                "telefono", "9534445566",
                "direccion", "Calle Morelos 12",
                "correo", "jose.pena." + System.nanoTime() + "@example.com",
                "especialidad", "Danza Folklórica"
        );

        MvcResult createdRes = mockMvc.perform(post("/api/v1/docentes")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode createdDocente = objectMapper.readTree(createdRes.getResponse().getContentAsString()).path("data");
        long docenteId = createdDocente.path("id").asLong();
        long personaId = createdDocente.path("personaId").asLong();

        // Debe aparecer en la lista de docentes sin usuario
        assertTrue(docenteEstaEnSinUsuario(adminToken, docenteId));

        // Crear cuenta dejando nombreUsuario vacío -> backend genera docente.jose.pena sin acentos
        MvcResult userRes = mockMvc.perform(post("/api/v1/docentes/" + docenteId + "/usuario")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("password", "DocentePass123!"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.rol").value("DOCENTE"))
                .andExpect(jsonPath("$.data.personaId").value(personaId))
                .andReturn();

        JsonNode createdUser = objectMapper.readTree(userRes.getResponse().getContentAsString()).path("data");
        long userId = createdUser.path("id").asLong();
        assertTrue(createdUser.path("nombreUsuario").asText().startsWith("docente.jose.pena"));

        // Debe desaparecer de docentes sin usuario
        assertFalse(docenteEstaEnSinUsuario(adminToken, docenteId));

        // Intentar duplicar cuenta activa debe fallar con 400
        mockMvc.perform(post("/api/v1/docentes/" + docenteId + "/usuario")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("password", "DocentePass123!"))))
                .andExpect(status().isBadRequest());

        // Desactivar usuario -> vuelve a aparecer en pendientes y se puede reactivar limpiamente
        mockMvc.perform(delete("/api/v1/auth/usuarios/" + userId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        assertTrue(docenteEstaEnSinUsuario(adminToken, docenteId));

        mockMvc.perform(post("/api/v1/docentes/" + docenteId + "/usuario")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("password", "DocenteReactivado123!"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.rol").value("DOCENTE"))
                .andExpect(jsonPath("$.data.estado").value("ACTIVO"));

        assertFalse(docenteEstaEnSinUsuario(adminToken, docenteId));
    }

    @Test
    void pagoFoliosSonConsecutivosParaSuperAdminYSupervisorYEvitanColisiones() throws Exception {
        String adminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");
        String supervisorToken = crearUsuarioYObtenerToken("SUPERVISOR");
        Inscripcion inscripcion = crearInscripcionPrueba();

        String folio1Admin = obtenerSiguienteFolioPago(adminToken);
        String folio1Sup = obtenerSiguienteFolioPago(supervisorToken);
        assertEquals(folio1Admin, folio1Sup);
        assertTrue(folio1Admin.matches("^PAG-" + LocalDate.now().getYear() + "-\\d{4,}$"));

        // 1. Super Admin registra pago sin referencia explícita -> asigna folio1Admin
        Map<String, Object> pago1Payload = Map.of(
                "inscripcionId", inscripcion.getId(),
                "tipoPago", "INSCRIPCION",
                "periodo", "Abril 2026",
                "monto", 500.0,
                "estado", "PAGADO"
        );

        mockMvc.perform(post("/api/v1/pagos")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pago1Payload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.referencia").value(folio1Admin));

        String folio2Sup = obtenerSiguienteFolioPago(supervisorToken);
        assertNotEquals(folio1Admin, folio2Sup);
        assertEquals(folio2Sup, obtenerSiguienteFolioPago(adminToken));

        // 2. Supervisor intenta registrar pago con referencia obsoleta (colisión con folio1Admin)
        // El backend debe resolver la colisión automáticamente asignando folio2Sup sin duplicar ni fallar
        Map<String, Object> pago2Payload = Map.of(
                "inscripcionId", inscripcion.getId(),
                "tipoPago", "MENSUALIDAD",
                "periodo", "Mayo 2026",
                "monto", 400.0,
                "estado", "PAGADO",
                "referencia", folio1Admin
        );

        MvcResult pago2Res = mockMvc.perform(post("/api/v1/pagos")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pago2Payload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.referencia").value(folio2Sup))
                .andReturn();

        long pago2Id = objectMapper.readTree(pago2Res.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // 3. Siguiente folio debe ser consecutivo para ambos roles
        String folio3 = obtenerSiguienteFolioPago(adminToken);
        assertEquals(folio3, obtenerSiguienteFolioPago(supervisorToken));
        assertNotEquals(folio2Sup, folio3);

        // 4. Editar pago2 sin enviar referencia debe preservar intacto su folio2Sup
        mockMvc.perform(put("/api/v1/pagos/" + pago2Id)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "monto", 400.0,
                                "estado", "PAGADO"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.referencia").value(folio2Sup));
    }

    private String obtenerSiguienteCodigoDocente(String token) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/docentes/siguiente-codigo")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString())
                .path("data").path("codigo").asText();
    }

    private String obtenerSiguienteFolioPago(String token) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/pagos/siguiente-folio")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString())
                .path("data").path("folio").asText();
    }

    private boolean docenteEstaEnSinUsuario(String token, long docenteId) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/auth/usuarios/sin-usuario")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode docentes = objectMapper.readTree(res.getResponse().getContentAsString())
                .path("data").path("docentes");
        for (JsonNode d : docentes) {
            if (d.path("id").asLong() == docenteId) {
                return true;
            }
        }
        return false;
    }

    private Inscripcion crearInscripcionPrueba() {
        long suffix = System.nanoTime();
        Persona p = personaRepository.save(Persona.builder()
                .nombre("Alumno")
                .apellidoPaterno("Folio")
                .apellidoMaterno("Test")
                .correo(null)
                .build());
        Alumno alumno = alumnoRepository.save(Alumno.builder()
                .persona(p)
                .matricula("ALU-TEST-" + suffix)
                .qrCredentialHash(CredentialHash.sha256(UUID.randomUUID().toString()))
                .estado(EstadoRegistro.ACTIVO)
                .build());
        Curso curso = cursoRepository.save(Curso.builder()
                .nombre("Música Folio " + suffix)
                .build());
        CategoriaEdad categoria = categoriaEdadRepository.save(CategoriaEdad.builder()
                .nombre("General " + suffix)
                .build());
        OfertaCurso oferta = ofertaCursoRepository.save(OfertaCurso.builder()
                .curso(curso)
                .tipo("SEMESTRAL")
                .fechaInicio(LocalDate.now())
                .fechaFin(LocalDate.now().plusMonths(4))
                .build());
        Grupo grupo = grupoRepository.save(Grupo.builder()
                .oferta(oferta)
                .categoria(categoria)
                .nombreGrupo("Grupo Folio " + suffix)
                .build());
        return inscripcionRepository.save(Inscripcion.builder()
                .alumno(alumno)
                .grupo(grupo)
                .fechaInscripcion(LocalDate.now())
                .estado(EstadoInscripcion.ACTIVA)
                .build());
    }

    private String crearUsuarioYObtenerToken(String roleName) throws Exception {
        Rol rol = rolRepository.findByNombre(roleName)
                .orElseGet(() -> rolRepository.save(Rol.builder().nombre(roleName).descripcion(roleName).build()));
        String unique = roleName.toLowerCase() + "_id_" + System.nanoTime();
        Persona persona = personaRepository.save(Persona.builder()
                .nombre("Test")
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

        return objectMapper.readTree(loginRes.getResponse().getContentAsString())
                .path("data").path("token").asText();
    }
}
