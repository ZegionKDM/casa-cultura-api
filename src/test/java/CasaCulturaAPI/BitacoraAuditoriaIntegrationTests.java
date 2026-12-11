package CasaCulturaAPI;

import CasaCulturaAPI.feature.alumnos.repository.AlumnoRepository;
import CasaCulturaAPI.feature.auth.repository.RolRepository;
import CasaCulturaAPI.feature.auth.repository.UsuarioRepository;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class BitacoraAuditoriaIntegrationTests {

    private static final String PASSWORD = "AuditPassword123!";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonaRepository personaRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private AlumnoRepository alumnoRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void bitacoraCapturaUsuarioResponsableEnOperacionesYRespaldaRegistrosHistoricos() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String adminUsername = "adminx_" + suffix;
        String supervisorUsername = "sup_" + suffix;
        String alumnoUsername = "alu_" + suffix;

        String adminToken = crearUsuarioYObtenerToken(adminUsername, "SUPER_ADMIN", "Laura", "Directora");
        String supervisorToken = crearUsuarioYObtenerToken(supervisorUsername, "SUPERVISOR", "Marco", "Supervisor");
        String alumnoToken = crearUsuarioYObtenerToken(alumnoUsername, "ALUMNO", "Pedro", "Alumno");

        // 0. Un ALUMNO no puede acceder a la bitácora (403)
        mockMvc.perform(get("/api/v1/bitacora")
                        .header("Authorization", "Bearer " + alumnoToken))
                .andExpect(status().isForbidden());

        // 1. SUPER_ADMIN registra un alumno -> creadoPor y evento en bitácora deben atribuirse a adminUsername
        String matricula = "BIT-" + suffix.toUpperCase();
        MvcResult createAlumnoRes = mockMvc.perform(post("/api/v1/alumnos")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombre": "Andrea",
                                  "apellidoPaterno": "Sosa",
                                  "apellidoMaterno": "Mendez",
                                  "fechaNacimiento": "2011-04-12",
                                  "telefono": "9531112233",
                                  "direccion": "Centro Tlaxiaco",
                                  "correo": "andrea.%s@sigec.local",
                                  "matricula": "%s"
                                }
                                """.formatted(suffix, matricula)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode alumnoData = objectMapper.readTree(createAlumnoRes.getResponse().getContentAsString()).path("data");
        long alumnoId = alumnoData.has("alumno") ? alumnoData.path("alumno").path("id").asLong() : alumnoData.path("id").asLong();

        Alumno alumnoEntity = alumnoRepository.findById(alumnoId).orElseThrow();
        assertEquals(adminUsername, alumnoEntity.getCreadoPor(), "JPA Auditing debe llenar creado_por con el usuario autenticado");

        // 2. SUPERVISOR actualiza alumno, crea curso/oferta/grupo/horario, inscribe alumno, cobra pago e importa CSV
        mockMvc.perform(put("/api/v1/alumnos/" + alumnoId)
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombre": "Andrea",
                                  "apellidoPaterno": "Sosa",
                                  "apellidoMaterno": "Mendez",
                                  "fechaNacimiento": "2011-04-12",
                                  "telefono": "9539990000",
                                  "direccion": "Barrio San Pedro",
                                  "correo": "andrea.%s@sigec.local",
                                  "matricula": "%s"
                                }
                                """.formatted(suffix, matricula)))
                .andExpect(status().isOk());

        Alumno alumnoActualizado = alumnoRepository.findById(alumnoId).orElseThrow();
        assertEquals(supervisorUsername, alumnoActualizado.getModificadoPor(), "JPA Auditing debe actualizar modificado_por");

        long catId = crearCategoria(supervisorToken, "Bitacora Cat " + suffix);
        long cursoId = crearCurso(supervisorToken, "Danza Bitacora " + suffix);
        long ofertaId = crearOferta(supervisorToken, cursoId);
        long grupoId = crearGrupo(supervisorToken, ofertaId, catId, "Grupo Bitacora " + suffix);

        mockMvc.perform(post("/api/v1/horarios")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "grupoId": %d,
                                  "dia": "WEDNESDAY",
                                  "horaInicio": "15:00:00",
                                  "horaFin": "17:00:00"
                                }
                                """.formatted(grupoId)))
                .andExpect(status().isCreated());

        MvcResult inscRes = mockMvc.perform(post("/api/v1/inscripciones")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "alumnoId": %d,
                                  "grupoId": %d
                                }
                                """.formatted(alumnoId, grupoId)))
                .andExpect(status().isCreated())
                .andReturn();
        long inscripcionId = objectMapper.readTree(inscRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        MvcResult pagoRes = mockMvc.perform(post("/api/v1/pagos")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "inscripcionId": %d,
                                  "tipoPago": "MENSUALIDAD",
                                  "periodo": "Abril 2026",
                                  "estado": "PENDIENTE"
                                }
                                """.formatted(inscripcionId)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode pagoNode = objectMapper.readTree(pagoRes.getResponse().getContentAsString()).path("data");
        long pagoId = pagoNode.path("id").asLong();
        String pagoReferencia = pagoNode.path("referencia").asText();

        mockMvc.perform(patch("/api/v1/pagos/" + pagoId + "/estado")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "estado": "PAGADO",
                                  "fechaPago": "2026-04-05"
                                }
                                """))
                .andExpect(status().isOk());

        // Importación masiva CSV por el supervisor
        String curpCsv = ("CURPB" + suffix + "0000000000000").substring(0, 18).toUpperCase();
        String csvContent = "nombres,apellido_paterno,apellido_materno,fecha_nacimiento,curp,correo,telefono,direccion\n"
                + "Mateo,Cruz,Rios,2012-08-10," + curpCsv + ",mateo." + suffix + "@sigec.local,9531234567,Centro\n";
        MockMultipartFile csvFile = new MockMultipartFile(
                "archivo",
                "lote_bitacora.csv",
                "text/csv",
                csvContent.getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(multipart("/api/v1/alumnos/importacion")
                        .file(csvFile)
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk());

        // 3. Insertar registro histórico SIN usuario autenticado (creado_por = null)
        SecurityContextHolder.clearContext();
        Persona personaLegacy = personaRepository.save(Persona.builder()
                .nombre("Historico")
                .apellidoPaterno("Previo")
                .apellidoMaterno("Sistema")
                .fechaNacimiento(LocalDate.of(2010, 1, 15))
                .telefono("9530000000")
                .direccion("Tlaxiaco")
                .correo("legacy." + suffix + "@sigec.local")
                .build());
        String matriculaLegacy = "LEG-" + suffix.toUpperCase();
        Alumno alumnoLegacy = alumnoRepository.save(Alumno.builder()
                .persona(personaLegacy)
                .matricula(matriculaLegacy)
                .qrCredentialHash(CredentialHash.sha256("qr-legacy-" + suffix))
                .estado(EstadoRegistro.ACTIVO)
                .build());
        assertNull(alumnoLegacy.getCreadoPor(), "Un registro previo fuera de contexto HTTP no tiene creado_por");

        // 4. Consultar GET /api/v1/bitacora como SUPER_ADMIN y verificar trazabilidad
        MvcResult bitacoraRes = mockMvc.perform(get("/api/v1/bitacora")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode eventos = objectMapper.readTree(bitacoraRes.getResponse().getContentAsString()).path("data");
        assertTrue(eventos.isArray() && eventos.size() > 0);

        boolean foundAltaAlumnoAdmin = false;
        boolean foundUpdateAlumnoSup = false;
        boolean foundGrupoSup = false;
        boolean foundHorarioSup = false;
        boolean foundInscripcionSup = false;
        boolean foundPagoLiquidadoSup = false;
        boolean foundImportMasivaSup = false;
        boolean foundLegacyFallback = false;

        for (JsonNode ev : eventos) {
            String modulo = ev.path("modulo").asText();
            String accion = ev.path("accion").asText();
            String identificador = ev.path("identificador").asText();
            String user = ev.path("usuarioUsername").asText();
            String rol = ev.path("usuarioRol").asText();
            String nombre = ev.path("usuarioNombre").asText();
            String resumen = ev.path("resumen").asText();
            boolean esSistema = ev.path("esSistema").asBoolean();

            if ("ALUMNOS".equals(modulo) && "ALTA DE ALUMNO".equals(accion) && matricula.equals(identificador)) {
                foundAltaAlumnoAdmin = true;
                assertEquals(adminUsername, user);
                assertEquals("SUPER_ADMIN", rol);
                assertFalse(esSistema);
                assertTrue(resumen.contains(adminUsername), "Resumen debe mencionar al actor: " + resumen);
            }
            if ("ALUMNOS".equals(modulo) && "ACTUALIZACIÓN DE ALUMNO".equals(accion) && matricula.equals(identificador)) {
                foundUpdateAlumnoSup = true;
                assertEquals(supervisorUsername, user);
                assertEquals("SUPERVISOR", rol);
            }
            if ("GRUPOS".equals(modulo) && ("GRP-#" + grupoId).equals(identificador)) {
                foundGrupoSup = true;
                assertEquals(supervisorUsername, user);
                assertEquals("SUPERVISOR", rol);
            }
            if ("HORARIOS".equals(modulo) && "ASIGNACIÓN DE HORARIO".equals(accion) && supervisorUsername.equals(user)) {
                foundHorarioSup = true;
            }
            if ("INSCRIPCIONES".equals(modulo) && ("FOLIO-" + inscripcionId).equals(identificador)) {
                foundInscripcionSup = true;
                assertEquals(supervisorUsername, user);
            }
            if ("PAGOS".equals(modulo) && "PAGO LIQUIDADO".equals(accion)
                    && ev.path("rawId").asLong() == pagoId
                    && pagoReferencia.equals(identificador)) {
                foundPagoLiquidadoSup = true;
                assertEquals(supervisorUsername, user);
            }
            if ("ALUMNOS".equals(modulo) && "IMPORTACIÓN MASIVA DE ALUMNOS".equals(accion) && supervisorUsername.equals(user)) {
                foundImportMasivaSup = true;
            }
            if ("ALUMNOS".equals(modulo) && matriculaLegacy.equals(identificador)) {
                foundLegacyFallback = true;
                assertTrue(esSistema);
                assertEquals("Sistema / Registro previo", nombre);
                assertEquals("SISTEMA", rol);
            }
        }

        assertTrue(foundAltaAlumnoAdmin, "Debe registrar ALTA DE ALUMNO atribuida a SUPER_ADMIN");
        assertTrue(foundUpdateAlumnoSup, "Debe registrar ACTUALIZACIÓN DE ALUMNO atribuida a SUPERVISOR");
        assertTrue(foundGrupoSup, "Debe registrar CONFIGURACIÓN DE GRUPO atribuida a SUPERVISOR");
        assertTrue(foundHorarioSup, "Debe registrar ASIGNACIÓN DE HORARIO atribuida a SUPERVISOR");
        assertTrue(foundInscripcionSup, "Debe registrar REGISTRO DE INSCRIPCIÓN atribuida a SUPERVISOR");
        assertTrue(foundPagoLiquidadoSup, "Debe registrar PAGO LIQUIDADO atribuida a SUPERVISOR");
        assertTrue(foundImportMasivaSup, "Debe registrar IMPORTACIÓN MASIVA DE ALUMNOS atribuida a SUPERVISOR");
        assertTrue(foundLegacyFallback, "Debe mostrar 'Sistema / Registro previo' para registros históricos sin actor");

        // 5. Filtrar por usuario responsable (?q=supervisorUsername) desde SUPERVISOR
        MvcResult filteredRes = mockMvc.perform(get("/api/v1/bitacora")
                        .param("q", supervisorUsername)
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode filteredEvents = objectMapper.readTree(filteredRes.getResponse().getContentAsString()).path("data");
        assertTrue(filteredEvents.size() >= 6, "Debe devolver los eventos ejecutados por el supervisor");
        for (JsonNode ev : filteredEvents) {
            String combined = (ev.path("usuarioUsername").asText("") + " " + ev.path("resumen").asText("")).toLowerCase();
            assertTrue(combined.contains(supervisorUsername.toLowerCase()), "Todos los resultados deben coincidir con el usuario buscado");
        }
    }

    private String crearUsuarioYObtenerToken(String username, String rolNombre, String nombre, String apellido) throws Exception {
        Rol rol = rolRepository.findByNombre(rolNombre)
                .orElseGet(() -> rolRepository.save(Rol.builder().nombre(rolNombre).build()));
        Persona persona = personaRepository.save(Persona.builder()
                .nombre(nombre)
                .apellidoPaterno(apellido)
                .apellidoMaterno("Test")
                .fechaNacimiento(LocalDate.of(1990, 5, 1))
                .telefono("9531002000")
                .direccion("Tlaxiaco")
                .correo(username + "@sigec.local")
                .build());
        usuarioRepository.save(Usuario.builder()
                .persona(persona)
                .rol(rol)
                .nombreUsuario(username)
                .passwordHash(passwordEncoder.encode(PASSWORD))
                .estado(EstadoRegistro.ACTIVO)
                .debeCambiarPassword(false)
                .build());

        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombreUsuario": "%s",
                                  "password": "%s"
                                }
                                """.formatted(username, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(loginRes.getResponse().getContentAsString()).path("data").path("token").asText();
    }

    private long crearCategoria(String token, String nombre) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/categorias-edad")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "nombre": "%s", "edadMinima": 6, "edadMaxima": 25 }
                                """.formatted(nombre)))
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

    private long crearOferta(String token, long cursoId) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/ofertas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "cursoId": %d,
                                  "tipo": "SEMESTRAL",
                                  "fechaInicio": "2026-01-01",
                                  "fechaFin": "2026-06-30",
                                  "cobraInscripcion": true,
                                  "costoInscripcion": 300,
                                  "costoMensualidad": 200
                                }
                                """.formatted(cursoId)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long crearGrupo(String token, long ofertaId, long catId, String nombreGrupo) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/grupos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "ofertaId": %d,
                                  "categoriaId": %d,
                                  "nombreGrupo": "%s"
                                }
                                """.formatted(ofertaId, catId, nombreGrupo)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }
}
