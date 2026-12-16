package CasaCulturaAPI;

import CasaCulturaAPI.feature.auth.repository.RolRepository;
import CasaCulturaAPI.feature.auth.repository.UsuarioRepository;
import CasaCulturaAPI.feature.bitacora.entity.BitacoraActividad;
import CasaCulturaAPI.feature.bitacora.repository.BitacoraActividadRepository;
import CasaCulturaAPI.feature.catalogo.repository.CategoriaEdadRepository;
import CasaCulturaAPI.feature.catalogo.repository.CursoRepository;
import CasaCulturaAPI.feature.catalogo.repository.GrupoRepository;
import CasaCulturaAPI.feature.catalogo.repository.OfertaCursoRepository;
import CasaCulturaAPI.feature.docentes.repository.DocenteRepository;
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
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ScheduleManagementIntegrationTests {

    private static final String PASSWORD = "SchedulePassword123!";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonaRepository personaRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private DocenteRepository docenteRepository;
    @Autowired private CursoRepository cursoRepository;
    @Autowired private OfertaCursoRepository ofertaCursoRepository;
    @Autowired private CategoriaEdadRepository categoriaEdadRepository;
    @Autowired private GrupoRepository grupoRepository;
    @Autowired private BitacoraActividadRepository bitacoraRepository;

    @Test
    void editarHorarioExistenteExcluyeSuPropioIdYRegistraEnBitacora() throws Exception {
        String supervisorToken = crearUsuarioYObtenerToken("SUPERVISOR");
        Docente docente = crearDocente("Elena", "Morales");
        OfertaCurso oferta = crearOfertaTaller("Pintura Infantil");
        Grupo grupo = crearGrupoConDocentes(oferta, "Grupo Pintura A", List.of(docente));

        // 1. Crear horario Miércoles 16:00 - 17:30
        MvcResult createRes = mockMvc.perform(post("/api/v1/horarios")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "grupoId", grupo.getId(),
                                "dia", "WEDNESDAY",
                                "horaInicio", "16:00:00",
                                "horaFin", "17:30:00"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();

        long horarioId = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // 2. Editar el mismo horario a Miércoles 16:30 - 18:00 (traslapa con su propio rango previo -> NO debe chocar consigo mismo)
        mockMvc.perform(put("/api/v1/horarios/" + horarioId)
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "grupoId", grupo.getId(),
                                "dia", "WEDNESDAY",
                                "horaInicio", "16:30:00",
                                "horaFin", "18:00:00"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(horarioId))
                .andExpect(jsonPath("$.data.dia").value("WEDNESDAY"))
                .andExpect(jsonPath("$.data.horaInicio").value("16:30:00"))
                .andExpect(jsonPath("$.data.horaFin").value("18:00:00"));

        // 3. Crear una segunda sesión el mismo día sin empalme (18:30 - 20:00) y validar que editar la primera encima sí bloquea en español
        mockMvc.perform(post("/api/v1/horarios")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "grupoId", grupo.getId(),
                                "dia", "WEDNESDAY",
                                "horaInicio", "18:30:00",
                                "horaFin", "20:00:00"
                        ))))
                .andExpect(status().isCreated());

        MvcResult selfGroupConflict = mockMvc.perform(put("/api/v1/horarios/" + horarioId)
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "grupoId", grupo.getId(),
                                "dia", "WEDNESDAY",
                                "horaInicio", "17:30:00",
                                "horaFin", "19:00:00"
                        ))))
                .andExpect(status().isBadRequest())
                .andReturn();

        String errMsg = objectMapper.readTree(selfGroupConflict.getResponse().getContentAsString())
                .path("message").asText();
        assertTrue(errMsg.contains("Miércoles"), "El mensaje de error debe mostrar el día en español: " + errMsg);
        assertFalse(errMsg.contains("WEDNESDAY"), "No debe mostrar el día en inglés: " + errMsg);

        // 4. Eliminar horario y verificar registros en bitácora
        mockMvc.perform(delete("/api/v1/horarios/" + horarioId)
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk());

        List<BitacoraActividad> logs = bitacoraRepository.findAll().stream()
                .filter(b -> "HORARIOS".equals(b.getModulo()) && Long.valueOf(horarioId).equals(b.getEntidadId()))
                .toList();
        assertTrue(logs.stream().anyMatch(b -> "CREACION".equals(b.getTipoOperacion())), "Debe auditar creación");
        assertTrue(logs.stream().anyMatch(b -> "ACTUALIZACION".equals(b.getTipoOperacion())), "Debe auditar actualización");
        assertTrue(logs.stream().anyMatch(b -> "ELIMINACION".equals(b.getTipoOperacion())), "Debe auditar eliminación");
        assertTrue(logs.stream().allMatch(b -> b.getTitulo() != null && b.getTitulo().contains("Miércoles")),
                "Los títulos en bitácora deben usar el día en español");
    }

    @Test
    void dosGruposDelMismoTallerConMismoHorarioYDocentesDistintosSePermite() throws Exception {
        String superAdminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");
        String supervisorToken = crearUsuarioYObtenerToken("SUPERVISOR");

        Docente doc1 = crearDocente("Carlos", "Reyes");
        Docente doc2 = crearDocente("Lucia", "Vega");
        Docente doc3 = crearDocente("Marco", "Sosa");

        OfertaCurso ofertaMismoTaller = crearOfertaTaller("Danza Folklórica");
        Grupo grupoA = crearGrupoConDocentes(ofertaMismoTaller, "Danza Grupo A", List.of(doc1, doc2));
        Grupo grupoB = crearGrupoConDocentes(ofertaMismoTaller, "Danza Grupo B", List.of(doc3));

        // Grupo A: Miércoles 16:00 - 17:30 (creado por Super Admin)
        mockMvc.perform(post("/api/v1/horarios")
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "grupoId", grupoA.getId(),
                                "dia", "WEDNESDAY",
                                "horaInicio", "16:00:00",
                                "horaFin", "17:30:00"
                        ))))
                .andExpect(status().isCreated());

        // Grupo B (MISMO TALLER, MISMO DÍA Y HORA, DOCENTE DISTINTO) -> Debe ser PERMITIDO (201)
        mockMvc.perform(post("/api/v1/horarios/batch")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "grupoId", grupoB.getId(),
                                "slots", List.of(Map.of(
                                        "dias", List.of("WEDNESDAY"),
                                        "horaInicio", "16:00:00",
                                        "horaFin", "17:30:00"
                                ))
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data[0].grupoId").value(grupoB.getId()))
                .andExpect(jsonPath("$.data[0].dia").value("WEDNESDAY"));
    }

    @Test
    void dosGruposConMismoDocenteEnMismoHorarioSeBloqueaConMensajeClaroEnEspanol() throws Exception {
        String superAdminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");

        Docente docenteCompartido = crearDocente("Roberto", "Castillo");
        Docente otroDocente = crearDocente("Sofia", "Luna");

        OfertaCurso oferta = crearOfertaTaller("Música Tradicional");
        Grupo grupo1 = crearGrupoConDocentes(oferta, "Música Principiantes", List.of(docenteCompartido, otroDocente));
        Grupo grupo2 = crearGrupoConDocentes(oferta, "Música Avanzados", List.of(docenteCompartido));

        // Grupo 1 tiene Miércoles 16:00 - 17:30
        mockMvc.perform(post("/api/v1/horarios")
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "grupoId", grupo1.getId(),
                                "dia", "WEDNESDAY",
                                "horaInicio", "16:00:00",
                                "horaFin", "17:30:00"
                        ))))
                .andExpect(status().isCreated());

        // Intentar programar en Grupo 2 (comparte a Roberto Castillo en grupo_docentes) Miércoles 16:30 - 18:00 -> 400
        MvcResult conflictRes = mockMvc.perform(post("/api/v1/horarios")
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "grupoId", grupo2.getId(),
                                "dia", "WEDNESDAY",
                                "horaInicio", "16:30:00",
                                "horaFin", "18:00:00"
                        ))))
                .andExpect(status().isBadRequest())
                .andReturn();

        JsonNode body = objectMapper.readTree(conflictRes.getResponse().getContentAsString());
        String message = body.path("message").asText();
        assertTrue(message.contains("Roberto Castillo"), "Debe indicar el nombre del docente en conflicto: " + message);
        assertTrue(message.contains("Miércoles"), "Debe traducir WEDNESDAY a Miércoles: " + message);
        assertTrue(message.contains("16:00") && message.contains("17:30"), "Debe mostrar el horario en conflicto: " + message);
        assertTrue(message.contains("Música Principiantes"), "Debe mencionar el grupo en conflicto: " + message);
        assertFalse(message.contains("WEDNESDAY"), "No debe contener días en inglés: " + message);

        // También verificar bloqueo al intentar editar un horario válido de Grupo 2 para moverlo al horario de conflicto
        MvcResult validG2Res = mockMvc.perform(post("/api/v1/horarios")
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "grupoId", grupo2.getId(),
                                "dia", "THURSDAY",
                                "horaInicio", "10:00:00",
                                "horaFin", "11:30:00"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long validG2Id = objectMapper.readTree(validG2Res.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        MvcResult editConflictRes = mockMvc.perform(put("/api/v1/horarios/" + validG2Id)
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "grupoId", grupo2.getId(),
                                "dia", "WEDNESDAY",
                                "horaInicio", "16:00:00",
                                "horaFin", "17:00:00"
                        ))))
                .andExpect(status().isBadRequest())
                .andReturn();

        String editConflictMsg = objectMapper.readTree(editConflictRes.getResponse().getContentAsString())
                .path("message").asText();
        assertTrue(editConflictMsg.contains("Roberto Castillo") && editConflictMsg.contains("Miércoles"),
                "La edición también debe bloquear conflicto docente en español: " + editConflictMsg);
    }

    private Docente crearDocente(String nombre, String apellido) {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        Persona p = personaRepository.save(Persona.builder()
                .nombre(nombre)
                .apellidoPaterno(apellido)
                .apellidoMaterno("")
                .correo(nombre.toLowerCase() + "." + suffix + "@example.com")
                .telefono("9531002030")
                .build());
        return docenteRepository.save(Docente.builder()
                .persona(p)
                .especialidad("Artes")
                .estado(EstadoRegistro.ACTIVO)
                .build());
    }

    private OfertaCurso crearOfertaTaller(String nombreCurso) {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        Curso curso = cursoRepository.save(Curso.builder()
                .nombre(nombreCurso + " " + suffix)
                .build());
        return ofertaCursoRepository.save(OfertaCurso.builder()
                .curso(curso)
                .tipo("SEMESTRAL")
                .fechaInicio(LocalDate.now().withDayOfMonth(1))
                .fechaFin(LocalDate.now().withDayOfMonth(1).plusMonths(5))
                .cobraInscripcion(true)
                .costoInscripcion(new BigDecimal("300.00"))
                .costoMensualidad(new BigDecimal("200.00"))
                .build());
    }

    private Grupo crearGrupoConDocentes(OfertaCurso oferta, String nombreGrupo, List<Docente> docentes) {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        CategoriaEdad cat = categoriaEdadRepository.save(CategoriaEdad.builder()
                .nombre("Cat-Hor-" + suffix)
                .build());
        Grupo g = Grupo.builder()
                .oferta(oferta)
                .categoria(cat)
                .nombreGrupo(nombreGrupo)
                .estado(EstadoRegistro.ACTIVO)
                .docentes(new LinkedHashSet<>(docentes))
                .build();
        return grupoRepository.save(g);
    }

    private String crearUsuarioYObtenerToken(String roleName) throws Exception {
        Rol rol = rolRepository.findByNombre(roleName)
                .orElseGet(() -> rolRepository.save(Rol.builder().nombre(roleName).descripcion(roleName).build()));

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String username = roleName.toLowerCase() + ".hor." + suffix;

        Persona persona = personaRepository.save(Persona.builder()
                .nombre("User")
                .apellidoPaterno(roleName)
                .apellidoMaterno("Horario")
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
