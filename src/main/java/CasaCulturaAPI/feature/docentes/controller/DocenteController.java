package CasaCulturaAPI.feature.docentes.controller;

import CasaCulturaAPI.feature.auth.dto.request.CrearUsuarioDirectoRequest;
import CasaCulturaAPI.feature.auth.service.UsuarioAccountService;
import CasaCulturaAPI.feature.docentes.dto.request.DocenteRequest;
import CasaCulturaAPI.shared.dto.ApiResponse;
import CasaCulturaAPI.feature.docentes.service.DocenteService;
import CasaCulturaAPI.util.Constants;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(Constants.API + "/docentes")
@RequiredArgsConstructor
public class DocenteController {
    private final DocenteService service;
    private final UsuarioAccountService usuarioAccountService;

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> crear(@Valid @RequestBody DocenteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new ApiResponse<>(true, "Docente registrado correctamente.", service.crear(request)));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'DOCENTE', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> listar() {
        return ResponseEntity.ok(new ApiResponse<>(true, "Consulta realizada correctamente.", service.listar()));
    }

    @GetMapping("/siguiente-codigo")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> siguienteCodigo() {
        return ResponseEntity.ok(new ApiResponse<>(true, "Siguiente código docente calculado.",
                java.util.Map.of("codigo", service.calcularSiguienteCodigo())));
    }

    @GetMapping("/sin-usuario")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> listarSinUsuario() {
        return ResponseEntity.ok(new ApiResponse<>(true, "Docentes sin usuario obtenidos correctamente.",
                usuarioAccountService.listarPersonasSinUsuario().get("docentes")));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'DOCENTE', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> obtener(@PathVariable Long id) {
        return ResponseEntity.ok(new ApiResponse<>(true, "Docente encontrado.", service.obtener(id)));
    }

    @PostMapping("/{id}/usuario")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> crearUsuario(
            @PathVariable Long id,
            @RequestBody(required = false) CrearUsuarioDirectoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new ApiResponse<>(true, "Usuario de docente creado exitosamente.",
                        usuarioAccountService.crearUsuarioParaDocente(id, request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> actualizar(
            @PathVariable Long id, @Valid @RequestBody DocenteRequest request) {
        return ResponseEntity.ok(new ApiResponse<>(true, "Docente actualizado.",
                service.actualizar(id, request)));
    }

    @PatchMapping("/{id}/desactivar")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> desactivar(@PathVariable Long id) {
        service.desactivar(id);
        return ResponseEntity.ok(new ApiResponse<>(true, "Docente dado de baja exitosamente.", null));
    }

    @PatchMapping("/{id}/activar")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> activar(@PathVariable Long id) {
        service.activar(id);
        return ResponseEntity.ok(new ApiResponse<>(true, "Docente reactivado exitosamente.", null));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<?>> eliminar(@PathVariable Long id) {
        service.eliminar(id);
        return ResponseEntity.ok(new ApiResponse<>(true, "Docente eliminado permanentemente. Identificación liberada.", null));
    }
}
