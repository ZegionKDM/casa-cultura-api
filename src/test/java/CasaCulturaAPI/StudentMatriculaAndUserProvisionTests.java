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

    private String crearUsuarioYObtenerToken(String roleName) throws Exception {
        Rol rol = rolRepository.findByNombre(roleName)
                .orElseGet(() -> rolRepository.save(Rol.builder()
                        .nombre(roleName)
                        .descripcion("Rol test " + roleName)
                        .build()));

        String unique = roleName.toLowerCase() + "_mat_" + System.nanoTime();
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
