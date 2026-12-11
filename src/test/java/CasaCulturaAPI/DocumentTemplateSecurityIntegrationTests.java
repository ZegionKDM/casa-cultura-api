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

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class DocumentTemplateSecurityIntegrationTests {

    private static final String PASSWORD = "AdminPassword123!";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonaRepository personaRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void supervisorNoPuedeSubirNiRestablecerDisenosPeroSiConsultarElActivo() throws Exception {
        String supervisorToken = crearUsuarioYObtenerToken("SUPERVISOR");
        String adminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");

        MockMultipartFile pngFile = new MockMultipartFile(
                "archivo",
                "fondo-credencial.png",
                "image/png",
                new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}
        );

        // Supervisor bloqueado con 403 al intentar subir o restablecer diseños
        mockMvc.perform(multipart("/api/v1/configuracion/institucion/plantillas/credencial")
                        .file(pngFile)
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(multipart("/api/v1/configuracion/institucion/plantillas/diploma")
                        .file(pngFile)
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/configuracion/institucion/plantillas/credencial")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isForbidden());

        // Super Admin sube un diseño de credencial
        MvcResult firstUpload = mockMvc.perform(multipart("/api/v1/configuracion/institucion/plantillas/credencial")
                        .file(pngFile)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.credencialPlantillaUrl", containsString("/uploads/plantillas/credencial/plantilla_credencial_")))
                .andReturn();

        JsonNode firstJson = objectMapper.readTree(firstUpload.getResponse().getContentAsString());
        String firstUrl = firstJson.path("data").path("credencialPlantillaUrl").asText();
        assertNotNull(firstUrl);

        // Supervisor consulta la configuración institucional y recibe el diseño activo del Super Admin
        mockMvc.perform(get("/api/v1/configuracion/institucion")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.credencialPlantillaUrl").value(firstUrl));

        // Super Admin reemplaza el diseño con otro archivo y se genera una URL nueva
        MockMultipartFile webpFile = new MockMultipartFile(
                "archivo",
                "fondo-credencial-v2.webp",
                "image/webp",
                "RIFFxxxxWEBPVP8 ".getBytes()
        );
        MvcResult secondUpload = mockMvc.perform(multipart("/api/v1/configuracion/institucion/plantillas/credencial")
                        .file(webpFile)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.credencialPlantillaUrl", containsString(".webp")))
                .andReturn();

        String secondUrl = objectMapper.readTree(secondUpload.getResponse().getContentAsString())
                .path("data").path("credencialPlantillaUrl").asText();
        assertNotEquals(firstUrl, secondUrl);

        // Super Admin restablece el diseño al oficial (null)
        mockMvc.perform(delete("/api/v1/configuracion/institucion/plantillas/credencial")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.credencialPlantillaUrl", nullValue()));
    }

    @Test
    void superAdminRechazaFormatoInvalidoEnPlantillaDiploma() throws Exception {
        String adminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");

        MockMultipartFile pdfFile = new MockMultipartFile(
                "archivo",
                "diploma.pdf",
                "application/pdf",
                "%PDF-1.4".getBytes()
        );

        mockMvc.perform(multipart("/api/v1/configuracion/institucion/plantillas/diploma")
                        .file(pdfFile)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("PNG, JPG o WEBP")));
    }

    @Test
    void soloSuperAdminPuedeRestablecerPlantillasYResetEsIndependienteEntreCredencialYDiploma() throws Exception {
        String superAdminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");
        String adminToken = crearUsuarioYObtenerToken("ADMIN");
        String supervisorToken = crearUsuarioYObtenerToken("SUPERVISOR");

        MockMultipartFile credPng = new MockMultipartFile(
                "archivo",
                "credencial-custom.png",
                "image/png",
                new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}
        );
        MockMultipartFile dipPng = new MockMultipartFile(
                "archivo",
                "diploma-custom.png",
                "image/png",
                new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}
        );

        // 1. ADMIN y SUPERVISOR son rechazados con 403 en DELETE y POST /reset para ambas plantillas
        for (String forbiddenToken : new String[]{adminToken, supervisorToken}) {
            mockMvc.perform(delete("/api/v1/configuracion/institucion/plantillas/credencial")
                            .header("Authorization", "Bearer " + forbiddenToken))
                    .andExpect(status().isForbidden());

            mockMvc.perform(delete("/api/v1/configuracion/institucion/plantillas/diploma")
                            .header("Authorization", "Bearer " + forbiddenToken))
                    .andExpect(status().isForbidden());

            mockMvc.perform(post("/api/v1/configuracion/institucion/plantillas/credencial/reset")
                            .header("Authorization", "Bearer " + forbiddenToken))
                    .andExpect(status().isForbidden());

            mockMvc.perform(post("/api/v1/configuracion/institucion/plantillas/diploma/reset")
                            .header("Authorization", "Bearer " + forbiddenToken))
                    .andExpect(status().isForbidden());
        }

        // 2. SUPER_ADMIN sube ambos diseños personalizados
        MvcResult credUpload = mockMvc.perform(multipart("/api/v1/configuracion/institucion/plantillas/credencial")
                        .file(credPng)
                        .header("Authorization", "Bearer " + superAdminToken))
                .andExpect(status().isOk())
                .andReturn();
        String credUrl = objectMapper.readTree(credUpload.getResponse().getContentAsString())
                .path("data").path("credencialPlantillaUrl").asText();
        assertNotNull(credUrl);

        MvcResult dipUpload = mockMvc.perform(multipart("/api/v1/configuracion/institucion/plantillas/diploma")
                        .file(dipPng)
                        .header("Authorization", "Bearer " + superAdminToken))
                .andExpect(status().isOk())
                .andReturn();
        String dipUrl = objectMapper.readTree(dipUpload.getResponse().getContentAsString())
                .path("data").path("diplomaPlantillaUrl").asText();
        assertNotNull(dipUrl);

        // 3. Restablecer Credencial NO afecta Diploma
        mockMvc.perform(delete("/api/v1/configuracion/institucion/plantillas/credencial")
                        .header("Authorization", "Bearer " + superAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.credencialPlantillaUrl", nullValue()))
                .andExpect(jsonPath("$.data.diplomaPlantillaUrl").value(dipUrl));

        // 4. Restablecer Diploma vía POST /reset NO afecta Credencial (que sigue en null)
        mockMvc.perform(post("/api/v1/configuracion/institucion/plantillas/diploma/reset")
                        .header("Authorization", "Bearer " + superAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.credencialPlantillaUrl", nullValue()))
                .andExpect(jsonPath("$.data.diplomaPlantillaUrl", nullValue()));
    }

    private String crearUsuarioYObtenerToken(String roleName) throws Exception {
        String suffix = String.valueOf(System.nanoTime());
        Rol rol = rolRepository.findByNombre(roleName)
                .orElseGet(() -> rolRepository.save(Rol.builder().nombre(roleName).descripcion("Test " + roleName).build()));

        Persona persona = personaRepository.save(Persona.builder()
                .nombre("User" + roleName)
                .apellidoPaterno("Test")
                .apellidoMaterno("Auth")
                .correo(roleName.toLowerCase() + "." + suffix + "@test.mx")
                .telefono("9530000000")
                .build());

        String username = roleName.toLowerCase() + "_tpl_" + suffix;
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
