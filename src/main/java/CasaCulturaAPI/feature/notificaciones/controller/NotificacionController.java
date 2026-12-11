package CasaCulturaAPI.feature.notificaciones.controller;

import CasaCulturaAPI.feature.notificaciones.dto.NotificacionDto;
import CasaCulturaAPI.feature.notificaciones.service.NotificacionService;
import CasaCulturaAPI.shared.dto.ApiResponse;
import CasaCulturaAPI.util.Constants;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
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
    public ResponseEntity<ApiResponse<List<NotificacionDto>>> obtenerNotificaciones(Authentication auth) {
        boolean soloSupervisor = isSupervisorOnly(auth);
        List<NotificacionDto> notificaciones = notificacionService.obtenerNotificacionesActivas(soloSupervisor);
        return ResponseEntity.ok(new ApiResponse<>(true, "Notificaciones obtenidas correctamente.", notificaciones));
    }

    @PostMapping("/{clave}/liberar")
    public ResponseEntity<ApiResponse<Map<String, String>>> liberarNotificacion(
            @PathVariable String clave,
            Authentication auth) {
        boolean soloSupervisor = isSupervisorOnly(auth);
        notificacionService.liberarNotificacion(clave, null, soloSupervisor);
        return ResponseEntity.ok(new ApiResponse<>(true, "Notificación liberada exitosamente.", Map.of("clave", clave)));
    }

    @PostMapping("/liberar-todas")
    public ResponseEntity<ApiResponse<Map<String, String>>> liberarTodas(Authentication auth) {
        boolean soloSupervisor = isSupervisorOnly(auth);
        notificacionService.liberarTodas(null, soloSupervisor);
        return ResponseEntity.ok(new ApiResponse<>(true, "Todas las notificaciones han sido liberadas.", Map.of("estado", "LIBERADAS")));
    }

    private boolean isSupervisorOnly(Authentication auth) {
        if (auth == null || auth.getAuthorities() == null) {
            return false;
        }
        boolean hasSuperAdmin = false;
        boolean hasSupervisor = false;
        for (GrantedAuthority authority : auth.getAuthorities()) {
            String role = authority.getAuthority();
            if ("ROLE_SUPER_ADMIN".equalsIgnoreCase(role) || "SUPER_ADMIN".equalsIgnoreCase(role)) {
                hasSuperAdmin = true;
            } else if ("ROLE_SUPERVISOR".equalsIgnoreCase(role) || "SUPERVISOR".equalsIgnoreCase(role)) {
                hasSupervisor = true;
            }
        }
        return hasSupervisor && !hasSuperAdmin;
    }
}
