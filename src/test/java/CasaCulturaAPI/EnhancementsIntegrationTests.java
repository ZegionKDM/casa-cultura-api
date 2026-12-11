package CasaCulturaAPI;

import CasaCulturaAPI.feature.alumnos.util.SpreadsheetUtils;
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

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class EnhancementsIntegrationTests {

    private static final String PASSWORD = "TestPassword123!";

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonaRepository personaRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void grupoSoportaTresOMasDocentesYDetalleCompletoParaAdminYSupervisor() throws Exception {
        String adminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");
        String supervisorToken = crearUsuarioYObtenerToken("SUPERVISOR");
        String suffix = String.valueOf(System.nanoTime());

        // 1. Crear 3 docentes distintos
        long doc1 = crearDocente(adminToken, "Elena", "Mendez", "DOC-M1-" + suffix, "elena." + suffix + "@sigec.local");
        long doc2 = crearDocente(adminToken, "Carlos", "Rojas", "DOC-M2-" + suffix, "carlos." + suffix + "@sigec.local");
        long doc3 = crearDocente(adminToken, "Sofia", "Vega", "DOC-M3-" + suffix, "sofia." + suffix + "@sigec.local");

        // 2. Crear categoría, curso y oferta
        long catId = crearCategoria(adminToken, "Juvenil " + suffix, 12, 17);
        long cursoId = crearCurso(adminToken, "Orquesta Sinfónica " + suffix);
        long ofertaId = crearOferta(adminToken, cursoId, "SEMESTRAL 2026-A");

        // 3. Crear grupo asignando inicialmente 2 docentes
        MvcResult createGroupRes = mockMvc.perform(post("/api/v1/grupos")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "ofertaId": %d,
                                  "categoriaId": %d,
                                  "nombreGrupo": "Grupo Ensamble %s",
                                  "docenteIds": [%d, %d]
                                }
                                """.formatted(ofertaId, catId, suffix, doc1, doc2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.docenteIds", hasSize(2)))
                .andExpect(jsonPath("$.data.docentes", hasSize(2)))
                .andReturn();

        long grupoId = objectMapper.readTree(createGroupRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        // 4. Supervisor agrega un 3er docente al mismo grupo (sin reemplazar a los 2 anteriores)
        mockMvc.perform(post("/api/v1/asignaciones-docentes")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "docenteId": %d,
                                  "grupoId": %d,
                                  "fechaInicio": "2026-02-01"
                                }
                                """.formatted(doc3, grupoId)))
                .andExpect(status().isCreated());

        // 5. Intentar asignar de nuevo al mismo docente #3 debe ser rechazado (sin duplicados)
        mockMvc.perform(post("/api/v1/asignaciones-docentes")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "docenteId": %d,
                                  "grupoId": %d,
                                  "fechaInicio": "2026-02-01"
                                }
                                """.formatted(doc3, grupoId)))
                .andExpect(status().isBadRequest());

        // 6. Agregar horario e inscribir un alumno
        mockMvc.perform(post("/api/v1/horarios")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "grupoId": %d,
                                  "dia": "TUESDAY",
                                  "horaInicio": "16:00:00",
                                  "horaFin": "18:00:00"
                                }
                                """.formatted(grupoId)))
                .andExpect(status().isCreated());

        long alumnoId = crearAlumno(supervisorToken, "Diego", "Salazar", "ALU-DET-" + suffix, "diego." + suffix + "@sigec.local");
        mockMvc.perform(post("/api/v1/inscripciones")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "alumnoId": %d,
                                  "grupoId": %d
                                }
                                """.formatted(alumnoId, grupoId)))
                .andExpect(status().isCreated());

        // 7. Consultar GET /api/v1/grupos/{id}/detalle como SUPER_ADMIN y como SUPERVISOR
        for (String token : List.of(adminToken, supervisorToken)) {
            mockMvc.perform(get("/api/v1/grupos/" + grupoId + "/detalle")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.id").value(grupoId))
                    .andExpect(jsonPath("$.data.nombreGrupo").value("Grupo Ensamble " + suffix))
                    .andExpect(jsonPath("$.data.tallerNombre").value("Orquesta Sinfónica " + suffix))
                    .andExpect(jsonPath("$.data.docentes", hasSize(3)))
                    .andExpect(jsonPath("$.data.horarios", hasSize(1)))
                    .andExpect(jsonPath("$.data.alumnos", hasSize(1)))
                    .andExpect(jsonPath("$.data.alumnos[0].matricula").value("ALU-DET-" + suffix))
                    .andExpect(jsonPath("$.data.alumnos[0].estado").value("ACTIVA"));
        }

        // 8. Quitar un docente y sincronizar lista con PUT /grupo/{grupoId}/docentes
        mockMvc.perform(delete("/api/v1/asignaciones-docentes/grupo/" + grupoId + "/docente/" + doc2)
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/grupos/" + grupoId + "/detalle")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.docentes", hasSize(2)));

        mockMvc.perform(put("/api/v1/asignaciones-docentes/grupo/" + grupoId + "/docentes")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "docenteIds": [%d, %d, %d],
                                  "fechaInicio": "2026-02-01"
                                }
                                """.formatted(doc1, doc2, doc3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(3)));
    }

    @Test
    void importacionMasivaCsvYXlsxGeneraMatriculasYReportaErroresSinAbortarLote() throws Exception {
        String adminToken = crearUsuarioYObtenerToken("SUPER_ADMIN");
        String supervisorToken = crearUsuarioYObtenerToken("SUPERVISOR");
        String suffix = String.valueOf(System.nanoTime() % 1_000_000L);

        // 1. Descargar plantillas .csv y .xlsx (Super Admin y Supervisor)
        MvcResult csvTemplate = mockMvc.perform(get("/api/v1/alumnos/importacion/plantilla?formato=csv")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        String csvHeaderText = csvTemplate.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(csvHeaderText.contains("nombres,apellido_paterno,apellido_materno,fecha_nacimiento,curp,correo,telefono,direccion"));

        MvcResult xlsxTemplate = mockMvc.perform(get("/api/v1/alumnos/importacion/plantilla?formato=xlsx")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andReturn();
        byte[] xlsxBytes = xlsxTemplate.getResponse().getContentAsByteArray();
        assertTrue(xlsxBytes.length > 100);
        // PK zip signature for valid .xlsx
        assertEquals('P', (char) xlsxBytes[0]);
        assertEquals('K', (char) xlsxBytes[1]);

        // 2. Importar CSV con 2 filas válidas, 1 correo duplicado, 1 CURP duplicada y 1 fila sin apellido_paterno
        String curp1 = ("CURPA" + suffix + "0000000000000").substring(0, 18).toUpperCase();
        String curp2 = ("CURPB" + suffix + "0000000000000").substring(0, 18).toUpperCase();
        String correo1 = "ana.imp." + suffix + "@sigec.local";
        String correo2 = "luis.imp." + suffix + "@sigec.local";

        String csvContent = String.join("\n",
                "nombres,apellido_paterno,apellido_materno,fecha_nacimiento,curp,correo,telefono,direccion",
                "Ana Maria,Lopez,Perez,2012-05-14," + curp1 + "," + correo1 + ",9531234567,Calle Reforma 10",
                "Luis,Martinez,Gomez,2010-08-20," + curp2 + "," + correo2 + ",9537654321,Av Hidalgo 25",
                "DuplicadoCorreo,Ruiz,Cruz,2011-01-10,," + correo1 + ",9531112222,Centro 1",
                "DuplicadoCurp,Diaz,Mora,2011-03-11," + curp1 + ",otro." + suffix + "@sigec.local,9533334444,Centro 2",
                "SinApellido,,Perez,2013-02-02,,sinap." + suffix + "@sigec.local,9535556666,Centro 3"
        );

        MockMultipartFile csvFile = new MockMultipartFile(
                "archivo",
                "alumnos_lote.csv",
                "text/csv",
                csvContent.getBytes(StandardCharsets.UTF_8)
        );

        MvcResult csvImportResult = mockMvc.perform(multipart("/api/v1/alumnos/importacion")
                        .file(csvFile)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalFilas").value(5))
                .andExpect(jsonPath("$.data.importados").value(2))
                .andExpect(jsonPath("$.data.erroresCount").value(3))
                .andExpect(jsonPath("$.data.alumnosCreados", hasSize(2)))
                .andExpect(jsonPath("$.data.errores", hasSize(3)))
                .andReturn();

        JsonNode csvImportJson = objectMapper.readTree(csvImportResult.getResponse().getContentAsString()).path("data");
        String generatedMat1 = csvImportJson.path("alumnosCreados").get(0).path("matricula").asText();
        String generatedMat2 = csvImportJson.path("alumnosCreados").get(1).path("matricula").asText();
        assertTrue(generatedMat1.matches("ALU-\\d{4}-\\d{4}"), "Matrícula generada inválida: " + generatedMat1);
        assertTrue(generatedMat2.matches("ALU-\\d{4}-\\d{4}"), "Matrícula generada inválida: " + generatedMat2);
        assertNotEquals(generatedMat1, generatedMat2);
        assertEquals("ACTIVO", csvImportJson.path("alumnosCreados").get(0).path("estado").asText());

        // 3. Importar .xlsx real (creado con SpreadsheetUtils) como SUPERVISOR con 1 válido y 1 duplicado contra BD
        String curp3 = ("CURPC" + suffix + "0000000000000").substring(0, 18).toUpperCase();
        String correo3 = "valeria.xlsx." + suffix + "@sigec.local";
        byte[] customXlsx = SpreadsheetUtils.buildXlsx(List.of(
                List.of("nombres", "apellido_paterno", "apellido_materno", "fecha_nacimiento", "curp", "correo", "telefono", "direccion"),
                List.of("Valeria", "Castro", "Leon", "2009-11-30", curp3, correo3, "9539998888", "Col. Centro"),
                List.of("Repetida", "Lopez", "Perez", "2012-05-14", curp1, "nuevo." + suffix + "@sigec.local", "9530001111", "Centro")
        ));

        MockMultipartFile xlsxFile = new MockMultipartFile(
                "archivo",
                "alumnos_lote.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                customXlsx
        );

        mockMvc.perform(multipart("/api/v1/alumnos/importacion")
                        .file(xlsxFile)
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalFilas").value(2))
                .andExpect(jsonPath("$.data.importados").value(1))
                .andExpect(jsonPath("$.data.erroresCount").value(1))
                .andExpect(jsonPath("$.data.alumnosCreados[0].estado").value("ACTIVO"))
                .andExpect(jsonPath("$.data.alumnosCreados[0].curp").value(curp3));

        // Verificar que los alumnos importados persisten en GET /api/v1/alumnos
        mockMvc.perform(get("/api/v1/alumnos")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()", greaterThanOrEqualTo(3)));
    }

    private long crearDocente(String token, String nombre, String apellido, String codigo, String correo) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/docentes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombre": "%s",
                                  "apellidoPaterno": "%s",
                                  "apellidoMaterno": "Test",
                                  "fechaNacimiento": "1985-05-10",
                                  "telefono": "9531002000",
                                  "direccion": "Tlaxiaco Centro",
                                  "correo": "%s",
                                  "codigoEmpleado": "%s",
                                  "especialidad": "Música"
                                }
                                """.formatted(nombre, apellido, correo, codigo)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long crearAlumno(String token, String nombre, String apellido, String matricula, String correo) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/alumnos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombre": "%s",
                                  "apellidoPaterno": "%s",
                                  "apellidoMaterno": "Test",
                                  "fechaNacimiento": "2012-06-15",
                                  "telefono": "9532223333",
                                  "direccion": "Calle Principal 1",
                                  "correo": "%s",
                                  "matricula": "%s"
                                }
                                """.formatted(nombre, apellido, correo, matricula)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode dataNode = objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
        return dataNode.has("alumno") ? dataNode.path("alumno").path("id").asLong() : dataNode.path("id").asLong();
    }

    private long crearCategoria(String token, String nombre, int min, int max) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/categorias-edad")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombre": "%s",
                                  "edadMinima": %d,
                                  "edadMaxima": %d
                                }
                                """.formatted(nombre, min, max)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long crearCurso(String token, String nombre) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/cursos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "nombre": "%s" }
                                """.formatted(nombre)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long crearOferta(String token, long cursoId, String tipo) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/ofertas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "cursoId": %d,
                                  "tipo": "%s",
                                  "fechaInicio": "2026-02-01",
                                  "fechaFin": "2026-07-01"
                                }
                                """.formatted(cursoId, tipo)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private String crearUsuarioYObtenerToken(String rolNombre) throws Exception {
        Rol rol = rolRepository.findByNombre(rolNombre)
                .orElseGet(() -> rolRepository.save(Rol.builder().nombre(rolNombre).build()));

        String unique = rolNombre.toLowerCase() + "_" + System.nanoTime();
        Persona persona = personaRepository.save(Persona.builder()
                .nombre("Test")
                .apellidoPaterno(rolNombre)
                .apellidoMaterno("Enhancements")
                .fechaNacimiento(LocalDate.of(1990, 1, 1))
                .correo(unique + "@sigec.local")
                .telefono("9530000000")
                .direccion("Tlaxiaco")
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
                        .content("""
                                {
                                  "nombreUsuario": "%s",
                                  "password": "%s"
                                }
                                """.formatted(unique, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        return json.path("data").path("token").asText();
    }
}
