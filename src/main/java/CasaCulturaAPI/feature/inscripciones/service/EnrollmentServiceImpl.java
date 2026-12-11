package CasaCulturaAPI.feature.inscripciones.service;

import CasaCulturaAPI.exception.ResourceNotFoundException;
import CasaCulturaAPI.feature.alumnos.repository.AlumnoRepository;
import CasaCulturaAPI.feature.asistencias.repository.AsistenciaRepository;
import CasaCulturaAPI.feature.catalogo.repository.GrupoRepository;
import CasaCulturaAPI.feature.catalogo.repository.HorarioRepository;
import CasaCulturaAPI.feature.inscripciones.dto.request.InscripcionBatchRequest;
import CasaCulturaAPI.feature.inscripciones.dto.request.InscripcionRequest;
import CasaCulturaAPI.feature.inscripciones.dto.response.InscripcionResponse;
import CasaCulturaAPI.feature.inscripciones.repository.InscripcionRepository;
import CasaCulturaAPI.feature.pagos.dto.PaymentConfirmationEmailData;
import CasaCulturaAPI.feature.pagos.dto.request.PagoRequest;
import CasaCulturaAPI.feature.pagos.dto.response.PagoResponse;
import CasaCulturaAPI.feature.pagos.repository.PagoRepository;
import CasaCulturaAPI.feature.pagos.service.PagoNotificationService;
import CasaCulturaAPI.shared.entity.*;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class EnrollmentServiceImpl implements EnrollmentService {
    private static final Pattern FOLIO_PAGO_PATTERN = Pattern.compile("^PAG-(\\d{4})-(\\d+)$", Pattern.CASE_INSENSITIVE);

    private final AlumnoRepository alumnoRepository;
    private final GrupoRepository grupoRepository;
    private final HorarioRepository horarioRepository;
    private final InscripcionRepository inscripcionRepository;
    private final PagoRepository pagoRepository;
    private final AsistenciaRepository asistenciaRepository;
    private final PagoNotificationService pagoNotificationService;

    @PostConstruct
    @Transactional
    public void inicializarFoliosPagosExistentes() {
        List<Pago> pagos = pagoRepository.findAll().stream()
                .sorted(Comparator.comparing(Pago::getId))
                .toList();
        for (Pago pago : pagos) {
            if (pago.getReferencia() == null || pago.getReferencia().isBlank()) {
                int year = pago.getFechaPago() != null
                        ? pago.getFechaPago().getYear()
                        : (pago.getFechaVencimiento() != null
                                ? pago.getFechaVencimiento().getYear()
                                : LocalDate.now().getYear());
                pago.setReferencia(generarSiguienteFolioPago(year));
                pagoRepository.save(pago);
            }
        }
    }

    @Override @Transactional
    public InscripcionResponse inscribir(InscripcionRequest request) {
        Alumno alumno = alumnoRepository.findById(request.getAlumnoId()).orElseThrow(() -> new ResourceNotFoundException("Alumno no encontrado."));
        Grupo grupo = grupoRepository.findById(request.getGrupoId()).orElseThrow(() -> new ResourceNotFoundException("Grupo no encontrado."));
        boolean duplicate = inscripcionRepository.findByAlumnoAndEstado(alumno, EstadoInscripcion.ACTIVA)
                .stream().anyMatch(x -> x.getGrupo().getId().equals(grupo.getId()));
        if (duplicate) throw new IllegalArgumentException("El alumno ya tiene una inscripción activa en este grupo.");

        validarNoEmpalmeHorarios(alumno, grupo);

        return toResponse(inscripcionRepository.save(Inscripcion.builder().alumno(alumno).grupo(grupo).build()));
    }

    @Override @Transactional
    public List<InscripcionResponse> inscribirBatch(InscripcionBatchRequest request) {
        if (request.getAlumnoIds() == null || request.getAlumnoIds().isEmpty()) {
            throw new IllegalArgumentException("Debe seleccionar al menos un alumno para inscribir.");
        }
        List<InscripcionResponse> responses = new ArrayList<>();
        for (Long alumnoId : request.getAlumnoIds()) {
            responses.add(inscribir(new InscripcionRequest(alumnoId, request.getGrupoId())));
        }
        return responses;
    }

    private void validarNoEmpalmeHorarios(Alumno alumno, Grupo nuevoGrupo) {
        List<Horario> nuevosHorarios = horarioRepository.findByGrupoId(nuevoGrupo.getId());
        if (nuevosHorarios.isEmpty()) {
            return;
        }

        List<Inscripcion> activas = inscripcionRepository.findByAlumnoAndEstado(alumno, EstadoInscripcion.ACTIVA);
        if (activas.isEmpty()) {
            return;
        }

        List<Grupo> gruposActivos = activas.stream().map(Inscripcion::getGrupo).toList();
        List<Horario> horariosExistentes = horarioRepository.findByGrupoIn(gruposActivos);

        for (Horario nuevo : nuevosHorarios) {
            for (Horario existente : horariosExistentes) {
                if (nuevo.getDia().equals(existente.getDia())) {
                    if (nuevo.getHoraInicio().isBefore(existente.getHoraFin()) && nuevo.getHoraFin().isAfter(existente.getHoraInicio())) {
                        throw new IllegalArgumentException(String.format(
                                "Conflicto de horario (Regla de negocio 2): El taller '%s' (%s %s - %s) se empalma con el taller '%s' (%s %s - %s) en el que el alumno ya está inscrito.",
                                nuevoGrupo.getNombreGrupo(),
                                nuevo.getDia(), nuevo.getHoraInicio(), nuevo.getHoraFin(),
                                existente.getGrupo().getNombreGrupo(),
                                existente.getDia(), existente.getHoraInicio(), existente.getHoraFin()
                        ));
                    }
                }
            }
        }
    }

    @Override @Transactional(readOnly = true)
    public List<InscripcionResponse> listarInscripciones() { return inscripcionRepository.findAll().stream().map(this::toResponse).toList(); }

    @Override @Transactional
    public InscripcionResponse darDeBaja(Long id) {
        Inscripcion inscripcion = inscripcionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Inscripción no encontrada."));
        inscripcion.setEstado(EstadoInscripcion.BAJA);
        return toResponse(inscripcionRepository.save(inscripcion));
    }

    @Override @Transactional
    public void eliminarInscripcion(Long id) {
        Inscripcion inscripcion = inscripcionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Inscripción no encontrada con ID: " + id));
        List<Pago> pagos = pagoRepository.findByInscripcion(inscripcion);
        if (!pagos.isEmpty()) {
            pagoRepository.deleteAll(pagos);
        }
        List<Asistencia> asistencias = asistenciaRepository.findByInscripcion(inscripcion);
        if (!asistencias.isEmpty()) {
            asistenciaRepository.deleteAll(asistencias);
        }
        inscripcionRepository.delete(inscripcion);
    }

    @Override @Transactional(readOnly = true)
    public String calcularSiguienteFolioPago() {
        return generarSiguienteFolioPago(LocalDate.now().getYear());
    }

    @Override @Transactional
    public PagoResponse registrarPago(PagoRequest request) {
        Inscripcion inscripcion = inscripcionRepository.findById(request.getInscripcionId())
                .orElseThrow(() -> new ResourceNotFoundException("Inscripción no encontrada."));

        Double monto = request.getMonto();
        if (monto == null || monto <= 0) {
            monto = switch (request.getTipoPago()) {
                case INSCRIPCION -> 500.0;
                case MENSUALIDAD -> 400.0;
                case RECARGO -> 150.0;
                case CURSO_VERANO -> request.getMonto() != null ? request.getMonto() : 0.0;
            };
        }

        LocalDate fechaPago = request.getFechaPago();
        if (request.getEstado() == EstadoPago.PAGADO && fechaPago == null) {
            fechaPago = LocalDate.now();
        }

        int folioYear = fechaPago != null ? fechaPago.getYear() : LocalDate.now().getYear();
        String requestedRef = normalizeBlank(request.getReferencia());
        String referencia = requestedRef;
        if (referencia == null || pagoRepository.existsByReferenciaIgnoreCase(referencia)) {
            referencia = generarSiguienteFolioPago(folioYear);
        } else if (FOLIO_PAGO_PATTERN.matcher(referencia).matches()) {
            referencia = referencia.toUpperCase();
        }

        Pago saved = pagoRepository.save(Pago.builder()
                .inscripcion(inscripcion)
                .tipoPago(request.getTipoPago())
                .periodo(request.getPeriodo())
                .fechaVencimiento(request.getFechaVencimiento())
                .fechaPago(fechaPago)
                .estado(request.getEstado())
                .monto(monto)
                .metodoPago(normalizeBlank(request.getMetodoPago()))
                .referencia(referencia)
                .build());

        if (saved.getEstado() == EstadoPago.PAGADO) {
            programarConfirmacionPago(saved);
        }

        return toResponse(saved);
    }

    @Override @Transactional(readOnly = true)
    public List<PagoResponse> listarPagos() {
        return pagoRepository.findAll().stream()
                .sorted((a, b) -> Long.compare(b.getId(), a.getId()))
                .map(this::toResponse)
                .toList();
    }

    @Override @Transactional
    public PagoResponse actualizarEstadoPago(Long id, EstadoPago nuevoEstado) {
        Pago pago = pagoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Pago no encontrado con ID: " + id));
        EstadoPago estadoAnterior = pago.getEstado();
        pago.setEstado(nuevoEstado);
        if (nuevoEstado == EstadoPago.PAGADO && pago.getFechaPago() == null) {
            pago.setFechaPago(LocalDate.now());
        }
        if (pago.getReferencia() == null || pago.getReferencia().isBlank()) {
            int year = pago.getFechaPago() != null ? pago.getFechaPago().getYear() : LocalDate.now().getYear();
            pago.setReferencia(generarSiguienteFolioPago(year));
        }
        Pago saved = pagoRepository.save(pago);

        if (estadoAnterior != EstadoPago.PAGADO && nuevoEstado == EstadoPago.PAGADO) {
            programarConfirmacionPago(saved);
        }

        return toResponse(saved);
    }

    @Override @Transactional
    public PagoResponse actualizarPago(Long id, PagoRequest request) {
        Pago pago = pagoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Pago no encontrado con ID: " + id));
        EstadoPago estadoAnterior = pago.getEstado();

        if (request.getFechaPago() != null) {
            pago.setFechaPago(request.getFechaPago());
        }
        if (request.getFechaVencimiento() != null) {
            pago.setFechaVencimiento(request.getFechaVencimiento());
        }
        if (request.getMonto() != null && request.getMonto() > 0) {
            pago.setMonto(request.getMonto());
        }
        if (request.getMetodoPago() != null) {
            pago.setMetodoPago(normalizeBlank(request.getMetodoPago()));
        }
        String newRef = normalizeBlank(request.getReferencia());
        if (newRef != null) {
            String currentRef = normalizeBlank(pago.getReferencia());
            if (currentRef == null || !currentRef.equalsIgnoreCase(newRef)) {
                if (pagoRepository.existsByReferenciaIgnoreCase(newRef)) {
                    throw new IllegalArgumentException("El folio o referencia de pago ya está asignado a otro recibo.");
                }
                pago.setReferencia(FOLIO_PAGO_PATTERN.matcher(newRef).matches() ? newRef.toUpperCase() : newRef);
            }
        }
        if (pago.getReferencia() == null || pago.getReferencia().isBlank()) {
            int year = pago.getFechaPago() != null ? pago.getFechaPago().getYear() : LocalDate.now().getYear();
            pago.setReferencia(generarSiguienteFolioPago(year));
        }
        if (request.getEstado() != null) {
            pago.setEstado(request.getEstado());
            if (request.getEstado() == EstadoPago.PAGADO && pago.getFechaPago() == null) {
                pago.setFechaPago(LocalDate.now());
            }
        }
        Pago saved = pagoRepository.save(pago);

        if (estadoAnterior != EstadoPago.PAGADO && saved.getEstado() == EstadoPago.PAGADO) {
            programarConfirmacionPago(saved);
        }

        return toResponse(saved);
    }

    @Override @Transactional
    public void eliminarPago(Long id) {
        Pago pago = pagoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Pago no encontrado con ID: " + id));
        pagoRepository.delete(pago);
    }

    private void programarConfirmacionPago(Pago pago) {
        try {
            PaymentConfirmationEmailData snapshot = extraerDatosConfirmacion(pago);
            if (snapshot == null) {
                return;
            }
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        try {
                            pagoNotificationService.notificarConfirmacionPagoAsync(snapshot);
                        } catch (Exception ex) {
                            log.warn("No se pudo despachar el correo asíncrono de confirmación para el pago {}: {}",
                                    snapshot.pagoId(), ex.getMessage());
                        }
                    }
                });
            } else {
                pagoNotificationService.notificarConfirmacionPagoAsync(snapshot);
            }
        } catch (Exception ex) {
            log.warn("Error al preparar la confirmación por correo del pago {}: {}", pago.getId(), ex.getMessage());
        }
    }

    private PaymentConfirmationEmailData extraerDatosConfirmacion(Pago pago) {
        if (pago == null || pago.getInscripcion() == null || pago.getInscripcion().getAlumno() == null) {
            return null;
        }
        Alumno alumno = pago.getInscripcion().getAlumno();
        Persona persona = alumno.getPersona();
        if (persona == null || persona.getCorreo() == null || persona.getCorreo().trim().isBlank()) {
            return null;
        }
        String nombreCompleto = (persona.getNombre() + " " + persona.getApellidoPaterno() +
                (persona.getApellidoMaterno() != null && !persona.getApellidoMaterno().isBlank()
                        ? " " + persona.getApellidoMaterno() : "")).trim();

        String tallerNombre = "Taller Cultural";
        Grupo grupo = pago.getInscripcion().getGrupo();
        if (grupo != null) {
            if (grupo.getOferta() != null && grupo.getOferta().getCurso() != null
                    && grupo.getOferta().getCurso().getNombre() != null) {
                tallerNombre = grupo.getOferta().getCurso().getNombre() + " - " + grupo.getNombreGrupo();
            } else if (grupo.getNombreGrupo() != null) {
                tallerNombre = grupo.getNombreGrupo();
            }
        }

        return PaymentConfirmationEmailData.builder()
                .pagoId(pago.getId())
                .recipientEmail(persona.getCorreo().trim())
                .recipientName(nombreCompleto)
                .matricula(alumno.getMatricula())
                .tallerNombre(tallerNombre)
                .tipoPago(pago.getTipoPago())
                .periodo(pago.getPeriodo())
                .monto(pago.getMonto())
                .fechaPago(pago.getFechaPago() != null ? pago.getFechaPago() : LocalDate.now())
                .fechaHoraRegistro(LocalDateTime.now())
                .referencia(pago.getReferencia())
                .metodoPago(pago.getMetodoPago())
                .build();
    }

    /**
     * Calcula el siguiente folio consecutivo real en formato PAG-YYYY-XXXX
     * consultando todos los pagos registrados en la base de datos para el año indicado.
     */
    private String generarSiguienteFolioPago(int year) {
        int maxSeq = 0;
        for (Pago pago : pagoRepository.findAll()) {
            String ref = pago.getReferencia();
            if (ref == null || ref.isBlank()) {
                continue;
            }
            Matcher matcher = FOLIO_PAGO_PATTERN.matcher(ref.trim());
            if (matcher.matches()) {
                int refYear = Integer.parseInt(matcher.group(1));
                int seq = Integer.parseInt(matcher.group(2));
                if (refYear == year && seq > maxSeq) {
                    maxSeq = seq;
                }
            }
        }
        int nextSeq = maxSeq + 1;
        String candidate = String.format("PAG-%d-%04d", year, nextSeq);
        while (pagoRepository.existsByReferenciaIgnoreCase(candidate)) {
            nextSeq++;
            candidate = String.format("PAG-%d-%04d", year, nextSeq);
        }
        return candidate;
    }

    private String normalizeBlank(String value) {
        return (value != null && !value.isBlank()) ? value.trim() : null;
    }

    private InscripcionResponse toResponse(Inscripcion x) {
        return InscripcionResponse.builder().id(x.getId()).alumnoId(x.getAlumno().getId()).matricula(x.getAlumno().getMatricula())
                .grupoId(x.getGrupo().getId()).grupo(x.getGrupo().getNombreGrupo()).fechaInscripcion(x.getFechaInscripcion()).estado(x.getEstado()).build();
    }

    private PagoResponse toResponse(Pago x) {
        Inscripcion ins = x.getInscripcion();
        Alumno al = ins != null ? ins.getAlumno() : null;
        Persona per = al != null ? al.getPersona() : null;

        String nombreCompleto = "Alumno";
        String matricula = "";
        String grupo = "Taller";

        if (per != null) {
            nombreCompleto = per.getNombre() + " " + per.getApellidoPaterno() +
                    (per.getApellidoMaterno() != null && !per.getApellidoMaterno().isBlank() ? " " + per.getApellidoMaterno() : "");
        }
        if (al != null) {
            matricula = al.getMatricula();
        }
        if (ins != null && ins.getGrupo() != null) {
            grupo = ins.getGrupo().getNombreGrupo();
        }

        Double monto = x.getMonto();
        if (monto == null) {
            monto = switch (x.getTipoPago()) {
                case INSCRIPCION -> 500.0;
                case MENSUALIDAD -> 400.0;
                case RECARGO -> 150.0;
                case CURSO_VERANO -> 0.0;
            };
        }

        return PagoResponse.builder()
                .id(x.getId())
                .inscripcionId(ins != null ? ins.getId() : null)
                .tipoPago(x.getTipoPago())
                .periodo(x.getPeriodo())
                .fechaVencimiento(x.getFechaVencimiento())
                .fechaPago(x.getFechaPago())
                .estado(x.getEstado())
                .monto(monto)
                .metodoPago(x.getMetodoPago())
                .referencia(x.getReferencia())
                .alumno(nombreCompleto.trim())
                .matricula(matricula)
                .grupo(grupo)
                .build();
    }
}
