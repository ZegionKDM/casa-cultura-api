package CasaCulturaAPI.feature.pagos.service;

import CasaCulturaAPI.feature.pagos.dto.PaymentConfirmationEmailData;

import java.util.Map;

public interface PagoNotificationService {
    int notificarPagosPorVencer(int diasAnticipacion);
    int notificarPagosRetrasados();
    Map<String, Object> procesarNotificacionesAutomaticas(int diasAnticipacion);
    boolean notificarPago(Long pagoId);
    boolean notificarInscripcion(Long inscripcionId);
    Map<String, Object> enviarCorreoPrueba(String destinatario);
    boolean notificarConfirmacionPago(Long pagoId);
    boolean notificarConfirmacionPago(PaymentConfirmationEmailData data);
    void notificarConfirmacionPagoAsync(PaymentConfirmationEmailData data);
}
