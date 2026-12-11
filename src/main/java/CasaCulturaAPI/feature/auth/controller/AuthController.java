package CasaCulturaAPI.feature.auth.controller;

import CasaCulturaAPI.feature.auth.dto.request.UsuarioRequest;
import CasaCulturaAPI.feature.auth.dto.request.UsuarioUpdateRequest;
import CasaCulturaAPI.feature.auth.dto.request.LoginRequest;
import CasaCulturaAPI.feature.auth.dto.request.PasswordChangeRequest;
import CasaCulturaAPI.feature.auth.dto.request.PasswordResetRequest;
import CasaCulturaAPI.shared.dto.ApiResponse;
import CasaCulturaAPI.feature.auth.service.UsuarioAccountService;
import CasaCulturaAPI.feature.auth.service.AuthService;
import CasaCulturaAPI.util.Constants;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping({Constants.API + "/auth", "/api/auth"})
@RequiredArgsConstructor
public class AuthController {
    private final UsuarioAccountService service;
    private final AuthService authService;

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<?>> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(new ApiResponse<>(true, "Autenticación correcta.",
                authService.login(request)));
    }

    @PostMapping("/refresh")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<?>> refresh(Authentication authentication) {
        return ResponseEntity.ok(new ApiResponse<>(true, "Sesión renovada correctamente.",
                authService.refresh(authentication.getName())));
    }

    @PostMapping("/usuarios")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> crearUsuario(@Valid @RequestBody UsuarioRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new ApiResponse<>(true, "Usuario creado correctamente.", service.crear(request)));
    }

    @PutMapping("/usuarios/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> actualizarUsuario(
            @PathVariable Long id, @Valid @RequestBody UsuarioUpdateRequest request) {
        return ResponseEntity.ok(new ApiResponse<>(true, "Usuario actualizado correctamente.",
                service.actualizar(id, request)));
    }

    @GetMapping("/usuarios")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> listUsers() {
        return ResponseEntity.ok(new ApiResponse<>(true, "Consulta realizada correctamente.", service.listar()));
    }

    @GetMapping("/usuarios/sin-usuario")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> listarPersonasSinUsuario() {
        return ResponseEntity.ok(new ApiResponse<>(true, "Personas sin usuario obtenidas correctamente.",
                service.listarPersonasSinUsuario()));
    }

    @PatchMapping("/usuarios/{id}/desactivar")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> deactivateUser(@PathVariable Long id) {
        service.desactivar(id);
        return ResponseEntity.ok(new ApiResponse<>(true, "Usuario dado de baja exitosamente.", null));
    }

    @PatchMapping("/usuarios/{id}/activar")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> activateUser(@PathVariable Long id) {
        service.activar(id);
        return ResponseEntity.ok(new ApiResponse<>(true, "Usuario reactivado exitosamente.", null));
    }

    @DeleteMapping("/usuarios/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> deleteUser(@PathVariable Long id) {
        service.eliminar(id);
        return ResponseEntity.ok(new ApiResponse<>(true, "Usuario eliminado permanentemente.", null));
    }

    @PutMapping("/usuarios/{id}/password")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> resetPassword(
            @PathVariable Long id, @Valid @RequestBody PasswordResetRequest request) {
        service.resetPassword(id, request);
        return ResponseEntity.ok(new ApiResponse<>(true, "Contraseña actualizada.", null));
    }

    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<?>> currentUser(Authentication authentication) {
        return ResponseEntity.ok(new ApiResponse<>(true, "Usuario autenticado.",
                service.obtenerPorNombre(authentication.getName())));
    }

    @PutMapping("/me/password")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<?>> changePassword(
            Authentication authentication, @Valid @RequestBody PasswordChangeRequest request) {
        service.cambiarPassword(authentication.getName(), request);
        return ResponseEntity.ok(new ApiResponse<>(true, "Contraseña actualizada.", null));
    }

    @PostMapping("/change-password")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<?>> changePasswordPost(
            Authentication authentication, @Valid @RequestBody PasswordChangeRequest request) {
        service.cambiarPassword(authentication.getName(), request);
        return ResponseEntity.ok(new ApiResponse<>(true, "Contraseña actualizada correctamente.",
                service.obtenerPorNombre(authentication.getName())));
    }
}
