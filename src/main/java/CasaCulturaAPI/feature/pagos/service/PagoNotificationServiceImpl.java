package CasaCulturaAPI.feature.pagos.service;

import CasaCulturaAPI.config.AsyncConfig;
import CasaCulturaAPI.exception.ResourceNotFoundException;
import CasaCulturaAPI.feature.configuracion.entity.EmailTemplateConfig;
import CasaCulturaAPI.feature.configuracion.service.EmailTemplateConfigService;
import CasaCulturaAPI.feature.inscripciones.repository.InscripcionRepository;
import CasaCulturaAPI.feature.pagos.dto.PaymentConfirmationEmailData;
import CasaCulturaAPI.feature.pagos.repository.PagoRepository;
import CasaCulturaAPI.notification.EmailNotificationPort;
import CasaCulturaAPI.notification.template.EmailContentModel;
import CasaCulturaAPI.notification.template.EmailDetailRow;
import CasaCulturaAPI.notification.template.EmailTemplateRenderer;
import CasaCulturaAPI.notification.template.EmailTone;
import CasaCulturaAPI.shared.entity.*;
import CasaCulturaAPI.shared.util.WorkshopBillingUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class PagoNotificationServiceImpl implements PagoNotificationService {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final PagoRepository pagoRepository;
    private final InscripcionRepository inscripcionRepository;
    private final EmailNotificationPort emailNotificationPort;
    private final EmailTemplateConfigService emailTemplateConfigService;
    private final EmailTemplateRenderer emailTemplateRenderer;

    @Override
    @Transactional(readOnly = true)
    public int notificarPagosPorVencer(int diasAnticipacion) {
        LocalDate hoy = LocalDate.now();
        int dias = Math.max(1, diasAnticipacion);
        LocalDate limite = hoy.plusDays(dias);

        List<Pago> pagosPorVencer = pagoRepository.findByEstadoAndFechaVencimientoBetween(
                EstadoPago.PENDIENTE, hoy, limite);

        int enviados = 0;
        Set<Long> inscripcionesNotificadas = new HashSet<>();

        for (Pago pago : pagosPorVencer) {
            if (pago.getInscripcion() != null) {
                inscripcionesNotificadas.add(pago.getInscripcion().getId());
            }
            if (enviarCorreoPagoPorVencer(pago, dias)) {
                enviados++;
            }
        }

        List<Inscripcion> inscripcionesActivas = inscripcionRepository.findInscripcionesActivasConDetalle(EstadoInscripcion.ACTIVA);
        List<Pago> todosLosPagos = pagoRepository.findAll();

        for (Inscripcion inscripcion : inscripcionesActivas) {
            if (inscripcionesNotificadas.contains(inscripcion.getId()) || esCursoVerano(inscripcion)) {
                continue;
            }
            OfertaCurso oferta = WorkshopBillingUtils.extractOferta(inscripcion);
            boolean cobraInscripcion = WorkshopBillingUtils.cobraInscripcion(oferta);
            boolean tieneInscripcionPagada = todosLosPagos.stream()
                    .anyMatch(p -> p.getInscripcion() != null
                            && p.getInscripcion().getId().equals(inscripcion.getId())
                            && p.getTipoPago() == TipoPago.INSCRIPCION
                            && p.getEstado() == EstadoPago.PAGADO);

            if (cobraInscripcion && !tieneInscripcionPagada) {
                LocalDate fechaInsc = inscripcion.getFechaInscripcion() != null ? inscripcion.getFechaInscripcion() : hoy;
                LocalDate fechaLimite = fechaInsc.plusDays(7);
                if (!fechaLimite.isBefore(hoy) && !fechaLimite.isAfter(limite)) {
                    if (enviarCorreoInscripcionPorVencer(inscripcion, fechaLimite)) {
                        enviados++;
                    }
                }
                continue;
            }

            long paidMensualidades = todosLosPagos.stream()
                    .filter(p -> p.getInscripcion() != null
                            && p.getInscripcion().getId().equals(inscripcion.getId())
                            && p.getTipoPago() == TipoPago.MENSUALIDAD
                            && p.getEstado() == EstadoPago.PAGADO)
                    .count();
            int totalMensualidades = WorkshopBillingUtils.calcularTotalMensualidades(oferta);
            if (paidMensualidades < totalMensualidades) {
                LocalDate nextDue = WorkshopBillingUtils.calcularSiguienteVencimientoMensualidad(inscripcion, paidMensualidades);
                if (!nextDue.isBefore(hoy) && !nextDue.isAfter(limite)) {
                    double costoMensualidad = WorkshopBillingUtils.costoMensualidad(oferta);
                    if (enviarCorreoMensualidadPorVencer(inscripcion, nextDue, costoMensualidad)) {
                        enviados++;
                    }
                }
            }
        }

        return enviados;
    }

    @Override
    @Transactional(readOnly = true)
    public int notificarPagosRetrasados() {
        LocalDate hoy = LocalDate.now();
        int enviados = 0;

        List<Pago> pagosVencidos = pagoRepository.findByEstadoIn(List.of(EstadoPago.VENCIDO));
        List<Pago> pagosAtrasados = pagoRepository.findByEstadoAndFechaVencimientoLessThanEqual(EstadoPago.PENDIENTE, hoy.minusDays(1));

        Set<Long> pagosProcesados = new HashSet<>();
        Set<Long> inscripcionesConPago = new HashSet<>();

        for (Pago pago : pagosVencidos) {
            pagosProcesados.add(pago.getId());
            if (pago.getInscripcion() != null) {
                inscripcionesConPago.add(pago.getInscripcion().getId());
            }
            if (enviarCorreoPagoRetrasado(pago)) {
                enviados++;
            }
        }

        for (Pago pago : pagosAtrasados) {
            if (!pagosProcesados.contains(pago.getId())) {
                pagosProcesados.add(pago.getId());
                if (pago.getInscripcion() != null) {
                    inscripcionesConPago.add(pago.getInscripcion().getId());
                }
                if (enviarCorreoPagoRetrasado(pago)) {
                    enviados++;
                }
            }
        }

        List<Inscripcion> inscripcionesActivas = inscripcionRepository.findInscripcionesActivasConDetalle(EstadoInscripcion.ACTIVA);
        List<Pago> todosLosPagos = pagoRepository.findAll();

        for (Inscripcion inscripcion : inscripcionesActivas) {
            if (inscripcionesConPago.contains(inscripcion.getId()) || esCursoVerano(inscripcion)) {
                continue;
            }
            OfertaCurso oferta = WorkshopBillingUtils.extractOferta(inscripcion);
            boolean cobraInscripcion = WorkshopBillingUtils.cobraInscripcion(oferta);
            boolean tieneInscripcionPagada = todosLosPagos.stream()
                    .anyMatch(p -> p.getInscripcion() != null
                            && p.getInscripcion().getId().equals(inscripcion.getId())
                            && p.getTipoPago() == TipoPago.INSCRIPCION
                            && p.getEstado() == EstadoPago.PAGADO);

            if (cobraInscripcion && !tieneInscripcionPagada) {
                LocalDate fechaInsc = inscripcion.getFechaInscripcion() != null ? inscripcion.getFechaInscripcion() : hoy;
                LocalDate fechaLimite = fechaInsc.plusDays(7);
                if (hoy.isAfter(fechaLimite)) {
                    if (enviarCorreoInscripcionRetrasada(inscripcion, fechaLimite)) {
                        enviados++;
                    }
                }
                continue;
            }

            long paidMensualidades = todosLosPagos.stream()
                    .filter(p -> p.getInscripcion() != null
                            && p.getInscripcion().getId().equals(inscripcion.getId())
                            && p.getTipoPago() == TipoPago.MENSUALIDAD
                            && p.getEstado() == EstadoPago.PAGADO)
                    .count();
            int elapsedMensualidades = WorkshopBillingUtils.calcularMensualidadesTranscurridas(inscripcion, hoy);
            if (paidMensualidades < elapsedMensualidades) {
                int mesesAtrasados = (int) (elapsedMensualidades - paidMensualidades);
                double monto = mesesAtrasados * WorkshopBillingUtils.costoMensualidad(oferta);
                if (enviarCorreoMensualidadRetrasada(inscripcion, mesesAtrasados, monto)) {
                    enviados++;
                }
            }
        }

        return enviados;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> procesarNotificacionesAutomaticas(int diasAnticipacion) {
        int dias = diasAnticipacion > 0 ? diasAnticipacion : 7;
        int retrasados = notificarPagosRetrasados();
        int porVencer = notificarPagosPorVencer(dias);
        int total = retrasados + porVencer;

        return Map.of(
                "totalNotificacionesEnviadas", total,
                "pagosRetrasadosNotificados", retrasados,
                "pagosPorVencerNotificados", porVencer,
                "diasAnticipacionConfigurados", dias
        );
    }

    @Override
    @Transactional(readOnly = true)
    public boolean notificarPago(Long pagoId) {
        Pago pago = pagoRepository.findByIdConDetalle(pagoId)
                .orElseGet(() -> pagoRepository.findById(pagoId)
                        .orElseThrow(() -> new ResourceNotFoundException("Pago no encontrado con ID: " + pagoId)));

        if (pago.getEstado() == EstadoPago.PAGADO) {
            throw new IllegalArgumentException("El pago con ID " + pagoId + " ya se encuentra cubierto (PAGADO). Solo se pueden notificar pagos pendientes o vencidos.");
        }

        LocalDate hoy = LocalDate.now();
        boolean isRetrasado = pago.getEstado() == EstadoPago.VENCIDO ||
                (pago.getFechaVencimiento() != null && pago.getFechaVencimiento().isBefore(hoy));

        if (isRetrasado) {
            return enviarCorreoPagoRetrasado(pago);
        } else {
            return enviarCorreoPagoPorVencer(pago, 7);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public boolean notificarInscripcion(Long inscripcionId) {
        Inscripcion inscripcion = inscripcionRepository.findByIdConDetalle(inscripcionId)
                .orElseGet(() -> inscripcionRepository.findById(inscripcionId)
                        .orElseThrow(() -> new ResourceNotFoundException("Inscripción no encontrada con ID: " + inscripcionId)));

        if (inscripcion.getAlumno() == null || inscripcion.getAlumno().getPersona() == null) {
            throw new IllegalArgumentException("La inscripción no cuenta con datos de persona o alumno asociados.");
        }
        Persona persona = inscripcion.getAlumno().getPersona();
        String correo = persona.getCorreo();
        if (correo == null || correo.trim().isBlank()) {
            log.warn("El alumno {} no cuenta con un correo registrado para enviar notificación.", obtenerNombreCompleto(persona));
            return false;
        }

        List<Pago> pagos = pagoRepository.findByInscripcion(inscripcion);
        LocalDate hoy = LocalDate.now();

        if (esCursoVerano(inscripcion)) {
            boolean pagadoVerano = pagos.stream().anyMatch(p ->
                    (p.getTipoPago() == TipoPago.CURSO_VERANO || p.getTipoPago() == TipoPago.INSCRIPCION || (p.getMonto() != null && p.getMonto() > 0))
                            && p.getEstado() == EstadoPago.PAGADO);
            if (pagadoVerano) {
                throw new IllegalArgumentException("La cuota de verano para esta inscripción ya se encuentra pagada.");
            }
            return enviarCorreoVeranoPendiente(inscripcion);
        }

        OfertaCurso oferta = WorkshopBillingUtils.extractOferta(inscripcion);
        boolean cobraInscripcion = WorkshopBillingUtils.cobraInscripcion(oferta);
        double costoMensualidad = WorkshopBillingUtils.costoMensualidad(oferta);

        boolean tieneInscripcionPagada = pagos.stream()
                .anyMatch(p -> p.getTipoPago() == TipoPago.INSCRIPCION && p.getEstado() == EstadoPago.PAGADO);

        if (cobraInscripcion && !tieneInscripcionPagada) {
            LocalDate fechaInsc = inscripcion.getFechaInscripcion() != null ? inscripcion.getFechaInscripcion() : hoy;
            LocalDate fechaLimite = fechaInsc.plusDays(7);
            if (hoy.isAfter(fechaLimite)) {
                return enviarCorreoInscripcionRetrasada(inscripcion, fechaLimite);
            } else {
                return enviarCorreoInscripcionPorVencer(inscripcion, fechaLimite);
            }
        }

        Optional<Pago> pagoPendiente = pagos.stream()
                .filter(p -> p.getEstado() == EstadoPago.VENCIDO || p.getEstado() == EstadoPago.PENDIENTE)
                .min(Comparator.comparing(p -> p.getFechaVencimiento() != null ? p.getFechaVencimiento() : LocalDate.MAX));

        if (pagoPendiente.isPresent()) {
            Pago p = pagoPendiente.get();
            boolean isRetrasado = p.getEstado() == EstadoPago.VENCIDO ||
                    (p.getFechaVencimiento() != null && p.getFechaVencimiento().isBefore(hoy));
            if (isRetrasado) {
                return enviarCorreoPagoRetrasado(p);
            } else {
                return enviarCorreoPagoPorVencer(p, 7);
            }
        }

        long paidMensualidades = pagos.stream()
                .filter(p -> p.getTipoPago() == TipoPago.MENSUALIDAD && p.getEstado() == EstadoPago.PAGADO)
                .count();

        int totalMensualidades = WorkshopBillingUtils.calcularTotalMensualidades(oferta);
        if (paidMensualidades >= totalMensualidades) {
            throw new IllegalArgumentException("Todas las mensualidades de este taller ya se encuentran cubiertas.");
        }

        int elapsedMensualidades = WorkshopBillingUtils.calcularMensualidadesTranscurridas(inscripcion, hoy);

        if (paidMensualidades < elapsedMensualidades) {
            int mesesAtrasados = (int) (elapsedMensualidades - paidMensualidades);
            double monto = mesesAtrasados * costoMensualidad;
            return enviarCorreoMensualidadRetrasada(inscripcion, mesesAtrasados, monto);
        } else {
            LocalDate nextDueDate = WorkshopBillingUtils.calcularSiguienteVencimientoMensualidad(inscripcion, paidMensualidades);
            return enviarCorreoMensualidadPorVencer(inscripcion, nextDueDate, costoMensualidad);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public boolean notificarConfirmacionPago(Long pagoId) {
        Pago pago = pagoRepository.findByIdConDetalle(pagoId)
                .orElseGet(() -> pagoRepository.findById(pagoId)
                        .orElseThrow(() -> new ResourceNotFoundException("Pago no encontrado con ID: " + pagoId)));
        PaymentConfirmationEmailData data = construirDatosConfirmacion(pago);
        if (data == null) {
            return false;
        }
        return notificarConfirmacionPago(data);
    }

    @Override
    public boolean notificarConfirmacionPago(PaymentConfirmationEmailData data) {
        if (data == null || data.recipientEmail() == null || data.recipientEmail().trim().isBlank()) {
            log.debug("Confirmación de pago omitida: el alumno no tiene correo electrónico registrado (Pago ID: {}).",
                    data != null ? data.pagoId() : null);
            return false;
        }

        EmailTemplateConfig config = emailTemplateConfigService.obtenerConfiguracionEfectiva();
        String institutionName = config.getInstitutionName();
        String asunto = "Confirmación de Pago - " + institutionName;

        String folio = formatFolio(data.pagoId(), data.referencia(), data.fechaPago());
        String metodoPago = formatMetodoPago(data.metodoPago());
        String periodo = (data.periodo() != null && !data.periodo().isBlank()) ? data.periodo().trim() : "N/A";

        EmailContentModel.EmailContentModelBuilder builder = EmailContentModel.builder()
                .bannerTitle("Comprobante y Confirmación de Pago")
                .statusBadge("PAGO CONFIRMADO")
                .tone(EmailTone.SUCCESS)
                .recipientName(data.recipientName())
                .introMessage("Gracias por tu pago. Confirmamos que hemos registrado satisfactoriamente tu aportación en el sistema administrativo de " + institutionName + ".")
                .highlightLabel("Monto Pagado")
                .highlightValue(formatMxn(data.monto()))
                .detailRow(new EmailDetailRow("Concepto", formatTipoPago(data.tipoPago())))
                .detailRow(new EmailDetailRow("Taller / Grupo", data.tallerNombre()))
                .detailRow(new EmailDetailRow("Periodo", periodo))
                .detailRow(new EmailDetailRow("Fecha y hora de registro", formatDateTime(data.fechaHoraRegistro())))
                .detailRow(new EmailDetailRow("Fecha de pago", formatDate(data.fechaPago(), formatDate(LocalDate.now(), "-"))))
                .detailRow(new EmailDetailRow("Folio / Referencia", folio))
                .detailRow(new EmailDetailRow("Método de pago", metodoPago));

        if (data.matricula() != null && !data.matricula().isBlank()) {
            builder.detailRow(new EmailDetailRow("Matrícula del alumno", data.matricula().trim()));
        }

        builder.closingNote("Puedes consultar el historial de tus pagos y el estado de tus inscripciones en cualquier momento desde tu Portal del Alumno. "
                + "Si requieres alguna aclaración o recibo sellado adicional, acude directamente al área administrativa.");

        return despacharCorreoHtml(data.recipientEmail(), asunto, builder.build(), config, data.pagoId());
    }

    @Override
    @Async(AsyncConfig.EMAIL_TASK_EXECUTOR)
    public void notificarConfirmacionPagoAsync(PaymentConfirmationEmailData data) {
        try {
            notificarConfirmacionPago(data);
        } catch (Exception ex) {
            log.error("Error inesperado al enviar correo asíncrono de confirmación de pago (Pago ID: {}): {}",
                    data != null ? data.pagoId() : null, ex.getMessage(), ex);
        }
    }

    private PaymentConfirmationEmailData construirDatosConfirmacion(Pago pago) {
        if (pago == null || pago.getInscripcion() == null || pago.getInscripcion().getAlumno() == null) {
            return null;
        }
        Alumno alumno = pago.getInscripcion().getAlumno();
        Persona persona = alumno.getPersona();
        if (persona == null || persona.getCorreo() == null || persona.getCorreo().trim().isBlank()) {
            return null;
        }
        return PaymentConfirmationEmailData.builder()
                .pagoId(pago.getId())
                .recipientEmail(persona.getCorreo().trim())
                .recipientName(obtenerNombreCompleto(persona))
                .matricula(alumno.getMatricula())
                .tallerNombre(obtenerNombreTaller(pago.getInscripcion()))
                .tipoPago(pago.getTipoPago())
                .periodo(pago.getPeriodo())
                .monto(pago.getMonto())
                .fechaPago(pago.getFechaPago() != null ? pago.getFechaPago() : LocalDate.now())
                .fechaHoraRegistro(pago.getUpdatedAt() != null ? pago.getUpdatedAt() : LocalDateTime.now())
                .referencia(pago.getReferencia())
                .metodoPago(pago.getMetodoPago())
                .build();
    }

    private boolean enviarCorreoPagoRetrasado(Pago pago) {
        if (pago.getInscripcion() == null || pago.getInscripcion().getAlumno() == null) return false;
        Persona persona = pago.getInscripcion().getAlumno().getPersona();
        if (persona == null) return false;
        String correo = persona.getCorreo();
        if (correo == null || correo.trim().isBlank()) return false;

        EmailTemplateConfig config = emailTemplateConfigService.obtenerConfiguracionEfectiva();
        String nombreCompleto = obtenerNombreCompleto(persona);
        String taller = obtenerNombreTaller(pago.getInscripcion());
        String periodo = pago.getPeriodo() != null && !pago.getPeriodo().isBlank() ? pago.getPeriodo() : "N/A";
        String vencimiento = formatDate(pago.getFechaVencimiento(), "Vencido");
        String folio = formatFolio(pago.getId(), pago.getReferencia(), pago.getFechaVencimiento());
        double monto = pago.getMonto() != null ? pago.getMonto() : 0.0;

        String asunto = "Aviso Urgente: Pago retrasado - " + config.getInstitutionName();
        EmailContentModel model = EmailContentModel.builder()
                .bannerTitle("Aviso de Pago Retrasado")
                .statusBadge("PAGO RETRASADO")
                .tone(EmailTone.DANGER)
                .recipientName(nombreCompleto)
                .introMessage("Te informamos que en el Sistema de Gestión Escolar y Cultural se registra un pago con fecha de vencimiento vencida que requiere regularización.")
                .highlightLabel("Monto a Regularizar")
                .highlightValue(formatMxn(monto))
                .detailRow(new EmailDetailRow("Taller / Grupo", taller))
                .detailRow(new EmailDetailRow("Concepto", formatTipoPago(pago.getTipoPago())))
                .detailRow(new EmailDetailRow("Periodo", periodo))
                .detailRow(new EmailDetailRow("Fecha límite de pago", vencimiento + " (Vencido)"))
                .detailRow(new EmailDetailRow("Folio / Referencia", folio))
                .detailRow(new EmailDetailRow("Estado actual", "RETRASADO / ADEUDO"))
                .closingNote("Te solicitamos acudir a las oficinas administrativas de " + config.getInstitutionName()
                        + " para realizar tu pago a la brevedad y mantener regular tu inscripción.")
                .build();

        return despacharCorreoHtml(correo, asunto, model, config, pago.getId());
    }

    private boolean enviarCorreoPagoPorVencer(Pago pago, int dias) {
        if (pago.getInscripcion() == null || pago.getInscripcion().getAlumno() == null) return false;
        Persona persona = pago.getInscripcion().getAlumno().getPersona();
        if (persona == null) return false;
        String correo = persona.getCorreo();
        if (correo == null || correo.trim().isBlank()) return false;

        EmailTemplateConfig config = emailTemplateConfigService.obtenerConfiguracionEfectiva();
        String nombreCompleto = obtenerNombreCompleto(persona);
        String taller = obtenerNombreTaller(pago.getInscripcion());
        String periodo = pago.getPeriodo() != null && !pago.getPeriodo().isBlank() ? pago.getPeriodo() : "N/A";
        String vencimiento = formatDate(pago.getFechaVencimiento(), "Próximo");
        String folio = formatFolio(pago.getId(), pago.getReferencia(), pago.getFechaVencimiento());
        double monto = pago.getMonto() != null ? pago.getMonto() : 0.0;

        String asunto = String.format("Recordatorio: Tu pago está próximo a vencer (%d días) - %s", dias, config.getInstitutionName());
        EmailContentModel model = EmailContentModel.builder()
                .bannerTitle("Recordatorio de Pago Próximo a Vencer")
                .statusBadge("PRÓXIMO A VENCER")
                .tone(EmailTone.WARNING)
                .recipientName(nombreCompleto)
                .introMessage("Te enviamos un cordial recordatorio de que tu pago correspondiente al taller cultural se encuentra próximo a su fecha límite.")
                .highlightLabel("Monto a Pagar")
                .highlightValue(formatMxn(monto))
                .detailRow(new EmailDetailRow("Taller / Grupo", taller))
                .detailRow(new EmailDetailRow("Concepto", formatTipoPago(pago.getTipoPago())))
                .detailRow(new EmailDetailRow("Periodo", periodo))
                .detailRow(new EmailDetailRow("Fecha límite de pago", vencimiento))
                .detailRow(new EmailDetailRow("Folio / Referencia", folio))
                .detailRow(new EmailDetailRow("Estado", "PENDIENTE"))
                .closingNote("Te recomendamos acudir con anticipación a las oficinas administrativas de " + config.getInstitutionName()
                        + " para realizar tu aportación antes del vencimiento y evitar recargos.")
                .build();

        return despacharCorreoHtml(correo, asunto, model, config, pago.getId());
    }

    private boolean enviarCorreoInscripcionRetrasada(Inscripcion inscripcion, LocalDate fechaLimite) {
        if (inscripcion.getAlumno() == null || inscripcion.getAlumno().getPersona() == null) return false;
        Persona persona = inscripcion.getAlumno().getPersona();
        String correo = persona.getCorreo();
        if (correo == null || correo.trim().isBlank()) return false;

        EmailTemplateConfig config = emailTemplateConfigService.obtenerConfiguracionEfectiva();
        String nombreCompleto = obtenerNombreCompleto(persona);
        String taller = obtenerNombreTaller(inscripcion);

        double costoInscripcion = WorkshopBillingUtils.costoInscripcion(WorkshopBillingUtils.extractOferta(inscripcion));
        String asunto = "Aviso Urgente: Pago de inscripción pendiente y retrasado - " + config.getInstitutionName();
        EmailContentModel model = EmailContentModel.builder()
                .bannerTitle("Aviso de Inscripción con Pago Retrasado")
                .statusBadge("PAGO RETRASADO")
                .tone(EmailTone.DANGER)
                .recipientName(nombreCompleto)
                .introMessage("Te notificamos que el pago de la cuota de inscripción correspondiente a tu ingreso al taller cultural excedió el plazo reglamentario.")
                .highlightLabel("Monto Pendiente")
                .highlightValue(formatMxn(costoInscripcion))
                .detailRow(new EmailDetailRow("Taller / Grupo", taller))
                .detailRow(new EmailDetailRow("Concepto", "Cuota de Inscripción Oficial"))
                .detailRow(new EmailDetailRow("Plazo límite reglamentario", formatDate(fechaLimite, "Vencido") + " (Vencido)"))
                .detailRow(new EmailDetailRow("Referencia de inscripción", "INSC-" + inscripcion.getId()))
                .detailRow(new EmailDetailRow("Estado", "RETRASADO / PENDIENTE"))
                .closingNote("Para garantizar la permanencia de tu lugar en el taller, acude a la brevedad al área administrativa de "
                        + config.getInstitutionName() + " para cubrir el importe correspondiente.")
                .build();

        return despacharCorreoHtml(correo, asunto, model, config, null);
    }

    private boolean enviarCorreoInscripcionPorVencer(Inscripcion inscripcion, LocalDate fechaLimite) {
        if (inscripcion.getAlumno() == null || inscripcion.getAlumno().getPersona() == null) return false;
        Persona persona = inscripcion.getAlumno().getPersona();
        String correo = persona.getCorreo();
        if (correo == null || correo.trim().isBlank()) return false;

        EmailTemplateConfig config = emailTemplateConfigService.obtenerConfiguracionEfectiva();
        String nombreCompleto = obtenerNombreCompleto(persona);
        String taller = obtenerNombreTaller(inscripcion);

        double costoInscripcion = WorkshopBillingUtils.costoInscripcion(WorkshopBillingUtils.extractOferta(inscripcion));
        String asunto = "Recordatorio: Cuota de inscripción próxima a vencer - " + config.getInstitutionName();
        EmailContentModel model = EmailContentModel.builder()
                .bannerTitle("Recordatorio de Cuota de Inscripción")
                .statusBadge("PRÓXIMO A VENCER")
                .tone(EmailTone.WARNING)
                .recipientName(nombreCompleto)
                .introMessage("Te recordamos que se encuentra pendiente el pago de la cuota de inscripción correspondiente a tu taller cultural.")
                .highlightLabel("Monto a Pagar")
                .highlightValue(formatMxn(costoInscripcion))
                .detailRow(new EmailDetailRow("Taller / Grupo", taller))
                .detailRow(new EmailDetailRow("Concepto", "Cuota de Inscripción Oficial"))
                .detailRow(new EmailDetailRow("Fecha límite de pago", formatDate(fechaLimite, "Próximo") + " (Plazo de 1 semana)"))
                .detailRow(new EmailDetailRow("Referencia de inscripción", "INSC-" + inscripcion.getId()))
                .detailRow(new EmailDetailRow("Estado", "PENDIENTE"))
                .closingNote("Te invitamos a acudir a las oficinas de " + config.getInstitutionName()
                        + " para realizar tu pago oportunamente y validar tu inscripción.")
                .build();

        return despacharCorreoHtml(correo, asunto, model, config, null);
    }

    private boolean enviarCorreoMensualidadRetrasada(Inscripcion inscripcion, int mesesAtrasados, double monto) {
        if (inscripcion.getAlumno() == null || inscripcion.getAlumno().getPersona() == null) return false;
        Persona persona = inscripcion.getAlumno().getPersona();
        String correo = persona.getCorreo();
        if (correo == null || correo.trim().isBlank()) return false;

        EmailTemplateConfig config = emailTemplateConfigService.obtenerConfiguracionEfectiva();
        String nombreCompleto = obtenerNombreCompleto(persona);
        String taller = obtenerNombreTaller(inscripcion);
        String unidadMes = mesesAtrasados == 1 ? "mes" : "meses";

        String asunto = "Aviso Urgente: Pago de mensualidad retrasado - " + config.getInstitutionName();
        EmailContentModel model = EmailContentModel.builder()
                .bannerTitle("Aviso de Mensualidad Retrasada")
                .statusBadge("PAGO RETRASADO")
                .tone(EmailTone.DANGER)
                .recipientName(nombreCompleto)
                .introMessage("Te informamos que en el sistema escolar se registran mensualidades pendientes con atraso correspondientes a tu taller cultural.")
                .highlightLabel("Monto Acumulado a Regularizar")
                .highlightValue(formatMxn(monto))
                .detailRow(new EmailDetailRow("Taller / Grupo", taller))
                .detailRow(new EmailDetailRow("Concepto", "Mensualidad de Taller Cultural"))
                .detailRow(new EmailDetailRow("Periodo de atraso", mesesAtrasados + " " + unidadMes))
                .detailRow(new EmailDetailRow("Referencia de inscripción", "INSC-" + inscripcion.getId()))
                .detailRow(new EmailDetailRow("Estado actual", "RETRASADO / ADEUDO"))
                .closingNote("Te solicitamos acudir a las oficinas administrativas de " + config.getInstitutionName()
                        + " para regularizar tu adeudo y mantener vigente tu asistencia.")
                .build();

        return despacharCorreoHtml(correo, asunto, model, config, null);
    }

    private boolean enviarCorreoMensualidadPorVencer(Inscripcion inscripcion, LocalDate fechaLimite, double monto) {
        if (inscripcion.getAlumno() == null || inscripcion.getAlumno().getPersona() == null) return false;
        Persona persona = inscripcion.getAlumno().getPersona();
        String correo = persona.getCorreo();
        if (correo == null || correo.trim().isBlank()) return false;

        EmailTemplateConfig config = emailTemplateConfigService.obtenerConfiguracionEfectiva();
        String nombreCompleto = obtenerNombreCompleto(persona);
        String taller = obtenerNombreTaller(inscripcion);

        String asunto = "Recordatorio: Cuota mensual próxima a vencer - " + config.getInstitutionName();
        EmailContentModel model = EmailContentModel.builder()
                .bannerTitle("Recordatorio de Cuota Mensual")
                .statusBadge("PRÓXIMO A VENCER")
                .tone(EmailTone.WARNING)
                .recipientName(nombreCompleto)
                .introMessage("Te recordamos cordialmente que tu siguiente cuota mensual de taller cultural está próxima a su fecha de corte.")
                .highlightLabel("Monto a Pagar")
                .highlightValue(formatMxn(monto))
                .detailRow(new EmailDetailRow("Taller / Grupo", taller))
                .detailRow(new EmailDetailRow("Concepto", "Mensualidad de Taller Cultural"))
                .detailRow(new EmailDetailRow("Fecha estimada de vencimiento", formatDate(fechaLimite, "Próximo corte")))
                .detailRow(new EmailDetailRow("Referencia de inscripción", "INSC-" + inscripcion.getId()))
                .detailRow(new EmailDetailRow("Estado", "PENDIENTE"))
                .closingNote("Te invitamos a acudir a las oficinas de " + config.getInstitutionName()
                        + " para realizar tu aportación antes de la fecha de vencimiento.")
                .build();

        return despacharCorreoHtml(correo, asunto, model, config, null);
    }

    private boolean enviarCorreoVeranoPendiente(Inscripcion inscripcion) {
        if (inscripcion.getAlumno() == null || inscripcion.getAlumno().getPersona() == null) return false;
        Persona persona = inscripcion.getAlumno().getPersona();
        String correo = persona.getCorreo();
        if (correo == null || correo.trim().isBlank()) return false;

        EmailTemplateConfig config = emailTemplateConfigService.obtenerConfiguracionEfectiva();
        String nombreCompleto = obtenerNombreCompleto(persona);
        String taller = obtenerNombreTaller(inscripcion);

        String asunto = "Recordatorio: Cuota de Curso de Verano pendiente - " + config.getInstitutionName();
        EmailContentModel model = EmailContentModel.builder()
                .bannerTitle("Aviso de Pago Pendiente - Curso de Verano")
                .statusBadge("PAGO PENDIENTE")
                .tone(EmailTone.WARNING)
                .recipientName(nombreCompleto)
                .introMessage("Te recordamos que se encuentra pendiente el pago de la aportación correspondiente a tu inscripción en el Curso de Verano.")
                .detailRow(new EmailDetailRow("Taller / Grupo", taller))
                .detailRow(new EmailDetailRow("Concepto", "Curso de Verano (Cuota Única)"))
                .detailRow(new EmailDetailRow("Referencia de inscripción", "INSC-" + inscripcion.getId()))
                .detailRow(new EmailDetailRow("Estado", "PENDIENTE"))
                .closingNote("Te solicitamos acudir a las oficinas administrativas de " + config.getInstitutionName()
                        + " para registrar tu aportación y confirmar tu participación.")
                .build();

        return despacharCorreoHtml(correo, asunto, model, config, null);
    }

    private LocalDate obtenerFechaInicio(Inscripcion inscripcion) {
        if (inscripcion.getGrupo() != null && inscripcion.getGrupo().getOferta() != null
                && inscripcion.getGrupo().getOferta().getFechaInicio() != null) {
            return inscripcion.getGrupo().getOferta().getFechaInicio();
        }
        return inscripcion.getFechaInscripcion() != null ? inscripcion.getFechaInscripcion() : LocalDate.now();
    }

    private boolean esCursoVerano(Inscripcion inscripcion) {
        if (inscripcion == null || inscripcion.getGrupo() == null) return false;
        Grupo g = inscripcion.getGrupo();
        String grupoNombre = g.getNombreGrupo() != null ? g.getNombreGrupo().toLowerCase() : "";
        String ofertaTipo = (g.getOferta() != null && g.getOferta().getTipo() != null)
                ? g.getOferta().getTipo().toLowerCase() : "";
        String cursoNombre = (g.getOferta() != null && g.getOferta().getCurso() != null && g.getOferta().getCurso().getNombre() != null)
                ? g.getOferta().getCurso().getNombre().toLowerCase() : "";
        return grupoNombre.contains("verano") || ofertaTipo.contains("verano") || cursoNombre.contains("verano");
    }

    private String obtenerNombreCompleto(Persona persona) {
        return (persona.getNombre() + " " + persona.getApellidoPaterno() +
                (persona.getApellidoMaterno() != null && !persona.getApellidoMaterno().isBlank()
                        ? " " + persona.getApellidoMaterno() : "")).trim();
    }

    private String obtenerNombreTaller(Inscripcion inscripcion) {
        if (inscripcion == null || inscripcion.getGrupo() == null) return "Taller Cultural";
        Grupo g = inscripcion.getGrupo();
        if (g.getOferta() != null && g.getOferta().getCurso() != null) {
            return g.getOferta().getCurso().getNombre() + " - " + g.getNombreGrupo();
        }
        return g.getNombreGrupo();
    }

    private String formatMxn(Double amount) {
        double safe = amount != null ? amount : 0.0;
        return String.format(Locale.US, "$%,.2f MXN", safe);
    }

    private String formatDate(LocalDate date, String fallback) {
        return date != null ? date.format(DATE_FORMATTER) : fallback;
    }

    private String formatDateTime(LocalDateTime dateTime) {
        LocalDateTime effective = dateTime != null ? dateTime : LocalDateTime.now();
        return effective.format(DATE_TIME_FORMATTER) + " hrs";
    }

    private String formatTipoPago(TipoPago tipoPago) {
        if (tipoPago == null) {
            return "Aportación Cultural";
        }
        return switch (tipoPago) {
            case INSCRIPCION -> "Cuota de Inscripción";
            case MENSUALIDAD -> "Mensualidad de Taller";
            case RECARGO -> "Recargo Administrativo";
            case CURSO_VERANO -> "Curso de Verano";
        };
    }

    private String formatFolio(Long pagoId, String referencia, LocalDate fechaBase) {
        if (referencia != null && !referencia.isBlank()) {
            return referencia.trim();
        }
        int year = fechaBase != null ? fechaBase.getYear() : LocalDate.now().getYear();
        long numericId = pagoId != null ? pagoId : 0L;
        return String.format("PAG-%d-%06d", year, numericId);
    }

    private String formatMetodoPago(String metodoPago) {
        return (metodoPago != null && !metodoPago.isBlank()) ? metodoPago.trim() : "Efectivo / Ventanilla";
    }

    private boolean despacharCorreoHtml(
            String correo,
            String asunto,
            EmailContentModel model,
            EmailTemplateConfig config,
            Long pagoId) {
        try {
            String htmlBody = emailTemplateRenderer.renderHtml(model, config);
            String plainText = emailTemplateRenderer.renderPlainText(model, config);
            emailNotificationPort.sendHtml(correo.trim(), asunto, htmlBody, plainText);
            log.info("Notificación HTML de pago enviada exitosamente a {} (Pago ID / Ref: {})", correo, pagoId);
            return true;
        } catch (Exception ex) {
            log.warn("No se pudo enviar la notificación de pago por correo a {} (Pago ID / Ref: {}): {}",
                    correo, pagoId, ex.getMessage());
            return false;
        }
    }

    @Override
    public Map<String, Object> enviarCorreoPrueba(String destinatario) {
        String correo = destinatario != null ? destinatario.trim() : "";
        if (correo.isBlank()) {
            return Map.of(
                    "exito", false,
                    "error", "El correo destinatario no puede estar vacío."
            );
        }

        EmailTemplateConfig config = emailTemplateConfigService.obtenerConfiguracionEfectiva();
        String asunto = "Aviso de Adeudo (Prueba) - " + config.getInstitutionName();
        EmailContentModel model = EmailContentModel.builder()
                .bannerTitle("Aviso de Pago Pendiente (Prueba)")
                .statusBadge("PRUEBA DE NOTIFICACIÓN")
                .tone(EmailTone.WARNING)
                .recipientName("Alumno(a) de Prueba")
                .introMessage("Este es un mensaje de prueba emitido por el Sistema de Notificaciones de " + config.getInstitutionName() + ".")
                .highlightLabel("Monto de Ejemplo")
                .highlightValue(formatMxn(350.0))
                .detailRow(new EmailDetailRow("Concepto", "Colegiatura Mensual (Prueba de Notificación)"))
                .detailRow(new EmailDetailRow("Taller / Grupo", "Artes Plásticas y Visuales"))
                .detailRow(new EmailDetailRow("Estilo de plantilla", config.getTemplateStyle().name()))
                .detailRow(new EmailDetailRow("Estado", "VENCIDO"))
                .closingNote("Si recibes este correo con formato HTML institucional, significa que el servicio SMTP y el motor de plantillas de "
                        + config.getInstitutionName() + " están operando correctamente.")
                .build();

        try {
            String htmlBody = emailTemplateRenderer.renderHtml(model, config);
            String plainText = emailTemplateRenderer.renderPlainText(model, config);
            emailNotificationPort.sendHtml(correo, asunto, htmlBody, plainText);
            log.info("Correo HTML de prueba de adeudo enviado exitosamente a {}", correo);
            return Map.of("exito", true, "destinatario", correo, "asunto", asunto, "mensaje", "Correo enviado exitosamente.");
        } catch (Exception ex) {
            log.error("Fallo al enviar correo de prueba a {}: {}", correo, ex.getMessage(), ex);
            return Map.of("exito", false, "destinatario", correo, "asunto", asunto, "error", ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName());
        }
    }
}
