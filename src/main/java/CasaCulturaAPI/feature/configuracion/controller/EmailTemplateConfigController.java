package CasaCulturaAPI.feature.configuracion.controller;

import CasaCulturaAPI.feature.configuracion.dto.EmailTemplateConfigDto;
import CasaCulturaAPI.feature.configuracion.dto.EmailTemplateTestRequest;
import CasaCulturaAPI.feature.configuracion.service.EmailTemplateConfigService;
import CasaCulturaAPI.shared.dto.ApiResponse;
import CasaCulturaAPI.util.Constants;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping({"/api/admin/config/email-template", Constants.API + "/admin/config/email-template"})
@PreAuthorize("hasRole('SUPER_ADMIN')")
@RequiredArgsConstructor
public class EmailTemplateConfigController {

    private final EmailTemplateConfigService service;

    @GetMapping
    public ResponseEntity<ApiResponse<EmailTemplateConfigDto>> obtener() {
        return ResponseEntity.ok(new ApiResponse<>(
                true,
                "Configuración de plantillas de correo obtenida exitosamente.",
                service.obtener()
        ));
    }

    @PutMapping
    public ResponseEntity<ApiResponse<EmailTemplateConfigDto>> actualizar(
            @Valid @RequestBody EmailTemplateConfigDto dto) {
        return ResponseEntity.ok(new ApiResponse<>(
                true,
                "Configuración de plantillas de correo actualizada exitosamente.",
                service.actualizar(dto)
        ));
    }

    @PostMapping("/test")
    public ResponseEntity<ApiResponse<Map<String, Object>>> enviarCorreoPrueba(
            @Valid @RequestBody EmailTemplateTestRequest request) {
        Map<String, Object> result = service.enviarCorreoPrueba(request.getEmail());
        boolean exito = Boolean.TRUE.equals(result.get("exito"));
        if (exito) {
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    "Correo de prueba enviado exitosamente a " + request.getEmail().trim() + ".",
                    result
            ));
        }
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(new ApiResponse<>(
                false,
                "No se pudo enviar el correo de prueba: " + result.getOrDefault("error", "Error SMTP."),
                result
        ));
    }
}
