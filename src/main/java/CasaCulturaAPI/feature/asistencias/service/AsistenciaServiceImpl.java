package CasaCulturaAPI.feature.asistencias.service;

import CasaCulturaAPI.config.TimeConfig;
import CasaCulturaAPI.feature.asistencias.dto.request.AsistenciaQrRequest;
import CasaCulturaAPI.feature.asistencias.dto.request.AsistenciaManualRequest;
import CasaCulturaAPI.feature.asistencias.dto.response.AsistenciaResponse;
import CasaCulturaAPI.shared.entity.*;
import CasaCulturaAPI.exception.ResourceNotFoundException;
import CasaCulturaAPI.shared.repository.*;
import CasaCulturaAPI.feature.alumnos.repository.*;
import CasaCulturaAPI.feature.asistencias.repository.*;
import CasaCulturaAPI.feature.auth.repository.*;
import CasaCulturaAPI.feature.catalogo.repository.*;
import CasaCulturaAPI.feature.docentes.repository.*;
import CasaCulturaAPI.feature.inscripciones.repository.*;
import CasaCulturaAPI.feature.pagos.repository.*;
import CasaCulturaAPI.util.CredentialHash;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class AsistenciaServiceImpl implements AsistenciaService {
    private final AlumnoRepository alumnoRepository;
    private final InscripcionRepository inscripcionRepository;
    private final HorarioRepository horarioRepository;
    private final AsistenciaRepository asistenciaRepository;
    private final AsignacionDocenteRepository asignacionRepository;
    private final DocenteRepository docenteRepository;
    private final UsuarioRepository usuarioRepository;
    private final Clock clock;

    public AsistenciaServiceImpl(
            AlumnoRepository alumnoRepository,
            InscripcionRepository inscripcionRepository,
            HorarioRepository horarioRepository,
            AsistenciaRepository asistenciaRepository,
            AsignacionDocenteRepository asignacionRepository,
            DocenteRepository docenteRepository,
            UsuarioRepository usuarioRepository) {
        this(alumnoRepository, inscripcionRepository, horarioRepository, asistenciaRepository,
                asignacionRepository, docenteRepository, usuarioRepository,
                Clock.system(TimeConfig.MEXICO_CITY_ZONE));
    }

    @Autowired
    public AsistenciaServiceImpl(
            AlumnoRepository alumnoRepository,
            InscripcionRepository inscripcionRepository,
            HorarioRepository horarioRepository,
            AsistenciaRepository asistenciaRepository,
            AsignacionDocenteRepository asignacionRepository,
            DocenteRepository docenteRepository,
            UsuarioRepository usuarioRepository,
            Clock clock) {
        this.alumnoRepository = alumnoRepository;
        this.inscripcionRepository = inscripcionRepository;
        this.horarioRepository = horarioRepository;
        this.asistenciaRepository = asistenciaRepository;
        this.asignacionRepository = asignacionRepository;
        this.docenteRepository = docenteRepository;
        this.usuarioRepository = usuarioRepository;
        this.clock = (clock != null ? clock : Clock.system(TimeConfig.MEXICO_CITY_ZONE))
                .withZone(TimeConfig.MEXICO_CITY_ZONE);
    }

    private LocalDateTime nowMexico() {
        return LocalDateTime.ofInstant(clock.instant(), TimeConfig.MEXICO_CITY_ZONE);
    }

    private LocalDate todayMexico() {
        return LocalDate.ofInstant(clock.instant(), TimeConfig.MEXICO_CITY_ZONE);
    }

    @Override
    @Transactional
    public AsistenciaResponse registrarPorQr(AsistenciaQrRequest request) {
        LocalDateTime now = nowMexico();
        LocalTime currentTime = now.toLocalTime();
        DayOfWeek currentDay = now.getDayOfWeek();

        String rawCredential = request.getCredential() != null ? request.getCredential().trim() : "";
        if (rawCredential.isEmpty()) {
            throw new IllegalArgumentException("La credencial QR es obligatoria.");
        }

        // 1. Validar existencia del alumno por matrícula (directo) o hash de credencial (sin filtrar por estado)
        Optional<Alumno> alumnoOpt = alumnoRepository.findByMatriculaIgnoreCase(rawCredential);
        if (alumnoOpt.isEmpty()) {
            alumnoOpt = alumnoRepository.findByQrCredentialHash(
                    CredentialHash.sha256(rawCredential.toUpperCase()));
        }
        if (alumnoOpt.isEmpty()) {
            alumnoOpt = alumnoRepository.findByQrCredentialHash(
                    CredentialHash.sha256(rawCredential));
        }
        if (alumnoOpt.isEmpty()) {
            alumnoOpt = alumnoRepository.findByQrCredentialHash(rawCredential);
        }

        if (alumnoOpt.isEmpty()) {
            throw new ResourceNotFoundException("Credencial QR o matrícula '" + rawCredential + "' no encontrada en el sistema.");
        }

        Alumno alumno = alumnoOpt.get();
        if (alumno.getEstado() != EstadoRegistro.ACTIVO) {
            String nombreInactivo = getNombreCompleto(alumno.getPersona(), alumno.getMatricula());
            String estadoActual = alumno.getEstado() != null ? alumno.getEstado().name() : "INACTIVO";
            throw new IllegalArgumentException(
                    "Asistencia bloqueada: el alumno " + nombreInactivo + " se encuentra dado de baja (" + estadoActual + ").");
        }

        // Auto-sincronización defensiva del hash de credencial si era divergente o nulo
        String expectedHash = CredentialHash.sha256(alumno.getMatricula().toUpperCase());
        if (alumno.getQrCredentialHash() == null || !alumno.getQrCredentialHash().equals(expectedHash)) {
            alumno.setQrCredentialHash(expectedHash);
            alumnoRepository.save(alumno);
        }

        List<Inscripcion> inscripciones = inscripcionRepository.findByAlumnoAndEstado(alumno, EstadoInscripcion.ACTIVA);
        String nombreAlumno = getNombreCompleto(alumno.getPersona(), alumno.getMatricula());

        if (inscripciones.isEmpty()) {
            throw new IllegalArgumentException("El alumno(a) " + nombreAlumno + " no cuenta con inscripciones activas en el ciclo actual.");
        }

        // Buscar si existe algún horario correspondiente a hoy donde el alumno pueda checar asistencia.
        // Ventana de registro: desde 30 minutos antes de horaInicio hasta horaFin.
        Horario matchedHorario = null;
        Inscripcion matchedInscripcion = null;

        List<String> horariosHoyDesc = new ArrayList<>();
        List<String> diasConClase = new ArrayList<>();

        for (Inscripcion inscripcion : inscripciones) {
            List<Horario> horariosGrupo = horarioRepository.findByGrupoId(inscripcion.getGrupo().getId());
            for (Horario h : horariosGrupo) {
                String diaEs = traducirDia(h.getDia());
                if (!diasConClase.contains(diaEs)) {
                    diasConClase.add(diaEs);
                }

                if (h.getDia() == currentDay) {
                    String nombreTaller = getNombreTaller(inscripcion.getGrupo());
                    String rangoHorario = h.getHoraInicio().toString().substring(0, 5) + " a " + h.getHoraFin().toString().substring(0, 5);
                    horariosHoyDesc.add(nombreTaller + " (" + rangoHorario + ")");

                    // Ventana válida: 30 minutos antes de inicio hasta fin de clase
                    LocalTime ventanaInicio = h.getHoraInicio().minusMinutes(30);
                    boolean enVentana = !currentTime.isBefore(ventanaInicio) && !currentTime.isAfter(h.getHoraFin());

                    if (enVentana) {
                        matchedHorario = h;
                        matchedInscripcion = inscripcion;
                        break;
                    }
                }
            }
            if (matchedHorario != null) {
                break;
            }
        }

        // Si se encontró un horario activo en este momento
        if (matchedHorario != null) {
            var existing = asistenciaRepository.findByInscripcionAndHorarioAndFecha(
                    matchedInscripcion, matchedHorario, now.toLocalDate());

            if (existing.isPresent()) {
                AsistenciaResponse resp = toResponse(existing.get());
                resp.setYaRegistrado(true);
                resp.setMensaje("El alumno(a) " + nombreAlumno + " ya cuenta con asistencia registrada hoy en " + resp.getGrupo() + ".");
                return resp;
            }

            // Regla de Retardo: si llega después de 15 minutos de la hora de inicio del taller
            boolean esRetardo = currentTime.isAfter(matchedHorario.getHoraInicio().plusMinutes(15));
            EstadoAsistencia estado = esRetardo ? EstadoAsistencia.RETARDO : EstadoAsistencia.PRESENTE;

            Asistencia nueva = Asistencia.builder()
                    .inscripcion(matchedInscripcion)
                    .horario(matchedHorario)
                    .fecha(now.toLocalDate())
                    .horaRegistro(now)
                    .estado(estado)
                    .build();

            Asistencia guardada = asistenciaRepository.save(nueva);
            AsistenciaResponse resp = toResponse(guardada);
            resp.setYaRegistrado(false);
            resp.setMensaje(esRetardo
                    ? "Retardo registrado para " + nombreAlumno + " (llegada después de 15 min de tolerancia)."
                    : "¡Asistencia puntual registrada exitosamente para " + nombreAlumno + "!");
            return resp;
        }

        // Si no se encontró horario activo en este momento, retornar error descriptivo (HTTP 400 Bad Request)
        String diaHoyEs = traducirDia(currentDay);
        if (!horariosHoyDesc.isEmpty()) {
            throw new IllegalArgumentException("Fuera de horario para " + nombreAlumno + ". Sus clases de hoy (" + diaHoyEs + ") son: " +
                    String.join(", ", horariosHoyDesc) + " (entrada permitida desde 30 min antes).");
        } else if (!diasConClase.isEmpty()) {
            throw new IllegalArgumentException("Sin clase programada hoy para " + nombreAlumno + ". Sus talleres tienen clase los días: " +
                    String.join(", ", diasConClase) + ", pero hoy es " + diaHoyEs + ".");
        } else {
            throw new IllegalArgumentException("Los talleres en los que está inscrito(a) " + nombreAlumno + " no tienen horarios asignados actualmente.");
        }
    }

    private String getNombreTaller(Grupo grupo) {
        if (grupo == null) return "Taller Cultural";
        if (grupo.getOferta() != null && grupo.getOferta().getCurso() != null) {
            return grupo.getOferta().getCurso().getNombre();
        }
        return grupo.getNombreGrupo() != null ? grupo.getNombreGrupo() : "Taller Cultural";
    }

    private String traducirDia(DayOfWeek d) {
        return switch (d) {
            case MONDAY -> "Lunes";
            case TUESDAY -> "Martes";
            case WEDNESDAY -> "Miércoles";
            case THURSDAY -> "Jueves";
            case FRIDAY -> "Viernes";
            case SATURDAY -> "Sábado";
            case SUNDAY -> "Domingo";
        };
    }

    private String getNombreCompleto(Persona persona, String fallback) {
        if (persona == null) return fallback;
        String nombre = persona.getNombre() != null ? persona.getNombre() : "";
        String ap = persona.getApellidoPaterno() != null ? persona.getApellidoPaterno() : "";
        String am = persona.getApellidoMaterno() != null ? persona.getApellidoMaterno() : "";
        String completo = (nombre + " " + ap + " " + am).trim();
        return completo.isEmpty() ? fallback : completo;
    }

    @Override
    @Transactional
    public AsistenciaResponse registrarManual(
            AsistenciaManualRequest request, String nombreUsuario, boolean docente) {
        Inscripcion inscripcion = inscripcionRepository.findById(request.getInscripcionId())
                .orElseThrow(() -> new ResourceNotFoundException("Inscripción no encontrada."));

        Alumno alumno = inscripcion.getAlumno();
        if (alumno.getEstado() != EstadoRegistro.ACTIVO) {
            String nombreAlumno = getNombreCompleto(alumno.getPersona(), alumno.getMatricula());
            String estadoActual = alumno.getEstado() != null ? alumno.getEstado().name() : "INACTIVO";
            throw new IllegalArgumentException(
                    "Asistencia bloqueada: el alumno " + nombreAlumno + " se encuentra dado de baja (" + estadoActual + ").");
        }

        Horario horario = horarioRepository.findById(request.getHorarioId())
                .orElseThrow(() -> new ResourceNotFoundException("Horario no encontrado."));
        if (!horario.getGrupo().getId().equals(inscripcion.getGrupo().getId())) {
            throw new IllegalArgumentException("El horario no pertenece al grupo de la inscripción.");
        }
        if (inscripcion.getEstado() != EstadoInscripcion.ACTIVA) {
            throw new IllegalArgumentException("La inscripción no está activa.");
        }
        if (docente && !isAssignedToGroup(nombreUsuario, inscripcion.getGrupo().getId(), request.getFecha())) {
            throw new IllegalArgumentException("El docente no está asignado a este grupo.");
        }
        Asistencia asistencia = asistenciaRepository.findByInscripcionAndHorarioAndFecha(
                        inscripcion, horario, request.getFecha())
                .orElseGet(() -> Asistencia.builder()
                        .inscripcion(inscripcion)
                        .horario(horario)
                        .fecha(request.getFecha())
                        .build());
        asistencia.setHoraRegistro(nowMexico());
        asistencia.setEstado(request.getEstado());
        return toResponse(asistenciaRepository.save(asistencia));
    }

    private boolean isAssignedToGroup(String nombreUsuario, Long grupoId, LocalDate date) {
        Usuario usuario = usuarioRepository.findByNombreUsuario(nombreUsuario)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado."));
        Docente docente = docenteRepository.findByPersonaId(usuario.getPersona().getId())
                .orElseThrow(() -> new ResourceNotFoundException("El usuario no tiene un perfil docente."));
        return asignacionRepository.findByDocenteOrderByFechaInicioDesc(docente).stream()
                .anyMatch(x -> x.getGrupo().getId().equals(grupoId)
                        && !x.getFechaInicio().isAfter(date)
                        && (x.getFechaFin() == null || !x.getFechaFin().isBefore(date)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AsistenciaResponse> listar(LocalDate fecha, Long alumnoId) {
        List<Asistencia> asistencias;
        if (alumnoId != null) {
            asistencias = asistenciaRepository.findByInscripcionAlumnoIdOrderByFechaDescHoraRegistroDesc(alumnoId);
        } else if (fecha != null) {
            asistencias = asistenciaRepository.findByFechaOrderByHoraRegistroAsc(fecha);
        } else {
            asistencias = asistenciaRepository.findAllByOrderByFechaDescHoraRegistroDesc();
        }
        return asistencias.stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AsistenciaResponse> listarPorDocente(LocalDate fecha, String nombreUsuario) {
        Usuario usuario = usuarioRepository.findByNombreUsuario(nombreUsuario)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado."));
        Docente docente = docenteRepository.findByPersonaId(usuario.getPersona().getId())
                .orElseThrow(() -> new ResourceNotFoundException("El usuario no tiene un perfil docente."));
        LocalDate targetDate = fecha == null ? todayMexico() : fecha;
        Set<Long> groupIds = asignacionRepository.findByDocenteOrderByFechaInicioDesc(docente).stream()
                .filter(x -> !x.getFechaInicio().isAfter(targetDate)
                        && (x.getFechaFin() == null || !x.getFechaFin().isBefore(targetDate)))
                .map(x -> x.getGrupo().getId())
                .collect(Collectors.toSet());
        return asistenciaRepository.findByFechaOrderByHoraRegistroAsc(targetDate).stream()
                .filter(x -> groupIds.contains(x.getInscripcion().getGrupo().getId()))
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public int generarFaltas(LocalDate fecha) {
        LocalDateTime now = nowMexico();
        List<Horario> horarios = horarioRepository.findByDiaAndHoraFinLessThanEqual(
                fecha.getDayOfWeek(),
                fecha.equals(now.toLocalDate()) ? now.toLocalTime() : LocalTime.MAX);
        int generated = 0;
        for (Horario horario : horarios) {
            for (Inscripcion inscripcion : inscripcionRepository.findByGrupoAndEstado(
                    horario.getGrupo(), EstadoInscripcion.ACTIVA)) {
                if (inscripcion.getAlumno().getEstado() != EstadoRegistro.ACTIVO) {
                    continue;
                }
                if (asistenciaRepository.findByInscripcionAndHorarioAndFecha(
                        inscripcion, horario, fecha).isPresent()) {
                    continue;
                }
                asistenciaRepository.save(Asistencia.builder()
                        .inscripcion(inscripcion)
                        .horario(horario)
                        .fecha(fecha)
                        .horaRegistro(LocalDateTime.of(fecha, horario.getHoraFin()))
                        .estado(EstadoAsistencia.FALTA)
                        .build());
                generated++;
            }
        }
        return generated;
    }

    private AsistenciaResponse toResponse(Asistencia asistencia) {
        Alumno alumno = asistencia.getInscripcion().getAlumno();
        Persona persona = alumno.getPersona();
        String nombreCompleto = persona.getNombre() + " " + persona.getApellidoPaterno() +
                (persona.getApellidoMaterno() != null && !persona.getApellidoMaterno().isBlank()
                        ? " " + persona.getApellidoMaterno() : "");
        return AsistenciaResponse.builder()
                .id(asistencia.getId())
                .fotoUrl(persona.getFotoUrl())
                .matricula(alumno.getMatricula())
                .alumno(nombreCompleto.trim())
                .grupo(asistencia.getInscripcion().getGrupo().getNombreGrupo())
                .fecha(asistencia.getFecha())
                .horaRegistro(asistencia.getHoraRegistro())
                .estado(asistencia.getEstado())
                .yaRegistrado(false)
                .build();
    }
}
