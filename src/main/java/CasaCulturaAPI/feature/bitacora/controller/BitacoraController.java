package CasaCulturaAPI.feature.bitacora.controller;

import CasaCulturaAPI.feature.bitacora.dto.BitacoraEventoDto;
import CasaCulturaAPI.feature.bitacora.service.BitacoraService;
import CasaCulturaAPI.shared.dto.ApiResponse;
import CasaCulturaAPI.util.Constants;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping(Constants.API + "/bitacora")
@RequiredArgsConstructor
public class BitacoraController {

    private final BitacoraService bitacoraService;

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<List<BitacoraEventoDto>>> listar(
            @RequestParam(required = false) String modulo,
            @RequestParam(required = false) String accion,
            @RequestParam(required = false) String q
    ) {
        return ResponseEntity.ok(new ApiResponse<>(
                true,
                "Bitácora de actividad obtenida exitosamente.",
                bitacoraService.listarEventos(modulo, accion, q)
        ));
    }
}
