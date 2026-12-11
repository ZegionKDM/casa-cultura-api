package CasaCulturaAPI;

import CasaCulturaAPI.feature.auth.repository.RolRepository;
import CasaCulturaAPI.feature.auth.repository.UsuarioRepository;
import CasaCulturaAPI.security.JwtService;
import CasaCulturaAPI.security.RateLimitFilter;
import CasaCulturaAPI.shared.entity.EstadoRegistro;
import CasaCulturaAPI.shared.entity.Persona;
import CasaCulturaAPI.shared.entity.Rol;
import CasaCulturaAPI.shared.entity.Usuario;
import CasaCulturaAPI.shared.repository.PersonaRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "security.rate-limit.enabled=true",
        "security.rate-limit.login-per-minute=10",
        "security.rate-limit.ai-per-minute=15",
        "security.rate-limit.api-per-minute=120"
})
class SecurityHardeningTests {

    @Autowired MockMvc mockMvc;
    @Autowired JwtService jwtService;
    @Autowired RateLimitFilter rateLimitFilter;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired PersonaRepository personaRepository;
    @Autowired RolRepository rolRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Value("${security.jwt.secret}") String jwtSecret;

    @BeforeEach
    void resetRateLimits() {
        rateLimitFilter.clearBuckets();
    }

    @Test
    void baseRolesExistAndJwtExpirationIsTwoHours() {
        assertTrue(rolRepository.findByNombre("SUPER_ADMIN").isPresent());
        assertTrue(rolRepository.findByNombre("SUPERVISOR").isPresent());
        assertTrue(rolRepository.findByNombre("DOCENTE").isPresent());
        assertTrue(rolRepository.findByNombre("ALUMNO").isPresent());
        assertEquals(7_200_000L, jwtService.getExpirationMillis());
    }

    @Test
    void newUserRequiresPasswordChangeAndPostChangePasswordWorks() throws Exception {
        String suffix = String.valueOf(System.nanoTime());
        String username = "secuser-" + suffix;
        String initialPass = "InitialPass123!";
        String updatedPass = "UpdatedPass456!";

        Rol supervisorRole = rolRepository.findByNombre("SUPERVISOR").orElseThrow();
        Persona persona = personaRepository.save(Persona.builder()
                .nombre("Seguridad")
                .apellidoPaterno("Prueba")
                .build());
        Usuario saved = usuarioRepository.save(Usuario.builder()
                .persona(persona)
                .rol(supervisorRole)
                .nombreUsuario(username)
                .passwordHash(passwordEncoder.encode(initialPass))
                .estado(EstadoRegistro.ACTIVO)
                .build());

        // Por defecto todo usuario nuevo requiere cambio de contraseña
        assertTrue(Boolean.TRUE.equals(saved.getDebeCambiarPassword()));

        // 1. Login devuelve mustChangePassword=true y expiresIn=7200000
        String loginBody = mockMvc.perform(post("/api/auth/login")
                        .header("X-Forwarded-For", "10.0.0.11")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombreUsuario\":\"" + username + "\",\"password\":\"" + initialPass + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.expiresIn").value(7_200_000))
                .andExpect(jsonPath("$.data.mustChangePassword").value(true))
                .andExpect(jsonPath("$.data.debeCambiarPassword").value(true))
                .andReturn().getResponse().getContentAsString();

        String token = extractToken(loginBody);

        // 2. /me devuelve mustChangePassword=true
        mockMvc.perform(get("/api/auth/me")
                        .header("X-Forwarded-For", "10.0.0.11")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mustChangePassword").value(true));

        // 3. Rechaza usar la misma contraseña como nueva
        mockMvc.perform(post("/api/auth/change-password")
                        .header("X-Forwarded-For", "10.0.0.11")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"passwordActual\":\"" + initialPass + "\",\"passwordNueva\":\"" + initialPass + "\"}"))
                .andExpect(status().isBadRequest());

        // 4. Cambia correctamente la contraseña y actualiza mustChangePassword=false
        mockMvc.perform(post("/api/auth/change-password")
                        .header("X-Forwarded-For", "10.0.0.11")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"passwordActual\":\"" + initialPass + "\",\"passwordNueva\":\"" + updatedPass + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mustChangePassword").value(false));

        // 5. /me refleja mustChangePassword=false
        mockMvc.perform(get("/api/auth/me")
                        .header("X-Forwarded-For", "10.0.0.11")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mustChangePassword").value(false));
    }

    @Test
    void refreshEndpointRenewsValidTokenAndRejectsExpiredOrInactiveUsers() throws Exception {
        String suffix = String.valueOf(System.nanoTime());
        String username = "refreshuser-" + suffix;
        String pass = "RefreshPass123!";

        Rol supervisorRole = rolRepository.findByNombre("SUPERVISOR").orElseThrow();
        Persona persona = personaRepository.save(Persona.builder()
                .nombre("Refresh")
                .apellidoPaterno("Tester")
                .build());
        Usuario user = usuarioRepository.save(Usuario.builder()
                .persona(persona)
                .rol(supervisorRole)
                .nombreUsuario(username)
                .passwordHash(passwordEncoder.encode(pass))
                .estado(EstadoRegistro.ACTIVO)
                .debeCambiarPassword(true)
                .build());

        // 1. Login inicial
        String loginBody = mockMvc.perform(post("/api/auth/login")
                        .header("X-Forwarded-For", "10.0.0.31")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombreUsuario\":\"" + username + "\",\"password\":\"" + pass + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String originalToken = extractToken(loginBody);

        // 2. POST /api/auth/refresh con JWT válido devuelve nuevo JWT de 2 horas respetando mustChangePassword
        String refreshBody = mockMvc.perform(post("/api/auth/refresh")
                        .header("X-Forwarded-For", "10.0.0.31")
                        .header("Authorization", "Bearer " + originalToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.expiresIn").value(7_200_000))
                .andExpect(jsonPath("$.data.mustChangePassword").value(true))
                .andExpect(jsonPath("$.data.debeCambiarPassword").value(true))
                .andReturn().getResponse().getContentAsString();
        String refreshedToken = extractToken(refreshBody);
        assertNotNull(refreshedToken);
        assertNotEquals(originalToken, refreshedToken);

        // 3. Alias /api/v1/auth/refresh también funciona con el token renovado
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Forwarded-For", "10.0.0.31")
                        .header("Authorization", "Bearer " + refreshedToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.expiresIn").value(7_200_000));

        // 4. Token ya expirado debe ser rechazado con 401 Unauthorized
        Instant past = Instant.now().minusSeconds(60);
        String expiredToken = Jwts.builder()
                .subject(username)
                .claim("role", "SUPERVISOR")
                .issuedAt(Date.from(past.minusSeconds(7200)))
                .expiration(Date.from(past))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)))
                .compact();

        mockMvc.perform(post("/api/auth/refresh")
                        .header("X-Forwarded-For", "10.0.0.31")
                        .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized());

        // 5. Usuario desactivado en BD debe ser rechazado con 401 aunque el JWT aún no expire
        user.setEstado(EstadoRegistro.INACTIVO);
        usuarioRepository.save(user);

        mockMvc.perform(post("/api/auth/refresh")
                        .header("X-Forwarded-For", "10.0.0.31")
                        .header("Authorization", "Bearer " + refreshedToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void sensitiveEndpointsAreNotPublicAndEnforceRoles() throws Exception {
        // /api/v1/pagos/test-email ya NO es público
        mockMvc.perform(post("/api/v1/pagos/test-email")
                        .header("X-Forwarded-For", "10.0.0.21")
                        .param("correo", "attacker@example.com"))
                .andExpect(status().isUnauthorized());

        // Otros módulos privados exigen autenticación
        mockMvc.perform(get("/api/v1/alumnos").header("X-Forwarded-For", "10.0.0.21"))
                .andExpect(status().isUnauthorized());

        // Tokens JWE (5 segmentos, incluso con compresión zip=DEF) son rechazados de inmediato
        String fakeCompressedJwe = "eyJhbGciOiJkaXIiLCJlbmMiOiJBMjU2R0NNIiwiemlwIjoiREVGIn0..iv.ciphertext.tag";
        assertThrows(io.jsonwebtoken.JwtException.class, () -> jwtService.extractUsername(fakeCompressedJwe));
        mockMvc.perform(get("/api/v1/alumnos")
                        .header("X-Forwarded-For", "10.0.0.21")
                        .header("Authorization", "Bearer " + fakeCompressedJwe))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/ai/status").header("X-Forwarded-For", "10.0.0.21"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/configuracion/institucion").header("X-Forwarded-For", "10.0.0.21"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rateLimitBlocksExcessiveLoginAndAiAndGeneralApiRequests() throws Exception {
        // 1. Login: 10 permitidos, 11º devuelve 429 Too Many Requests
        for (int i = 0; i < 10; i++) {
            int status = mockMvc.perform(post("/api/auth/login")
                            .header("X-Forwarded-For", "192.0.2.50")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"nombreUsuario\":\"noexiste\",\"password\":\"wrongpass123\"}"))
                    .andReturn().getResponse().getStatus();
            assertNotEquals(429, status, "Intento " + (i + 1) + " no debería exceder el límite de login");
        }
        mockMvc.perform(post("/api/auth/login")
                        .header("X-Forwarded-For", "192.0.2.50")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombreUsuario\":\"noexiste\",\"password\":\"wrongpass123\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data.error").value("TOO_MANY_REQUESTS"));

        // 2. AI: 15 permitidos, 16º devuelve 429
        for (int i = 0; i < 15; i++) {
            int status = mockMvc.perform(get("/api/ai/status")
                            .header("X-Forwarded-For", "192.0.2.51"))
                    .andReturn().getResponse().getStatus();
            assertNotEquals(429, status);
        }
        mockMvc.perform(get("/api/ai/status")
                        .header("X-Forwarded-For", "192.0.2.51"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.data.error").value("TOO_MANY_REQUESTS"));

        // 3. Resto de /api/**: 120 permitidos, 121º devuelve 429
        for (int i = 0; i < 120; i++) {
            int status = mockMvc.perform(get("/api/v1/alumnos")
                            .header("X-Forwarded-For", "192.0.2.52"))
                    .andReturn().getResponse().getStatus();
            assertNotEquals(429, status);
        }
        mockMvc.perform(get("/api/v1/alumnos")
                        .header("X-Forwarded-For", "192.0.2.52"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.data.error").value("TOO_MANY_REQUESTS"));
    }

    private static String extractToken(String response) {
        String marker = "\"token\":\"";
        int start = response.indexOf(marker) + marker.length();
        return response.substring(start, response.indexOf('"', start));
    }
}
