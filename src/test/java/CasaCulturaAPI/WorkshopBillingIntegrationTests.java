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
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class WorkshopBillingIntegrationTests {

    private static final String PASSWORD = "BillingPassword123!";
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
    void tallerSinInscripcionPermiteNMensualidadesRechazaInscripcionYNoGeneraAlertaInscripcion() throws Exception {
        String supervisorToken = crearUsuarioYObtenerToken("SUPERVISOR");
        Curso curso = crearCurso("Taller Sin Inscripcion");

        // Supervisor crea oferta de 6 meses SIN inscripción y mensualidad de $200
        Map<String, Object> ofertaPayload = Map.of(
                "cursoId", curso.getId(),
                "tipo", "SEMESTRAL",
                "fechaInicio", "2026-01-01",
                "fechaFin", "2026-06-30",
                "cobraInscripcion", false,
                "costoInscripcion", 0,
                "costoMensualidad", 200
        );

        MvcResult ofertaRes = mockMvc.perform(post("/api/v1/ofertas")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ofertaPayload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.cobraInscripcion").value(false))
                .andExpect(jsonPath("$.data.costoInscripcion").value(0.0))
                .andExpect(jsonPath("$.data.costoMensualidad").value(200.0))
                .andReturn();

        long ofertaId = objectMapper.readTree(ofertaRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        Inscripcion inscripcion = crearInscripcionEnOferta(ofertaId, "sin.insc");

        // Las notificaciones NO deben incluir alertas de inscripción para esta inscripción
        MvcResult notifRes = mockMvc.perform(get("/api/v1/notificaciones")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode notifs = objectMapper.readTree(notifRes.getResponse().getContentAsString()).path("data");
        for (JsonNode n : notifs) {
            if (n.path("metadata").path("inscripcionId").asLong(-1) == inscripcion.getId()) {
                assertFalse(n.path("id").asText("").startsWith("inscripcion-"),
                        "No debe existir alerta de inscripción pendiente/retrasada si cobraInscripcion=false");
                assertNotEquals("PAGO_INSCRIPCION_PENDIENTE", n.path("tipo").asText());
            }
        }

        // Intentar cobrar INSCRIPCION debe ser rechazado con 400
        Map<String, Object> pagoInsc = Map.of(
                "inscripcionId", inscripcion.getId(),
                "tipoPago", "INSCRIPCION",
                "periodo", "Enero 2026",
                "estado", "PAGADO"
        );
        mockMvc.perform(post("/api/v1/pagos")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pagoInsc)))
                .andExpect(status().isBadRequest());

        // Debe permitir exactamente 6 mensualidades con monto automático de $200
        String[] periodos = {"Enero 2026", "Febrero 2026", "Marzo 2026", "Abril 2026", "Mayo 2026", "Junio 2026"};
        for (String periodo : periodos) {
            Map<String, Object> pagoMens = new HashMap<>();
            pagoMens.put("inscripcionId", inscripcion.getId());
            pagoMens.put("tipoPago", "MENSUALIDAD");
            pagoMens.put("periodo", periodo);
            pagoMens.put("estado", "PAGADO");
            mockMvc.perform(post("/api/v1/pagos")
                            .header("Authorization", "Bearer " + supervisorToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(pagoMens)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.data.monto").value(200.0));
        }

        // La 7a mensualidad debe rechazarse (límite = 6)
        Map<String, Object> pagoExtra = Map.of(
                "inscripcionId", inscripcion.getId(),
                "tipoPago", "MENSUALIDAD",
                "periodo", "Julio 2026",
                "estado", "PAGADO"
        );
        mockMvc.perform(post("/api/v1/pagos")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pagoExtra)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void tallerConInscripcionPermiteInscripcionYNMenosUnoMensualidadesYEdicionEnAmbosRoles() throws Exception {
        String adminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");
        String supervisorToken = crearUsuarioYObtenerToken("SUPERVISOR");
        Curso curso = crearCurso("Taller Con Inscripcion");

        // Super Admin crea oferta de 6 meses CON inscripción ($300) y mensualidad ($200)
        Map<String, Object> ofertaPayload = Map.of(
                "cursoId", curso.getId(),
                "tipo", "SEMESTRAL",
                "fechaInicio", "2026-01-01",
                "fechaFin", "2026-06-30",
                "cobraInscripcion", true,
                "costoInscripcion", 300,
                "costoMensualidad", 200
        );

        MvcResult ofertaRes = mockMvc.perform(post("/api/v1/ofertas")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ofertaPayload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.cobraInscripcion").value(true))
                .andExpect(jsonPath("$.data.costoInscripcion").value(300.0))
                .andExpect(jsonPath("$.data.costoMensualidad").value(200.0))
                .andReturn();

        long ofertaId = objectMapper.readTree(ofertaRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // Supervisor edita los costos de la oferta a $350 inscripción / $250 mensualidad
        Map<String, Object> editPayload = Map.of(
                "cursoId", curso.getId(),
                "tipo", "SEMESTRAL",
                "fechaInicio", "2026-01-01",
                "fechaFin", "2026-06-30",
                "cobraInscripcion", true,
                "costoInscripcion", 350,
                "costoMensualidad", 250
        );
        mockMvc.perform(put("/api/v1/ofertas/" + ofertaId)
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(editPayload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.costoInscripcion").value(350.0))
                .andExpect(jsonPath("$.data.costoMensualidad").value(250.0));

        Inscripcion inscripcion = crearInscripcionEnOferta(ofertaId, "con.insc");

        // Las notificaciones deben incluir alerta de inscripción con monto dinámico 350.0
        MvcResult notifRes = mockMvc.perform(get("/api/v1/notificaciones")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        boolean foundPendingInsc = false;
        for (JsonNode n : objectMapper.readTree(notifRes.getResponse().getContentAsString()).path("data")) {
            if (n.path("metadata").path("inscripcionId").asLong(-1) == inscripcion.getId()
                    && n.path("id").asText("").startsWith("inscripcion-")) {
                assertEquals(350.0, n.path("metadata").path("monto").asDouble(), 0.01);
                foundPendingInsc = true;
            }
        }
        assertTrue(foundPendingInsc, "Debe generar notificación de inscripción pendiente/retrasada con costo configurado ($350)");

        // Cobrar INSCRIPCION sin monto explícito => resuelve automáticamente 350.0
        Map<String, Object> pagoInsc = Map.of(
                "inscripcionId", inscripcion.getId(),
                "tipoPago", "INSCRIPCION",
                "periodo", "Enero 2026",
                "estado", "PAGADO"
        );
        mockMvc.perform(post("/api/v1/pagos")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pagoInsc)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.monto").value(350.0));

        // Debe permitir exactamente 5 mensualidades (6 meses - 1 de inscripción) a $250
        String[] periodos = {"Febrero 2026", "Marzo 2026", "Abril 2026", "Mayo 2026", "Junio 2026"};
        for (String periodo : periodos) {
            Map<String, Object> pagoMens = Map.of(
                    "inscripcionId", inscripcion.getId(),
                    "tipoPago", "MENSUALIDAD",
                    "periodo", periodo,
                    "estado", "PAGADO"
            );
            mockMvc.perform(post("/api/v1/pagos")
                            .header("Authorization", "Bearer " + supervisorToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(pagoMens)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.data.monto").value(250.0));
        }

        // La 6a mensualidad debe rechazarse (límite = 5)
        Map<String, Object> pagoExtra = Map.of(
                "inscripcionId", inscripcion.getId(),
                "tipoPago", "MENSUALIDAD",
                "periodo", "Julio 2026",
                "estado", "PAGADO"
        );
        mockMvc.perform(post("/api/v1/pagos")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pagoExtra)))
                .andExpect(status().isBadRequest());
    }

    private Curso crearCurso(String prefix) {
        return cursoRepository.save(Curso.builder()
                .nombre(prefix + " " + UUID.randomUUID().toString().substring(0, 6))
                .build());
    }

    private Inscripcion crearInscripcionEnOferta(Long ofertaId, String tag) {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        Persona persona = personaRepository.save(Persona.builder()
                .nombre("Alumno")
                .apellidoPaterno("Cuota")
                .apellidoMaterno(suffix)
                .correo(tag + "." + suffix + "@example.com")
                .telefono("9530001122")
                .build());

        Alumno alumno = alumnoRepository.save(Alumno.builder()
                .persona(persona)
                .matricula("ALU-BILL-" + suffix)
                .qrCredentialHash(CredentialHash.sha256(UUID.randomUUID().toString()))
                .estado(EstadoRegistro.ACTIVO)
                .build());

        CategoriaEdad categoria = categoriaEdadRepository.save(CategoriaEdad.builder()
                .nombre("Cat-" + suffix)
                .build());

        OfertaCurso oferta = ofertaCursoRepository.findById(ofertaId).orElseThrow();

        Grupo grupo = grupoRepository.save(Grupo.builder()
                .oferta(oferta)
                .categoria(categoria)
                .nombreGrupo("Grupo " + suffix)
                .build());

        return inscripcionRepository.save(Inscripcion.builder()
                .alumno(alumno)
                .grupo(grupo)
                .fechaInscripcion(LocalDate.of(2026, 1, 1))
                .estado(EstadoInscripcion.ACTIVA)
                .build());
    }

    private String crearUsuarioYObtenerToken(String roleName) throws Exception {
        Rol rol = rolRepository.findByNombre(roleName)
                .orElseGet(() -> rolRepository.save(Rol.builder().nombre(roleName).descripcion(roleName).build()));

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String username = roleName.toLowerCase() + ".bill." + suffix;
        String email = username + "@example.com";

        Persona persona = personaRepository.save(Persona.builder()
                .nombre("User")
                .apellidoPaterno(roleName)
                .apellidoMaterno("Test")
                .correo(email)
                .telefono("9531234567")
                .build());

        usuarioRepository.save(Usuario.builder()
                .persona(persona)
                .rol(rol)
                .nombreUsuario(username)
                .passwordHash(passwordEncoder.encode(PASSWORD))
                .debeCambiarPassword(false)
                .estado(EstadoRegistro.ACTIVO)
                .build());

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
