package CasaCulturaAPI.feature.pagos.controller;

import CasaCulturaAPI.feature.pagos.service.PagoNotificationService;
import CasaCulturaAPI.shared.dto.ApiResponse;
import CasaCulturaAPI.util.Constants;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping(Constants.API + "/pagos")
@RequiredArgsConstructor
public class PagoNotificationController {
    private final PagoNotificationService notificationService;

    @PostMapping("/notificar-vencimientos")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> notificarVencimientos(
            @RequestParam(name = "dias", defaultValue = "7") int dias) {
        int totalEnviados = notificationService.notificarPagosPorVencer(dias);
        return ResponseEntity.ok(new ApiResponse<>(
                true,
                "Se enviaron los recordatorios de pagos próximos a vencer (" + dias + " días de anticipación).",
                Map.of("notificacionesEnviadas", totalEnviados, "diasAnticipacion", dias)
        ));
    }

    @PostMapping("/notificar-retrasados")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> notificarRetrasados() {
        int totalEnviados = notificationService.notificarPagosRetrasados();
        return ResponseEntity.ok(new ApiResponse<>(
                true,
                "Se procesaron y enviaron los avisos de pagos retrasados y cuotas de inscripción vencidas.",
                Map.of("notificacionesRetrasadosEnviadas", totalEnviados)
        ));
    }

    @PostMapping("/notificar-automatico")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> notificarAutomatico(
            @RequestParam(name = "dias", defaultValue = "7") int dias) {
        Map<String, Object> resultado = notificationService.procesarNotificacionesAutomaticas(dias);
        return ResponseEntity.ok(new ApiResponse<>(
                true,
                "Proceso automático de notificaciones por correo ejecutado exitosamente.",
                resultado
        ));
    }

    @PostMapping("/{id}/notificar")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> notificarPagoIndividual(@PathVariable Long id) {
        boolean enviado = notificationService.notificarPago(id);
        return ResponseEntity.ok(new ApiResponse<>(
                true,
                enviado ? "Notificación enviada al alumno por correo electrónico." : "No se pudo enviar el correo (verifique dirección registrada del alumno).",
                Map.of("pagoId", id, "enviado", enviado)
        ));
    }

    @PostMapping("/inscripciones/{inscripcionId}/notificar")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> notificarInscripcionIndividual(@PathVariable Long inscripcionId) {
        boolean enviado = notificationService.notificarInscripcion(inscripcionId);
        return ResponseEntity.ok(new ApiResponse<>(
                true,
                enviado ? "Notificación enviada al alumno por correo electrónico." : "No se pudo enviar el correo (verifique dirección registrada del alumno).",
                Map.of("inscripcionId", inscripcionId, "enviado", enviado)
        ));
    }

    @PostMapping("/test-email")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<?>> testEmail(@RequestParam(name = "correo") String correo) {
        Map<String, Object> resultado = notificationService.enviarCorreoPrueba(correo);
        boolean exito = Boolean.TRUE.equals(resultado.get("exito"));
        return ResponseEntity.ok(new ApiResponse<>(
                exito,
                exito ? "Correo de prueba enviado con éxito." : "Error al intentar enviar el correo de prueba.",
                resultado
        ));
    }
}
