package CasaCulturaAPI.feature.configuracion.controller;

import CasaCulturaAPI.feature.configuracion.dto.ConfiguracionInstitucionalDto;
import CasaCulturaAPI.feature.configuracion.service.ConfiguracionInstitucionalService;
import CasaCulturaAPI.shared.dto.ApiResponse;
import CasaCulturaAPI.util.Constants;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping(Constants.API + "/configuracion/institucion")
@RequiredArgsConstructor
public class ConfiguracionInstitucionalController {

    private final ConfiguracionInstitucionalService service;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<ConfiguracionInstitucionalDto>> obtener() {
        return ResponseEntity.ok(new ApiResponse<>(
                true,
                "Datos de la institución obtenidos exitosamente.",
                service.obtener()
        ));
    }

    @PutMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<ConfiguracionInstitucionalDto>> actualizar(
            @Valid @RequestBody ConfiguracionInstitucionalDto dto) {
        return ResponseEntity.ok(new ApiResponse<>(
                true,
                "Datos de la institución actualizados exitosamente.",
                service.actualizar(dto)
        ));
    }

    @PostMapping(value = "/plantillas/{tipo}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<ConfiguracionInstitucionalDto>> subirPlantilla(
            @PathVariable String tipo,
            @RequestParam("archivo") MultipartFile archivo) {
        return ResponseEntity.ok(new ApiResponse<>(
                true,
                "Diseño personalizado actualizado correctamente.",
                service.actualizarPlantilla(tipo, archivo)
        ));
    }

    @DeleteMapping("/plantillas/{tipo}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<ConfiguracionInstitucionalDto>> restablecerPlantilla(
            @PathVariable String tipo) {
        return ResponseEntity.ok(new ApiResponse<>(
                true,
                "Diseño original de fábrica restaurado correctamente.",
                service.restablecerPlantilla(tipo)
        ));
    }

    @PostMapping("/plantillas/{tipo}/reset")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<ConfiguracionInstitucionalDto>> restablecerPlantillaPorAccion(
            @PathVariable String tipo) {
        return ResponseEntity.ok(new ApiResponse<>(
                true,
                "Diseño original de fábrica restaurado correctamente.",
                service.restablecerPlantilla(tipo)
        ));
    }
}
