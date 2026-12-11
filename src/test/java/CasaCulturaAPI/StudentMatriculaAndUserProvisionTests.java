package CasaCulturaAPI;

import CasaCulturaAPI.feature.alumnos.repository.AlumnoRepository;
import CasaCulturaAPI.feature.auth.repository.RolRepository;
import CasaCulturaAPI.feature.auth.repository.UsuarioRepository;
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
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class StudentMatriculaAndUserProvisionTests {

    private static final String PASSWORD = "AdminPassword123!";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonaRepository personaRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private AlumnoRepository alumnoRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void siguienteMatriculaEsIdenticaParaSuperAdminYSupervisorEIncrementaAlCrearAlumno() throws Exception {
        String adminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");
        String supervisorToken = crearUsuarioYObtenerToken("SUPERVISOR");

        MvcResult adminNextRes = mockMvc.perform(get("/api/v1/alumnos/siguiente-matricula")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();

        MvcResult supNextRes = mockMvc.perform(get("/api/v1/alumnos/siguiente-matricula")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();

        String adminNext = objectMapper.readTree(adminNextRes.getResponse().getContentAsString())
                .path("data").path("matricula").asText();
        String supNext = objectMapper.readTree(supNextRes.getResponse().getContentAsString())
                .path("data").path("matricula").asText();

        assertEquals(adminNext, supNext);
        assertTrue(adminNext.startsWith("ALU-" + LocalDate.now().getYear() + "-"));

        // Supervisor crea alumno con la siguiente matrícula calculada -> debe registrarse y avanzar el consecutivo
        Map<String, Object> alumnoPayload = Map.of(
                "nombre", "Lucia",
                "apellidoPaterno", "Mendoza",
                "apellidoMaterno", "Cruz",
                "matricula", supNext,
                "fechaNacimiento", "2010-05-15",
                "telefono", "9531234567",
                "direccion", "Calle Reforma 100",
                "correo", "lucia.mendoza." + System.nanoTime() + "@example.com"
        );

        MvcResult createRes = mockMvc.perform(post("/api/v1/alumnos")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(alumnoPayload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.alumno.matricula").value(adminNext))
                .andReturn();

        long createdAlumnoId = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .path("data").path("alumno").path("id").asLong();
        long createdPersonaId = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .path("data").path("alumno").path("personaId").asLong();

        // Siguiente matrícula ahora debe haber avanzado para ambos roles por igual
        MvcResult afterSupRes = mockMvc.perform(get("/api/v1/alumnos/siguiente-matricula")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult afterAdminRes = mockMvc.perform(get("/api/v1/alumnos/siguiente-matricula")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();

        String nextAfterSup = objectMapper.readTree(afterSupRes.getResponse().getContentAsString())
                .path("data").path("matricula").asText();
        String nextAfterAdmin = objectMapper.readTree(afterAdminRes.getResponse().getContentAsString())
                .path("data").path("matricula").asText();

        assertEquals(nextAfterAdmin, nextAfterSup);
        assertNotEquals(adminNext, nextAfterSup);

        // Supervisor crea cuenta de usuario para el alumno -> rol ALUMNO y usuario = matrícula oficial
        mockMvc.perform(post("/api/v1/alumnos/" + createdAlumnoId + "/usuario")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombreUsuario", adminNext,
                                "password", "Alumno123!"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.rol").value("ALUMNO"))
                .andExpect(jsonPath("$.data.nombreUsuario").value(adminNext))
                .andExpect(jsonPath("$.data.personaId").value(createdPersonaId));

        // Intentar crear un segundo usuario para el mismo alumno/persona debe ser rechazado (400)
        Rol rolAlumno = rolRepository.findByNombre("ALUMNO").orElseThrow();
        mockMvc.perform(post("/api/v1/auth/usuarios")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "personaId", createdPersonaId,
                                "rolId", rolAlumno.getId(),
                                "nombreUsuario", "dup_" + System.nanoTime(),
                                "password", "Alumno123!"
                        ))))
                .andExpect(status().isBadRequest());

        // Intentar crear otro usuario con mismo nombre de usuario en minúsculas debe ser rechazado (400)
        mockMvc.perform(post("/api/v1/auth/usuarios")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Otro",
                                "apellidoPaterno", "Alumno",
                                "rolId", rolAlumno.getId(),
                                "nombreUsuario", adminNext.toLowerCase(),
                                "password", "Alumno123!"
                        ))))
                .andExpect(status().isBadRequest());

        assertTrue(alumnoRepository.existsByMatriculaIgnoreCase(adminNext));
    }

    @Test
    void supervisorCreaAccesoAlumnoConLoginYBitacoraYBloqueaRolesAdministrativosYDocentes() throws Exception {
        String suffix = String.valueOf(System.nanoTime());
        String adminUsername = "adm_sup_usr_" + suffix;
        String supervisorUsername = "sup_usr_" + suffix;
        String adminToken = crearUsuarioYObtenerTokenConNombre(adminUsername, "SUPER_ADMIN");
        String supervisorToken = crearUsuarioYObtenerTokenConNombre(supervisorUsername, "SUPERVISOR");

        // 1. Supervisor registra un alumno sin cuenta de usuario
        String matricula = "ALU-2026-SUP" + suffix.substring(Math.max(0, suffix.length() - 5));
        MvcResult createAlumnoRes = mockMvc.perform(post("/api/v1/alumnos")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Diego",
                                "apellidoPaterno", "Ramirez",
                                "apellidoMaterno", "Solis",
                                "matricula", matricula,
                                "fechaNacimiento", "2011-08-20",
                                "telefono", "9537778899",
                                "direccion", "Centro Tlaxiaco",
                                "correo", "diego." + suffix + "@example.com"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();

        long alumnoId = objectMapper.readTree(createAlumnoRes.getResponse().getContentAsString())
                .path("data").path("alumno").path("id").asLong();

        // 2. Supervisor crea cuenta de acceso para el alumno (NO debe devolver 403)
        String studentPass = "Estudiante2026!";
        mockMvc.perform(post("/api/v1/alumnos/" + alumnoId + "/usuario")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombreUsuario", matricula,
                                "password", studentPass
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.rol").value("ALUMNO"))
                .andExpect(jsonPath("$.data.nombreUsuario").value(matricula));

        // 3. El alumno recién creado puede iniciar sesión con sus credenciales generadas
        MvcResult studentLoginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombreUsuario", matricula,
                                "password", studentPass
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andReturn();

        String studentToken = objectMapper.readTree(studentLoginRes.getResponse().getContentAsString())
                .path("data").path("token").asText();

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nombreUsuario").value(matricula))
                .andExpect(jsonPath("$.data.rol").value("ALUMNO"));

        // 4. La Bitácora de Actividad registra el alta con el Supervisor como responsable
        MvcResult bitacoraRes = mockMvc.perform(get("/api/v1/bitacora")
                        .param("modulo", "SEGURIDAD")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode eventos = objectMapper.readTree(bitacoraRes.getResponse().getContentAsString()).path("data");
        boolean foundSupervisorAudit = false;
        for (JsonNode ev : eventos) {
            if ("ALTA DE USUARIO".equalsIgnoreCase(ev.path("accion").asText())
                    && ev.path("titulo").asText().contains(matricula)
                    && supervisorUsername.equalsIgnoreCase(ev.path("usuarioUsername").asText())
                    && "SUPERVISOR".equalsIgnoreCase(ev.path("usuarioRol").asText())) {
                foundSupervisorAudit = true;
                break;
            }
        }
        assertTrue(foundSupervisorAudit, "La bitácora debe registrar al Supervisor como responsable del alta del usuario alumno.");

        // 5. Intentar crear nuevamente cuenta para el mismo alumno falla con 400 claro
        mockMvc.perform(post("/api/v1/alumnos/" + alumnoId + "/usuario")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombreUsuario", matricula,
                                "password", studentPass
                        ))))
                .andExpect(status().isBadRequest());

        // 6. Supervisor NO puede crear cuentas SUPER_ADMIN, ADMIN, SUPERVISOR ni DOCENTE (403 Forbidden)
        for (String forbiddenRoleName : java.util.List.of("SUPER_ADMIN", "ADMIN", "SUPERVISOR", "DOCENTE")) {
            Rol forbiddenRole = rolRepository.findByNombre(forbiddenRoleName)
                    .orElseGet(() -> rolRepository.save(Rol.builder()
                            .nombre(forbiddenRoleName)
                            .descripcion("Rol " + forbiddenRoleName)
                            .build()));

            mockMvc.perform(post("/api/v1/auth/usuarios")
                            .header("Authorization", "Bearer " + supervisorToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "nombre", "Bloqueado",
                                    "apellidoPaterno", forbiddenRoleName,
                                    "rolId", forbiddenRole.getId(),
                                    "nombreUsuario", "forb_" + forbiddenRoleName.toLowerCase() + "_" + suffix,
                                    "password", "Password123!"
                            ))))
                    .andExpect(status().isForbidden());
        }

        // 7. Supervisor NO puede crear cuenta de usuario para un Docente vía /api/v1/docentes/{id}/usuario (403)
        MvcResult createDocenteRes = mockMvc.perform(post("/api/v1/docentes")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Elena",
                                "apellidoPaterno", "Mora",
                                "apellidoMaterno", "Paz",
                                "especialidad", "Música",
                                "codigo", "DOC-SUP-" + suffix.substring(Math.max(0, suffix.length() - 4)),
                                "telefono", "9532223344",
                                "direccion", "Calle Independencia 123, Tlaxiaco",
                                "correo", "elena." + suffix + "@example.com"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();

        long docenteId = objectMapper.readTree(createDocenteRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        mockMvc.perform(post("/api/v1/docentes/" + docenteId + "/usuario")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombreUsuario", "doc.elena." + suffix,
                                "password", "Docente123!"
                        ))))
                .andExpect(status().isForbidden());
    }

    private String crearUsuarioYObtenerToken(String roleName) throws Exception {
        String unique = roleName.toLowerCase() + "_mat_" + System.nanoTime();
        return crearUsuarioYObtenerTokenConNombre(unique, roleName);
    }

    private String crearUsuarioYObtenerTokenConNombre(String unique, String roleName) throws Exception {
        Rol rol = rolRepository.findByNombre(roleName)
                .orElseGet(() -> rolRepository.save(Rol.builder()
                        .nombre(roleName)
                        .descripcion("Rol test " + roleName)
                        .build()));

        Persona persona = personaRepository.save(Persona.builder()
                .nombre("Test")
                .apellidoPaterno(roleName)
                .correo(unique + "@test.local")
                .build());

        usuarioRepository.save(Usuario.builder()
                .persona(persona)
                .rol(rol)
                .nombreUsuario(unique)
                .passwordHash(passwordEncoder.encode(PASSWORD))
                .estado(EstadoRegistro.ACTIVO)
                .debeCambiarPassword(false)
                .build());

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombreUsuario", unique,
                                "password", PASSWORD
                        ))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        return json.path("data").path("token").asText();
    }
}
