package CasaCulturaAPI.feature.alumnos.controller;

import CasaCulturaAPI.feature.alumnos.dto.request.AlumnoRequest;
import CasaCulturaAPI.feature.auth.dto.request.CrearUsuarioDirectoRequest;
import CasaCulturaAPI.feature.auth.service.UsuarioAccountService;
import CasaCulturaAPI.shared.dto.ApiResponse;
import CasaCulturaAPI.feature.alumnos.service.AlumnoService;
import CasaCulturaAPI.util.Constants;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(Constants.API + "/alumnos")
@RequiredArgsConstructor
public class AlumnoController {
    private final AlumnoService service;
    private final UsuarioAccountService usuarioAccountService;

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> crear(@Valid @RequestBody AlumnoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new ApiResponse<>(true, "Alumno registrado correctamente.", service.crear(request)));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> listar() {
        return ResponseEntity.ok(new ApiResponse<>(true, "Consulta realizada correctamente.", service.listar()));
    }

    @GetMapping("/siguiente-matricula")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> obtenerSiguienteMatricula() {
        return ResponseEntity.ok(new ApiResponse<>(true, "Siguiente matrícula disponible calculada correctamente.",
                java.util.Map.of("matricula", service.calcularSiguienteMatricula())));
    }

    @GetMapping("/sin-usuario")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> listarSinUsuario() {
        return ResponseEntity.ok(new ApiResponse<>(true, "Alumnos sin usuario obtenidos correctamente.",
                usuarioAccountService.listarPersonasSinUsuario().get("alumnos")));
    }

    @GetMapping("/mis-grupos")
    @PreAuthorize("hasRole('DOCENTE')")
    public ResponseEntity<ApiResponse<?>> listarAlumnosDeMisGrupos(Authentication authentication) {
        return ResponseEntity.ok(new ApiResponse<>(true, "Consulta realizada correctamente.",
                service.listarPorDocente(authentication.getName())));
    }

    @PostMapping("/{id}/qr")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> regenerarQr(@PathVariable Long id) {
        return ResponseEntity.ok(new ApiResponse<>(true, "Credencial QR regenerada.",
                service.regenerarCredential(id)));
    }

    @PostMapping("/{id}/credencial")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> generarCredencial(@PathVariable Long id) {
        return ResponseEntity.ok(new ApiResponse<>(true, "Credencial digital generada.",
                service.regenerarCredential(id)));
    }

    @PostMapping("/{id}/usuario")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> crearUsuario(
            @PathVariable Long id,
            @RequestBody(required = false) CrearUsuarioDirectoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new ApiResponse<>(true, "Usuario de alumno creado exitosamente.",
                        usuarioAccountService.crearUsuarioParaAlumno(id, request)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'DOCENTE', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> obtener(@PathVariable Long id) {
        return ResponseEntity.ok(new ApiResponse<>(true, "Alumno encontrado.", service.obtener(id)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> actualizar(
            @PathVariable Long id, @Valid @RequestBody AlumnoRequest request) {
        return ResponseEntity.ok(new ApiResponse<>(true, "Alumno actualizado.", service.actualizar(id, request)));
    }

    @PostMapping(value = "/{id}/foto", consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> actualizarFoto(
            @PathVariable Long id, @RequestParam("archivo") org.springframework.web.multipart.MultipartFile archivo) {
        String url = service.actualizarFoto(id, archivo);
        return ResponseEntity.ok(new ApiResponse<>(true, "Fotografía actualizada exitosamente.", java.util.Map.of("url", url)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<ApiResponse<?>> desactivar(@PathVariable Long id) {
        service.desactivar(id);
        return ResponseEntity.ok(new ApiResponse<>(true, "Alumno desactivado.", null));
    }
}
