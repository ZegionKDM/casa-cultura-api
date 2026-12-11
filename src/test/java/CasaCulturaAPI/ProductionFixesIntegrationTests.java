package CasaCulturaAPI;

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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ProductionFixesIntegrationTests {

    private static final String PASSWORD = "TestPassword123!";

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonaRepository personaRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void fotoSubidaEsAccesiblePublicamenteEnUploads() throws Exception {
        String token = crearUsuarioYObtenerToken("SUPERVISOR");
        byte[] fakeWebp = new byte[]{0x52, 0x49, 0x46, 0x46, 0x24, 0x00, 0x00, 0x00, 0x57, 0x45, 0x42, 0x50};

        MockMultipartFile file = new MockMultipartFile(
                "archivo",
                "perfil_alumno.webp",
                "image/webp",
                fakeWebp
        );

        MvcResult uploadResult = mockMvc.perform(multipart("/api/v1/archivos/fotos/alumno")
                        .file(file)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();

        JsonNode root = objectMapper.readTree(uploadResult.getResponse().getContentAsString());
        String uploadedUrl = root.path("data").path("url").asText();
        assertTrue(uploadedUrl.startsWith("/uploads/fotos/alumnos/"));

        try {
            mockMvc.perform(get(uploadedUrl))
                    .andExpect(status().isOk());
        } finally {
            String relative = uploadedUrl.replaceFirst("^/uploads/", "");
            Path savedPath = Paths.get("uploads").resolve(relative).normalize();
            Files.deleteIfExists(savedPath);
        }
    }

    @Test
    void categoriasEdadSoportanRangoEdicionYEliminacionSeguraParaAdminYSupervisor() throws Exception {
        String adminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");
        String supervisorToken = crearUsuarioYObtenerToken("SUPERVISOR");
        String suffix = String.valueOf(System.nanoTime());

        // 1. Validación de rango inválido (edadMinima > edadMaxima)
        mockMvc.perform(post("/api/v1/categorias-edad")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombre": "Rango Invalido %s",
                                  "edadMinima": 18,
                                  "edadMaxima": 10
                                }
                                """.formatted(suffix)))
                .andExpect(status().isBadRequest());

        // 2. Creación válida por SUPERVISOR con rango de edad
        MvcResult createCat = mockMvc.perform(post("/api/v1/categorias-edad")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombre": "Infantil %s",
                                  "edadMinima": 6,
                                  "edadMaxima": 12
                                }
                                """.formatted(suffix)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.nombre").value("Infantil " + suffix))
                .andExpect(jsonPath("$.data.edadMinima").value(6))
                .andExpect(jsonPath("$.data.edadMaxima").value(12))
                .andReturn();

        long categoriaId = objectMapper.readTree(createCat.getResponse().getContentAsString()).path("data").path("id").asLong();

        // 3. Edición por SUPER_ADMIN
        mockMvc.perform(put("/api/v1/categorias-edad/{id}", categoriaId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombre": "Infantil Plus %s",
                                  "edadMinima": 7,
                                  "edadMaxima": 13
                                }
                                """.formatted(suffix)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nombre").value("Infantil Plus " + suffix))
                .andExpect(jsonPath("$.data.edadMinima").value(7))
                .andExpect(jsonPath("$.data.edadMaxima").value(13));

        // 4. Crear curso, oferta y grupo asociado a la categoría
        long cursoId = objectMapper.readTree(
                mockMvc.perform(post("/api/v1/cursos")
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"nombre\": \"Taller Pintura " + suffix + "\"}"))
                        .andExpect(status().isCreated())
                        .andReturn().getResponse().getContentAsString()
        ).path("data").path("id").asLong();

        long ofertaId = objectMapper.readTree(
                mockMvc.perform(post("/api/v1/ofertas")
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "cursoId": %d,
                                          "tipo": "SEMESTRAL 2026-A",
                                          "fechaInicio": "2026-02-01",
                                          "fechaFin": "2026-07-15"
                                        }
                                        """.formatted(cursoId)))
                        .andExpect(status().isCreated())
                        .andReturn().getResponse().getContentAsString()
        ).path("data").path("id").asLong();

        // 5. Actualizar fechas de oferta como SUPERVISOR y como SUPER_ADMIN (Issue 3)
        mockMvc.perform(put("/api/v1/ofertas/{id}", ofertaId)
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "cursoId": %d,
                                  "tipo": "SEMESTRAL 2026-B",
                                  "fechaInicio": "2026-08-10",
                                  "fechaFin": "2026-12-18"
                                }
                                """.formatted(cursoId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tipo").value("SEMESTRAL 2026-B"))
                .andExpect(jsonPath("$.data.fechaInicio").value("2026-08-10"))
                .andExpect(jsonPath("$.data.fechaFin").value("2026-12-18"));

        mockMvc.perform(put("/api/v1/ofertas/{id}", ofertaId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "cursoId": %d,
                                  "tipo": "CURSO DE VERANO 2026",
                                  "fechaInicio": "2026-07-01",
                                  "fechaFin": "2026-08-15"
                                }
                                """.formatted(cursoId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tipo").value("CURSO DE VERANO 2026"));

        // 6. Asociar un grupo a la categoría y verificar que NO permita eliminarla mientras esté en uso
        mockMvc.perform(post("/api/v1/grupos")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "ofertaId": %d,
                                  "categoriaId": %d,
                                  "nombreGrupo": "Grupo A %s"
                                }
                                """.formatted(ofertaId, categoriaId, suffix)))
                .andExpect(status().isCreated());

        mockMvc.perform(delete("/api/v1/categorias-edad/{id}", categoriaId)
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("está asignada")));

        // 7. Categoría sin grupos asignados sí se puede eliminar (por SUPERVISOR)
        long unusedCategoryId = objectMapper.readTree(
                mockMvc.perform(post("/api/v1/categorias-edad")
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "nombre": "Temporal %s",
                                          "edadMinima": 18,
                                          "edadMaxima": 65
                                        }
                                        """.formatted(suffix)))
                        .andExpect(status().isCreated())
                        .andReturn().getResponse().getContentAsString()
        ).path("data").path("id").asLong();

        mockMvc.perform(delete("/api/v1/categorias-edad/{id}", unusedCategoryId)
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk());
    }

    private String crearUsuarioYObtenerToken(String roleName) throws Exception {
        String suffix = roleName.toLowerCase() + "_" + System.nanoTime();
        Rol role = rolRepository.findByNombre(roleName)
                .orElseGet(() -> rolRepository.save(Rol.builder().nombre(roleName).build()));

        Persona persona = personaRepository.save(Persona.builder()
                .nombre("Usuario")
                .apellidoPaterno("Prueba")
                .fechaNacimiento(LocalDate.of(1992, 4, 12))
                .correo(suffix + "@test.com")
                .telefono("9531112233")
                .direccion("Tlaxiaco Centro")
                .build());

        usuarioRepository.save(Usuario.builder()
                .persona(persona)
                .rol(role)
                .nombreUsuario(suffix)
                .passwordHash(passwordEncoder.encode(PASSWORD))
                .estado(EstadoRegistro.ACTIVO)
                .debeCambiarPassword(false)
                .build());

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombreUsuario\":\"" + suffix + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String token = loginJson.path("data").path("token").asText();
        assertTrue(!token.isBlank(), "El token JWT de login no debe estar vacío");
        return token;
    }
}
