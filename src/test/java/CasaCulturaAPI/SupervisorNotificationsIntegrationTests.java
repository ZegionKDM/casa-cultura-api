package CasaCulturaAPI;

import CasaCulturaAPI.feature.alumnos.repository.AlumnoRepository;
import CasaCulturaAPI.feature.auth.repository.RolRepository;
import CasaCulturaAPI.feature.auth.repository.UsuarioRepository;
import CasaCulturaAPI.feature.catalogo.repository.CategoriaEdadRepository;
import CasaCulturaAPI.feature.catalogo.repository.CursoRepository;
import CasaCulturaAPI.feature.catalogo.repository.GrupoRepository;
import CasaCulturaAPI.feature.catalogo.repository.OfertaCursoRepository;
import CasaCulturaAPI.feature.docentes.repository.DocenteRepository;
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
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SupervisorNotificationsIntegrationTests {

    private static final String PASSWORD = "NotifPassword123!";
    private static final Set<String> SUPERVISOR_ALLOWED_TYPES = Set.of(
            "PAGO_RETRASADO",
            "PAGO_PROXIMO_VENCER",
            "PAGO_FALTANTE",
            "PAGO_INSCRIPCION_PENDIENTE",
            "ALUMNO_SIN_USUARIO"
    );

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonaRepository personaRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private AlumnoRepository alumnoRepository;
    @Autowired private DocenteRepository docenteRepository;
    @Autowired private CursoRepository cursoRepository;
    @Autowired private CategoriaEdadRepository categoriaEdadRepository;
    @Autowired private OfertaCursoRepository ofertaCursoRepository;
    @Autowired private GrupoRepository grupoRepository;
    @Autowired private InscripcionRepository inscripcionRepository;

    @Test
    void supervisorSoloRecibeNotificacionesDePagosYAlumnosSinUsuarioMientrasSuperAdminVeTodo() throws Exception {
        String supervisorToken = crearUsuarioYObtenerToken("SUPERVISOR");
        String superAdminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");

        Docente docenteSinUsuario = crearDocenteSinUsuario();
        Alumno alumnoSinUsuario = crearAlumnoSinUsuario("supnotif");
        Inscripcion inscConCobro = crearInscripcion(alumnoSinUsuario, true, LocalDate.now());
        Inscripcion inscSinCobro = crearInscripcion(crearAlumnoSinUsuario("sincobro"), false, LocalDate.now());

        // 1. SUPERVISOR -> 200 OK y estrictamente filtrado a Pagos + Alumnos sin usuario
        MvcResult supRes = mockMvc.perform(get("/api/v1/notificaciones")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode supNotifs = objectMapper.readTree(supRes.getResponse().getContentAsString()).path("data");
        assertTrue(supNotifs.isArray());

        boolean encontroAlumnoSinUsuario = false;
        boolean encontroPagoInscConCobro = false;

        for (JsonNode n : supNotifs) {
            String tipo = n.path("tipo").asText();
            String ruta = n.path("ruta").asText();
            String id = n.path("id").asText();

            assertTrue(SUPERVISOR_ALLOWED_TYPES.contains(tipo),
                    "Supervisor no debe recibir notificaciones de tipo: " + tipo);
            assertNotEquals("DOCENTE_SIN_USUARIO", tipo);
            assertNotEquals("MENSUAL_MONETIZACION", tipo);
            assertTrue(ruta.startsWith("/supervisor?tab="),
                    "La ruta para Supervisor debe pertenecer a su portal, se obtuvo: " + ruta);
            assertFalse(ruta.startsWith("/admin"),
                    "Supervisor nunca debe recibir rutas /admin/*");

            if (("alumno-sin-usuario-" + alumnoSinUsuario.getId()).equals(id)) {
                encontroAlumnoSinUsuario = true;
                assertEquals("/supervisor?tab=alumnos", ruta);
            }
            if (("inscripcion-pendiente-" + inscConCobro.getId()).equals(id)) {
                encontroPagoInscConCobro = true;
                assertEquals("/supervisor?tab=pagos", ruta);
            }
            if (n.path("metadata").path("inscripcionId").asLong(-1) == inscSinCobro.getId()) {
                assertFalse(id.startsWith("inscripcion-"),
                        "No debe generar alerta de inscripción si cobraInscripcion=false");
            }
        }

        assertTrue(encontroAlumnoSinUsuario, "Supervisor debe ver alumnos activos sin cuenta de usuario");
        assertTrue(encontroPagoInscConCobro, "Supervisor debe ver pago pendiente de inscripción cuando cobraInscripcion=true");

        // 2. SUPER_ADMIN -> conserva vista completa (incluye DOCENTE_SIN_USUARIO y MENSUAL_MONETIZACION)
        MvcResult adminRes = mockMvc.perform(get("/api/v1/notificaciones")
                        .header("Authorization", "Bearer " + superAdminToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode adminNotifs = objectMapper.readTree(adminRes.getResponse().getContentAsString()).path("data");
        boolean encontroDocente = false;
        boolean encontroMonetizacion = false;
        for (JsonNode n : adminNotifs) {
            if (("docente-sin-usuario-" + docenteSinUsuario.getId()).equals(n.path("id").asText())) {
                encontroDocente = true;
            }
            if ("MENSUAL_MONETIZACION".equals(n.path("tipo").asText())) {
                encontroMonetizacion = true;
            }
        }

        assertTrue(encontroDocente, "Super Admin debe seguir viendo DOCENTE_SIN_USUARIO");
        assertTrue(encontroMonetizacion, "Super Admin debe seguir viendo MENSUAL_MONETIZACION");
    }

    @Test
    void supervisorNoPuedeLiberarNotificacionesExclusivasDeSuperAdmin() throws Exception {
        String supervisorToken = crearUsuarioYObtenerToken("SUPERVISOR");
        String superAdminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");
        Docente docenteSinUsuario = crearDocenteSinUsuario();

        mockMvc.perform(post("/api/v1/notificaciones/docente-sin-usuario-" + docenteSinUsuario.getId() + "/liberar")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/notificaciones/mensual-monetizacion-2026-04/liberar")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isForbidden());

        // Liberar todas como Supervisor NO debe tocar notificaciones exclusivas de Super Admin
        mockMvc.perform(post("/api/v1/notificaciones/liberar-todas")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk());

        MvcResult adminRes = mockMvc.perform(get("/api/v1/notificaciones")
                        .header("Authorization", "Bearer " + superAdminToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode adminNotifs = objectMapper.readTree(adminRes.getResponse().getContentAsString()).path("data");
        boolean docenteSigueVisible = false;
        for (JsonNode n : adminNotifs) {
            if (("docente-sin-usuario-" + docenteSinUsuario.getId()).equals(n.path("id").asText())) {
                docenteSigueVisible = true;
                break;
            }
        }
        assertTrue(docenteSigueVisible, "Liberar todas como Supervisor no debe ocultar DOCENTE_SIN_USUARIO a Super Admin");
    }

    @Test
    void crearUsuarioAlumnoYPagarInscripcionEliminanAutomaticamenteLasNotificacionesDelSupervisor() throws Exception {
        String supervisorToken = crearUsuarioYObtenerToken("SUPERVISOR");
        Alumno alumno = crearAlumnoSinUsuario("resolve");
        Inscripcion inscripcion = crearInscripcion(alumno, true, LocalDate.now());

        String claveAlumno = "alumno-sin-usuario-" + alumno.getId();
        String claveInscripcion = "inscripcion-pendiente-" + inscripcion.getId();

        // Verificar que ambas alertas aparecen inicialmente
        List<String> iniciales = obtenerClavesNotificaciones(supervisorToken);
        assertTrue(iniciales.contains(claveAlumno), "Debe aparecer la alerta de alumno sin usuario");
        assertTrue(iniciales.contains(claveInscripcion), "Debe aparecer la alerta de inscripción pendiente");

        // 1. Crear cuenta de usuario para el alumno -> debe desaparecer alumno-sin-usuario-{id}
        Map<String, Object> userPayload = Map.of(
                "nombreUsuario", "usr." + alumno.getMatricula().toLowerCase(),
                "password", "AlumnoPass123!"
        );
        mockMvc.perform(post("/api/v1/alumnos/" + alumno.getId() + "/usuario")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(userPayload)))
                .andExpect(status().isCreated());

        List<String> trasCrearUsuario = obtenerClavesNotificaciones(supervisorToken);
        assertFalse(trasCrearUsuario.contains(claveAlumno),
                "Al crear cuenta de usuario al alumno, su alerta debe desaparecer automáticamente");
        assertTrue(trasCrearUsuario.contains(claveInscripcion),
                "La alerta de inscripción pendiente debe continuar hasta registrarse el pago");

        // 2. Registrar pago de inscripción -> debe desaparecer inscripcion-pendiente-{id}
        Map<String, Object> pagoPayload = new HashMap<>();
        pagoPayload.put("inscripcionId", inscripcion.getId());
        pagoPayload.put("tipoPago", "INSCRIPCION");
        pagoPayload.put("periodo", "Inscripción Ciclo");
        pagoPayload.put("estado", "PAGADO");

        mockMvc.perform(post("/api/v1/pagos")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pagoPayload)))
                .andExpect(status().isCreated());

        List<String> trasPagar = obtenerClavesNotificaciones(supervisorToken);
        assertFalse(trasPagar.contains(claveInscripcion),
                "Al liquidar el pago de inscripción, la alerta debe desaparecer automáticamente");
    }

    private List<String> obtenerClavesNotificaciones(String token) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/notificaciones")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode data = objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
        List<String> ids = new ArrayList<>();
        for (JsonNode n : data) {
            ids.add(n.path("id").asText());
        }
        return ids;
    }

    private Docente crearDocenteSinUsuario() {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        Persona persona = personaRepository.save(Persona.builder()
                .nombre("Docente")
                .apellidoPaterno("Notif")
                .apellidoMaterno(suffix)
                .correo("doc.notif." + suffix + "@example.com")
                .telefono("9531112233")
                .build());
        return docenteRepository.save(Docente.builder()
                .persona(persona)
                .especialidad("Música")
                .estado(EstadoRegistro.ACTIVO)
                .build());
    }

    private Alumno crearAlumnoSinUsuario(String tag) {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        Persona persona = personaRepository.save(Persona.builder()
                .nombre("Alumno")
                .apellidoPaterno("Notif")
                .apellidoMaterno(suffix)
                .correo(tag + "." + suffix + "@example.com")
                .telefono("9530001122")
                .build());
        return alumnoRepository.save(Alumno.builder()
                .persona(persona)
                .matricula("ALU-NTF-" + suffix)
                .qrCredentialHash(CredentialHash.sha256(UUID.randomUUID().toString()))
                .estado(EstadoRegistro.ACTIVO)
                .build());
    }

    private Inscripcion crearInscripcion(Alumno alumno, boolean cobraInscripcion, LocalDate fechaInscripcion) {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        Curso curso = cursoRepository.save(Curso.builder()
                .nombre("Taller Notif " + suffix)
                .build());
        OfertaCurso oferta = ofertaCursoRepository.save(OfertaCurso.builder()
                .curso(curso)
                .tipo("SEMESTRAL")
                .fechaInicio(LocalDate.now().withDayOfMonth(1))
                .fechaFin(LocalDate.now().withDayOfMonth(1).plusMonths(5))
                .cobraInscripcion(cobraInscripcion)
                .costoInscripcion(cobraInscripcion ? new java.math.BigDecimal("300.00") : java.math.BigDecimal.ZERO)
                .costoMensualidad(new java.math.BigDecimal("200.00"))
                .build());
        CategoriaEdad cat = categoriaEdadRepository.save(CategoriaEdad.builder()
                .nombre("Cat-Ntf-" + suffix)
                .build());
        Grupo grupo = grupoRepository.save(Grupo.builder()
                .oferta(oferta)
                .categoria(cat)
                .nombreGrupo("Grupo Ntf " + suffix)
                .build());
        return inscripcionRepository.save(Inscripcion.builder()
                .alumno(alumno)
                .grupo(grupo)
                .fechaInscripcion(fechaInscripcion)
                .estado(EstadoInscripcion.ACTIVA)
                .build());
    }

    private String crearUsuarioYObtenerToken(String roleName) throws Exception {
        Rol rol = rolRepository.findByNombre(roleName)
                .orElseGet(() -> rolRepository.save(Rol.builder().nombre(roleName).descripcion(roleName).build()));

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String username = roleName.toLowerCase() + ".ntf." + suffix;

        Persona persona = personaRepository.save(Persona.builder()
                .nombre("User")
                .apellidoPaterno(roleName)
                .apellidoMaterno("Notif")
                .correo(username + "@example.com")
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
