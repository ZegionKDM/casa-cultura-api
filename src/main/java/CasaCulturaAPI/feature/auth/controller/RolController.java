package CasaCulturaAPI.feature.auth.controller;

import CasaCulturaAPI.feature.auth.dto.request.RolRequest;
import CasaCulturaAPI.shared.dto.ApiResponse;
import CasaCulturaAPI.feature.auth.service.RolService;
import CasaCulturaAPI.util.Constants;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(Constants.API + "/roles")
@RequiredArgsConstructor
public class RolController {

    private final RolService service;

    @PostMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<?>> crear(@Valid @RequestBody RolRequest request) {
        throw new IllegalArgumentException("Los roles del sistema son persistentes y no se pueden crear.");
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> listar() {
        return ResponseEntity.ok(
                new ApiResponse<>(
                        true,
                        "Consulta realizada correctamente.",
                        service.obtenerTodos()
                )
        );
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> obtener(@PathVariable Long id) {
        return ResponseEntity.ok(
                new ApiResponse<>(
                        true,
                        "Rol encontrado.",
                        service.obtenerPorId(id)
                )
        );
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<?>> actualizar(
            @PathVariable Long id,
            @Valid @RequestBody RolRequest request) {
        throw new IllegalArgumentException("Los roles del sistema son persistentes y no se pueden modificar.");
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<?>> eliminar(@PathVariable Long id) {
        throw new IllegalArgumentException("Los roles del sistema son persistentes y no se pueden eliminar.");
    }

}
