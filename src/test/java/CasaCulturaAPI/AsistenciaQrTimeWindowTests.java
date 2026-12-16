package CasaCulturaAPI;

import CasaCulturaAPI.config.TimeConfig;
import CasaCulturaAPI.feature.alumnos.repository.AlumnoRepository;
import CasaCulturaAPI.feature.asistencias.dto.request.AsistenciaQrRequest;
import CasaCulturaAPI.feature.asistencias.dto.response.AsistenciaResponse;
import CasaCulturaAPI.feature.asistencias.repository.AsistenciaRepository;
import CasaCulturaAPI.feature.asistencias.service.AsistenciaServiceImpl;
import CasaCulturaAPI.feature.auth.repository.UsuarioRepository;
import CasaCulturaAPI.feature.catalogo.repository.*;
import CasaCulturaAPI.feature.docentes.repository.AsignacionDocenteRepository;
import CasaCulturaAPI.feature.docentes.repository.DocenteRepository;
import CasaCulturaAPI.feature.inscripciones.repository.InscripcionRepository;
import CasaCulturaAPI.shared.entity.*;
import CasaCulturaAPI.shared.repository.PersonaRepository;
import CasaCulturaAPI.util.CredentialHash;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.*;
import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class AsistenciaQrTimeWindowTests {

    // Miércoles fijo con clase de 16:00 a 17:30 en zona horaria America/Mexico_City
    private static final LocalDate TEST_WEDNESDAY = LocalDate.of(2026, 4, 15);
    private static final ZoneId ZONE = TimeConfig.MEXICO_CITY_ZONE;

    @Autowired private AlumnoRepository alumnoRepository;
    @Autowired private PersonaRepository personaRepository;
    @Autowired private CursoRepository cursoRepository;
    @Autowired private OfertaCursoRepository ofertaCursoRepository;
    @Autowired private CategoriaEdadRepository categoriaEdadRepository;
    @Autowired private GrupoRepository grupoRepository;
    @Autowired private HorarioRepository horarioRepository;
    @Autowired private InscripcionRepository inscripcionRepository;
    @Autowired private AsistenciaRepository asistenciaRepository;
    @Autowired private AsignacionDocenteRepository asignacionDocenteRepository;
    @Autowired private DocenteRepository docenteRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private TransactionTemplate transactionTemplate;

    private final List<Long> createdHorarioIds = new ArrayList<>();

    @AfterEach
    void cleanupCreatedHorarios() {
        if (!createdHorarioIds.isEmpty()) {
            transactionTemplate.executeWithoutResult(status -> {
                for (Long hId : createdHorarioIds) {
                    horarioRepository.findById(hId).ifPresent(h -> {
                        asistenciaRepository.deleteAll(
                                asistenciaRepository.findAll().stream()
                                        .filter(a -> a.getHorario() != null && hId.equals(a.getHorario().getId()))
                                        .toList()
                        );
                        horarioRepository.delete(h);
                    });
                }
            });
            createdHorarioIds.clear();
        }
    }

    private AsistenciaServiceImpl serviceAt(LocalTime time) {
        Instant instant = LocalDateTime.of(TEST_WEDNESDAY, time).atZone(ZONE).toInstant();
        return new AsistenciaServiceImpl(
                alumnoRepository,
                inscripcionRepository,
                horarioRepository,
                asistenciaRepository,
                asignacionDocenteRepository,
                docenteRepository,
                usuarioRepository,
                Clock.fixed(instant, ZONE)
        );
    }

    private AsistenciaResponse registrarQrEnHora(LocalTime time, Alumno alumno) {
        return transactionTemplate.execute(status -> serviceAt(time).registrarPorQr(qrReq(alumno)));
    }

    private int generarFaltasEnHora(LocalTime time, LocalDate fecha) {
        Integer count = transactionTemplate.execute(status -> serviceAt(time).generarFaltas(fecha));
        return count != null ? count : 0;
    }

    private Alumno crearAlumnoInscritoEnClase1600(EstadoRegistro estado) {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        Persona persona = personaRepository.save(Persona.builder()
                .nombre("Alumno")
                .apellidoPaterno("Puntual")
                .apellidoMaterno(suffix)
                .correo("qr.time." + suffix + "@example.com")
                .telefono("9531002000")
                .build());

        String matricula = "ALU-QR-" + suffix.toUpperCase();
        Alumno alumno = alumnoRepository.save(Alumno.builder()
                .persona(persona)
                .matricula(matricula)
                .qrCredentialHash(CredentialHash.sha256(matricula))
                .estado(estado)
                .build());

        Curso curso = cursoRepository.save(Curso.builder()
                .nombre("Danza QR " + suffix)
                .build());
        OfertaCurso oferta = ofertaCursoRepository.save(OfertaCurso.builder()
                .curso(curso)
                .tipo("SEMESTRAL")
                .fechaInicio(LocalDate.of(2026, 1, 1))
                .fechaFin(LocalDate.of(2026, 6, 30))
                .cobraInscripcion(true)
                .costoInscripcion(new BigDecimal("300.00"))
                .costoMensualidad(new BigDecimal("200.00"))
                .build());
        CategoriaEdad categoria = categoriaEdadRepository.save(CategoriaEdad.builder()
                .nombre("Cat-QR-" + suffix)
                .build());
        Grupo grupo = grupoRepository.save(Grupo.builder()
                .oferta(oferta)
                .categoria(categoria)
                .nombreGrupo("Grupo QR " + suffix)
                .estado(EstadoRegistro.ACTIVO)
                .build());

        Horario savedHorario = horarioRepository.save(Horario.builder()
                .grupo(grupo)
                .dia(DayOfWeek.WEDNESDAY)
                .horaInicio(LocalTime.of(16, 0))
                .horaFin(LocalTime.of(17, 30))
                .build());
        createdHorarioIds.add(savedHorario.getId());

        inscripcionRepository.save(Inscripcion.builder()
                .alumno(alumno)
                .grupo(grupo)
                .fechaInscripcion(LocalDate.of(2026, 1, 15))
                .estado(EstadoInscripcion.ACTIVA)
                .build());

        return alumno;
    }

    private AsistenciaQrRequest qrReq(Alumno alumno) {
        AsistenciaQrRequest req = new AsistenciaQrRequest();
        req.setCredential(alumno.getMatricula());
        return req;
    }

    @Test
    void escenario1_15MinutosAntesDeEntrada_RegistraPresente() {
        Alumno alumno = crearAlumnoInscritoEnClase1600(EstadoRegistro.ACTIVO);
        AsistenciaResponse resp = registrarQrEnHora(LocalTime.of(15, 45), alumno);

        assertEquals(EstadoAsistencia.PRESENTE, resp.getEstado());
        assertFalse(resp.getYaRegistrado());
        assertEquals(LocalDateTime.of(TEST_WEDNESDAY, LocalTime.of(15, 45)), resp.getHoraRegistro());
        assertTrue(resp.getMensaje().contains("puntual"));
    }

    @Test
    void escenario2_HoraExactaDeEntrada_RegistraPresente() {
        Alumno alumno = crearAlumnoInscritoEnClase1600(EstadoRegistro.ACTIVO);
        AsistenciaResponse resp = registrarQrEnHora(LocalTime.of(16, 0), alumno);

        assertEquals(EstadoAsistencia.PRESENTE, resp.getEstado());
        assertFalse(resp.getYaRegistrado());
        assertEquals(LocalDateTime.of(TEST_WEDNESDAY, LocalTime.of(16, 0)), resp.getHoraRegistro());
    }

    @Test
    void escenario3_5MinutosDespuesDeEntrada_RegistraPresente() {
        Alumno alumno = crearAlumnoInscritoEnClase1600(EstadoRegistro.ACTIVO);
        AsistenciaResponse resp = registrarQrEnHora(LocalTime.of(16, 5), alumno);

        assertEquals(EstadoAsistencia.PRESENTE, resp.getEstado());
        assertFalse(resp.getYaRegistrado());
    }

    @Test
    void escenario4_15MinutosExactosDespues_RegistraPresenteYUnSegundoDespuesEsRetardo() {
        // Borde inclusivo exacto: 16:15:00 -> PRESENTE (currentTime.isAfter(16:15:00) == false)
        Alumno alumnoExacto = crearAlumnoInscritoEnClase1600(EstadoRegistro.ACTIVO);
        AsistenciaResponse respExacto = registrarQrEnHora(LocalTime.of(16, 15, 0), alumnoExacto);
        assertEquals(EstadoAsistencia.PRESENTE, respExacto.getEstado());
        assertFalse(respExacto.getYaRegistrado());

        // Borde inmediato posterior: 16:15:01 -> RETARDO
        Alumno alumnoPasado = crearAlumnoInscritoEnClase1600(EstadoRegistro.ACTIVO);
        AsistenciaResponse respPasado = registrarQrEnHora(LocalTime.of(16, 15, 1), alumnoPasado);
        assertEquals(EstadoAsistencia.RETARDO, respPasado.getEstado());
        assertFalse(respPasado.getYaRegistrado());
    }

    @Test
    void escenario5_30MinutosDespuesDeEntrada_RegistraRetardo() {
        Alumno alumno = crearAlumnoInscritoEnClase1600(EstadoRegistro.ACTIVO);
        AsistenciaResponse resp = registrarQrEnHora(LocalTime.of(16, 30), alumno);

        assertEquals(EstadoAsistencia.RETARDO, resp.getEstado());
        assertFalse(resp.getYaRegistrado());
        assertTrue(resp.getMensaje().contains("Retardo registrado"));
    }

    @Test
    void escenarioUtcJvm_2222UtcEquivalenteA1622Oaxaca_RegistraRetardoYNoFueraDeHorario() {
        TimeZone previousTz = TimeZone.getDefault();
        try {
            // Simular contenedor Docker/JVM corriendo en UTC
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));

            // Clase Miércoles 16:00 - 18:00 (hora Oaxaca / America/Mexico_City)
            String suffix = UUID.randomUUID().toString().substring(0, 6);
            Persona persona = personaRepository.save(Persona.builder()
                    .nombre("Alumno").apellidoPaterno("Oaxaca").apellidoMaterno(suffix)
                    .correo("utc." + suffix + "@example.com").telefono("9531002000").build());
            String matricula = "ALU-UTC-" + suffix.toUpperCase();
            Alumno alumno = alumnoRepository.save(Alumno.builder()
                    .persona(persona)
                    .matricula(matricula)
                    .qrCredentialHash(CredentialHash.sha256(matricula))
                    .estado(EstadoRegistro.ACTIVO)
                    .build());
            Curso curso = cursoRepository.save(Curso.builder().nombre("Taller UTC " + suffix).build());
            OfertaCurso oferta = ofertaCursoRepository.save(OfertaCurso.builder()
                    .curso(curso).tipo("SEMESTRAL")
                    .fechaInicio(LocalDate.of(2026, 1, 1)).fechaFin(LocalDate.of(2026, 6, 30))
                    .cobraInscripcion(true).costoInscripcion(new BigDecimal("300.00"))
                    .costoMensualidad(new BigDecimal("200.00")).build());
            CategoriaEdad cat = categoriaEdadRepository.save(CategoriaEdad.builder().nombre("Cat-UTC-" + suffix).build());
            Grupo grupo = grupoRepository.save(Grupo.builder()
                    .oferta(oferta).categoria(cat).nombreGrupo("Grupo UTC " + suffix)
                    .estado(EstadoRegistro.ACTIVO).build());
            Horario savedUtcHorario = horarioRepository.save(Horario.builder()
                    .grupo(grupo).dia(DayOfWeek.WEDNESDAY)
                    .horaInicio(LocalTime.of(16, 0)).horaFin(LocalTime.of(18, 0)).build());
            createdHorarioIds.add(savedUtcHorario.getId());
            inscripcionRepository.save(Inscripcion.builder()
                    .alumno(alumno).grupo(grupo).fechaInscripcion(LocalDate.of(2026, 1, 15))
                    .estado(EstadoInscripcion.ACTIVA).build());

            // 2026-04-15T22:22:50Z en UTC == Miércoles 16:22:50 en America/Mexico_City (UTC-6)
            Instant utc2222 = Instant.parse("2026-04-15T22:22:50Z");
            Clock utcClock = Clock.fixed(utc2222, ZoneOffset.UTC);

            AsistenciaServiceImpl serviceWithUtcClock = new AsistenciaServiceImpl(
                    alumnoRepository, inscripcionRepository, horarioRepository, asistenciaRepository,
                    asignacionDocenteRepository, docenteRepository, usuarioRepository, utcClock
            );

            AsistenciaResponse resp = transactionTemplate.execute(
                    status -> serviceWithUtcClock.registrarPorQr(qrReq(alumno)));

            assertNotNull(resp);
            assertEquals(EstadoAsistencia.RETARDO, resp.getEstado(),
                    "A las 22:22 UTC (= 16:22 Oaxaca) en clase 16:00-18:00 debe registrarse RETARDO, nunca rechazarse por fuera de horario");
            assertEquals(LocalDate.of(2026, 4, 15), resp.getFecha());
            assertEquals(LocalDateTime.of(2026, 4, 15, 16, 22, 50), resp.getHoraRegistro());
            assertFalse(resp.getYaRegistrado());
        } finally {
            TimeZone.setDefault(previousTz);
        }
    }

    @Test
    void escenarioAdicional_AlumnoInactivoBloqueadoEnTodosLosHorariosSinGuardarEnBD() {
        Alumno alumnoInactivo = crearAlumnoInscritoEnClase1600(EstadoRegistro.INACTIVO);
        List<LocalTime> horarios = List.of(
                LocalTime.of(15, 45),
                LocalTime.of(16, 0),
                LocalTime.of(16, 5),
                LocalTime.of(16, 15),
                LocalTime.of(16, 30)
        );

        for (LocalTime hora : horarios) {
            IllegalArgumentException ex = assertThrows(
                    IllegalArgumentException.class,
                    () -> registrarQrEnHora(hora, alumnoInactivo),
                    "Debe bloquear alumno INACTIVO a las " + hora
            );
            assertTrue(ex.getMessage().contains("Asistencia bloqueada"), ex.getMessage());
            assertTrue(ex.getMessage().contains("INACTIVO"), ex.getMessage());
        }

        assertTrue(
                asistenciaRepository.findByInscripcionAlumnoIdOrderByFechaDescHoraRegistroDesc(alumnoInactivo.getId()).isEmpty(),
                "No debe guardarse ninguna asistencia en BD para un alumno INACTIVO"
        );
    }

    @Test
    void escenarioExtra_FueraDeVentanaDuplicadoYFaltaAutomaticaTrasHoraFin() {
        Alumno alumno = crearAlumnoInscritoEnClase1600(EstadoRegistro.ACTIVO);

        // 31 min antes (15:29) -> rechazado "Fuera de horario"
        IllegalArgumentException antes = assertThrows(
                IllegalArgumentException.class,
                () -> registrarQrEnHora(LocalTime.of(15, 29), alumno)
        );
        assertTrue(antes.getMessage().contains("Fuera de horario"));

        // 1 min después de horaFin (17:31) -> rechazado "Fuera de horario"
        IllegalArgumentException despues = assertThrows(
                IllegalArgumentException.class,
                () -> registrarQrEnHora(LocalTime.of(17, 31), alumno)
        );
        assertTrue(despues.getMessage().contains("Fuera de horario"));

        // Primer escaneo válido (16:00) y segundo escaneo duplicado (16:10) -> idempotente con yaRegistrado=true
        AsistenciaResponse first = registrarQrEnHora(LocalTime.of(16, 0), alumno);
        assertFalse(first.getYaRegistrado());
        assertEquals(EstadoAsistencia.PRESENTE, first.getEstado());

        AsistenciaResponse duplicate = registrarQrEnHora(LocalTime.of(16, 10), alumno);
        assertTrue(duplicate.getYaRegistrado());
        assertEquals(first.getId(), duplicate.getId());
        assertEquals(1, asistenciaRepository.findByInscripcionAlumnoIdOrderByFechaDescHoraRegistroDesc(alumno.getId()).size());

        // Alumno ausente al terminar la clase (17:35) -> generarFaltas asigna FALTA automáticamente
        Alumno alumnoAusente = crearAlumnoInscritoEnClase1600(EstadoRegistro.ACTIVO);
        int faltas = generarFaltasEnHora(LocalTime.of(17, 35), TEST_WEDNESDAY);
        assertTrue(faltas >= 1);
        List<Asistencia> registrosAusente = asistenciaRepository
                .findByInscripcionAlumnoIdOrderByFechaDescHoraRegistroDesc(alumnoAusente.getId());
        assertEquals(1, registrosAusente.size());
        assertEquals(EstadoAsistencia.FALTA, registrosAusente.get(0).getEstado());
    }
}
