package CasaCulturaAPI.feature.notificaciones.controller;

import CasaCulturaAPI.feature.notificaciones.dto.NotificacionDto;
import CasaCulturaAPI.feature.notificaciones.service.NotificacionService;
import CasaCulturaAPI.shared.dto.ApiResponse;
import CasaCulturaAPI.util.Constants;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping(Constants.API + "/notificaciones")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
public class NotificacionController {

    private final NotificacionService notificacionService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<NotificacionDto>>> obtenerNotificaciones() {
        List<NotificacionDto> notificaciones = notificacionService.obtenerNotificacionesActivas();
        return ResponseEntity.ok(new ApiResponse<>(true, "Notificaciones obtenidas correctamente.", notificaciones));
    }

    @PostMapping("/{clave}/liberar")
    public ResponseEntity<ApiResponse<Map<String, String>>> liberarNotificacion(
            @PathVariable String clave,
            Authentication auth) {
        notificacionService.liberarNotificacion(clave, null);
        return ResponseEntity.ok(new ApiResponse<>(true, "Notificación liberada exitosamente.", Map.of("clave", clave)));
    }

    @PostMapping("/liberar-todas")
    public ResponseEntity<ApiResponse<Map<String, String>>> liberarTodas(Authentication auth) {
        notificacionService.liberarTodas(null);
        return ResponseEntity.ok(new ApiResponse<>(true, "Todas las notificaciones han sido liberadas.", Map.of("estado", "LIBERADAS")));
    }
}
