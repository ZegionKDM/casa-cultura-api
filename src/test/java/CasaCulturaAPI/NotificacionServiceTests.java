package CasaCulturaAPI;

import CasaCulturaAPI.feature.alumnos.repository.AlumnoRepository;
import CasaCulturaAPI.feature.catalogo.repository.CategoriaEdadRepository;
import CasaCulturaAPI.feature.catalogo.repository.CursoRepository;
import CasaCulturaAPI.feature.catalogo.repository.GrupoRepository;
import CasaCulturaAPI.feature.catalogo.repository.OfertaCursoRepository;
import CasaCulturaAPI.feature.docentes.repository.DocenteRepository;
import CasaCulturaAPI.feature.inscripciones.repository.InscripcionRepository;
import CasaCulturaAPI.feature.notificaciones.dto.NotificacionDto;
import CasaCulturaAPI.feature.notificaciones.repository.NotificacionLiberadaRepository;
import CasaCulturaAPI.feature.notificaciones.service.NotificacionService;
import CasaCulturaAPI.feature.pagos.repository.PagoRepository;
import CasaCulturaAPI.shared.entity.*;
import CasaCulturaAPI.shared.repository.PersonaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class NotificacionServiceTests {

    @Autowired
    private NotificacionService notificacionService;

    @Autowired
    private NotificacionLiberadaRepository notificacionLiberadaRepository;

    @Autowired
    private PagoRepository pagoRepository;

    @Autowired
    private AlumnoRepository alumnoRepository;

    @Autowired
    private DocenteRepository docenteRepository;

    @Autowired
    private PersonaRepository personaRepository;

    @Autowired
    private InscripcionRepository inscripcionRepository;

    @Autowired
    private GrupoRepository grupoRepository;

    @Autowired
    private CursoRepository cursoRepository;

    @Autowired
    private CategoriaEdadRepository categoriaRepository;

    @Autowired
    private OfertaCursoRepository ofertaRepository;

    @BeforeEach
    void setUp() {
        notificacionLiberadaRepository.deleteAll();
    }

    private Grupo createGroup(String name) {
        Curso curso = cursoRepository.save(Curso.builder().nombre(name + "-CURSO").build());
        CategoriaEdad categoria = categoriaRepository.save(CategoriaEdad.builder().nombre(name + "-CAT").build());
        OfertaCurso oferta = ofertaRepository.save(OfertaCurso.builder()
                .curso(curso)
                .tipo("Regular")
                .fechaInicio(LocalDate.now())
                .fechaFin(LocalDate.now().plusMonths(3))
                .build());
        return grupoRepository.save(Grupo.builder()
                .oferta(oferta)
                .categoria(categoria)
                .nombreGrupo(name)
                .build());
    }

    @Test
    void testNotificacionMensualGeneradaPorDefecto() {
        List<NotificacionDto> notificaciones = notificacionService.obtenerNotificacionesActivas();
        assertNotNull(notificaciones);

        boolean tieneMensual = notificaciones.stream()
                .anyMatch(n -> "MENSUAL_MONETIZACION".equals(n.getTipo()) && n.getId().startsWith("mensual-monetizacion-"));
        assertTrue(tieneMensual, "Debe existir una notificación mensual de monetización, reportes y gráficas");
    }

    @Test
    void testNotificacionAlumnoSinUsuarioGenerada() {
        Persona persona = personaRepository.save(Persona.builder()
                .nombre("Alumno")
                .apellidoPaterno("SinCuenta")
                .correo("alumno.sincuenta@tlaxiaco.gob.mx")
                .direccion("Calle Central 10")
                .telefono("9531112233")
                .fechaNacimiento(LocalDate.of(2004, 5, 10))
                .build());

        String matricula = "ALU-NOTIF-" + System.nanoTime();
        Alumno alumno = alumnoRepository.save(Alumno.builder()
                .persona(persona)
                .matricula(matricula)
                .qrCredentialHash("hash-" + System.nanoTime())
                .estado(EstadoRegistro.ACTIVO)
                .build());

        List<NotificacionDto> notificaciones = notificacionService.obtenerNotificacionesActivas();
        String expectedKey = "alumno-sin-usuario-" + alumno.getId();

        NotificacionDto encontrada = notificaciones.stream()
                .filter(n -> expectedKey.equals(n.getId()))
                .findFirst()
                .orElse(null);

        assertNotNull(encontrada, "Debe existir una notificación para el alumno sin usuario");
        assertEquals("ALUMNO_SIN_USUARIO", encontrada.getTipo());
        assertEquals("warning", encontrada.getSeveridad());
        assertEquals("/admin/usuarios", encontrada.getRuta());
        assertTrue(encontrada.getDetalle().contains(matricula));
    }

    @Test
    void testNotificacionDocenteSinUsuarioGenerada() {
        Persona persona = personaRepository.save(Persona.builder()
                .nombre("Maestro")
                .apellidoPaterno("SinCuenta")
                .correo("maestro.sincuenta@tlaxiaco.gob.mx")
                .direccion("Calle Las Flores 45")
                .telefono("9537778899")
                .fechaNacimiento(LocalDate.of(1985, 3, 20))
                .build());

        String codigo = "DOC-NOTIF-" + System.nanoTime();
        Docente docente = docenteRepository.save(Docente.builder()
                .persona(persona)
                .codigo(codigo)
                .especialidad("Danza Folklórica")
                .estado(EstadoRegistro.ACTIVO)
                .build());

        List<NotificacionDto> notificaciones = notificacionService.obtenerNotificacionesActivas();
        String expectedKey = "docente-sin-usuario-" + docente.getId();

        NotificacionDto encontrada = notificaciones.stream()
                .filter(n -> expectedKey.equals(n.getId()))
                .findFirst()
                .orElse(null);

        assertNotNull(encontrada, "Debe existir una notificación para el docente sin usuario");
        assertEquals("DOCENTE_SIN_USUARIO", encontrada.getTipo());
        assertEquals("warning", encontrada.getSeveridad());
        assertEquals("/admin/usuarios", encontrada.getRuta());
        assertTrue(encontrada.getDetalle().contains(codigo));
        assertTrue(encontrada.getDetalle().contains("Danza Folklórica"));
    }

    @Test
    void testNotificacionPagoFaltanteGeneradaYConSeveridadAdecuada() {
        Persona persona = personaRepository.save(Persona.builder()
                .nombre("Pedro")
                .apellidoPaterno("Adeudos")
                .correo("pedro@tlaxiaco.gob.mx")
                .direccion("Calle Sur 20")
                .telefono("9532223344")
                .fechaNacimiento(LocalDate.of(2003, 1, 15))
                .build());

        Alumno alumno = alumnoRepository.save(Alumno.builder()
                .persona(persona)
                .matricula("ALU-PAGO-" + System.nanoTime())
                .qrCredentialHash("hash-pago-" + System.nanoTime())
                .estado(EstadoRegistro.ACTIVO)
                .build());

        Grupo grupo = createGroup("Grupo Pintura A");

        Inscripcion inscripcion = inscripcionRepository.save(Inscripcion.builder()
                .alumno(alumno)
                .grupo(grupo)
                .estado(EstadoInscripcion.ACTIVA)
                .build());

        // Pago vencido (fecha vencimiento en el pasado)
        Pago pagoVencido = pagoRepository.save(Pago.builder()
                .inscripcion(inscripcion)
                .tipoPago(TipoPago.MENSUALIDAD)
                .periodo("2026-10")
                .monto(450.0)
                .estado(EstadoPago.VENCIDO)
                .fechaVencimiento(LocalDate.now().minusDays(5))
                .build());

        List<NotificacionDto> notificaciones = notificacionService.obtenerNotificacionesActivas();
        String expectedKey = "pago-retrasado-" + pagoVencido.getId();

        NotificacionDto notifVencido = notificaciones.stream()
                .filter(n -> expectedKey.equals(n.getId()))
                .findFirst()
                .orElse(null);

        assertNotNull(notifVencido, "Debe existir una notificación para el pago faltante");
        assertEquals("PAGO_RETRASADO", notifVencido.getTipo());
        assertEquals("danger", notifVencido.getSeveridad());
        assertEquals("/admin/pagos", notifVencido.getRuta());
        assertTrue(notifVencido.getDetalle().contains("Pedro Adeudos"));
        assertTrue(notifVencido.getDetalle().contains("450.00"));
    }

    @Test
    void testNotificacionInscripcionPendienteGenerada() {
        Persona persona = personaRepository.save(Persona.builder()
                .nombre("Ana")
                .apellidoPaterno("Inscrita")
                .correo("ana.inscrita@tlaxiaco.gob.mx")
                .direccion("Calle Hidalgo 12")
                .telefono("9533334455")
                .fechaNacimiento(LocalDate.of(2005, 7, 22))
                .build());

        Alumno alumno = alumnoRepository.save(Alumno.builder()
                .persona(persona)
                .matricula("ALU-INSC-" + System.nanoTime())
                .qrCredentialHash("hash-insc-" + System.nanoTime())
                .estado(EstadoRegistro.ACTIVO)
                .build());

        Grupo grupo = createGroup("Grupo Ceramica B");

        Inscripcion inscripcion = inscripcionRepository.save(Inscripcion.builder()
                .alumno(alumno)
                .grupo(grupo)
                .fechaInscripcion(LocalDate.now())
                .estado(EstadoInscripcion.ACTIVA)
                .build());

        List<NotificacionDto> notificaciones = notificacionService.obtenerNotificacionesActivas();
        String expectedKey = "inscripcion-pendiente-" + inscripcion.getId();

        NotificacionDto notifInscripcion = notificaciones.stream()
                .filter(n -> expectedKey.equals(n.getId()))
                .findFirst()
                .orElse(null);

        assertNotNull(notifInscripcion, "Debe existir una notificación para la inscripción pendiente de pago");
        assertEquals("PAGO_INSCRIPCION_PENDIENTE", notifInscripcion.getTipo());
        assertEquals("warning", notifInscripcion.getSeveridad());
        assertEquals("/admin/pagos", notifInscripcion.getRuta());
        assertTrue(notifInscripcion.getDetalle().contains("Ana Inscrita"));
    }

    @Test
    void testLiberarNotificacionIndividual() {
        List<NotificacionDto> iniciales = notificacionService.obtenerNotificacionesActivas();
        assertFalse(iniciales.isEmpty());

        NotificacionDto primera = iniciales.get(0);
        notificacionService.liberarNotificacion(primera.getId(), 1L);

        List<NotificacionDto> posteriores = notificacionService.obtenerNotificacionesActivas();
        boolean todaviaExiste = posteriores.stream().anyMatch(n -> n.getId().equals(primera.getId()));
        assertFalse(todaviaExiste, "La notificación liberada individualmente ya no debe aparecer en activas");
    }

    @Test
    void testLiberarTodasLasNotificaciones() {
        List<NotificacionDto> iniciales = notificacionService.obtenerNotificacionesActivas();
        assertFalse(iniciales.isEmpty());

        notificacionService.liberarTodas(1L);

        List<NotificacionDto> posteriores = notificacionService.obtenerNotificacionesActivas();
        assertTrue(posteriores.isEmpty(), "Después de liberar todas, la lista de activas debe quedar vacía");
    }
}
