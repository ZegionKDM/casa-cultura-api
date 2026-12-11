package CasaCulturaAPI.feature.docentes.controller;

import CasaCulturaAPI.feature.docentes.dto.request.AsignacionDocenteRequest;
import CasaCulturaAPI.feature.docentes.dto.request.GrupoDocentesSyncRequest;
import CasaCulturaAPI.shared.dto.ApiResponse;
import CasaCulturaAPI.feature.docentes.service.AsignacionDocenteService;
import CasaCulturaAPI.util.Constants;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(Constants.API + "/asignaciones-docentes")
@RequiredArgsConstructor
public class AsignacionDocenteController {
    private final AsignacionDocenteService service;

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> asignar(@Valid @RequestBody AsignacionDocenteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(new ApiResponse<>(true,
                "Docente asignado correctamente.", service.asignar(request)));
    }

    @PutMapping("/grupo/{grupoId}/docentes")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> sincronizarDocentesGrupo(
            @PathVariable Long grupoId,
            @RequestBody(required = false) GrupoDocentesSyncRequest request) {
        return ResponseEntity.ok(new ApiResponse<>(true,
                "Docentes del grupo actualizados correctamente.",
                service.sincronizarDocentesGrupo(grupoId, request)));
    }

    @DeleteMapping("/grupo/{grupoId}/docente/{docenteId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> quitarDocenteDeGrupo(
            @PathVariable Long grupoId,
            @PathVariable Long docenteId) {
        service.quitarDocenteDeGrupo(grupoId, docenteId);
        return ResponseEntity.ok(new ApiResponse<>(true,
                "Docente retirado del grupo correctamente.", null));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'DOCENTE', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> listarTodas() {
        return ResponseEntity.ok(new ApiResponse<>(true,
                "Consulta realizada correctamente.", service.listarTodas()));
    }

    @GetMapping("/grupo/{grupoId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'DOCENTE', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<?>> listar(@PathVariable Long grupoId) {
        return ResponseEntity.ok(new ApiResponse<>(true,
                "Consulta realizada correctamente.", service.listarPorGrupo(grupoId)));
    }

    @GetMapping("/mis-grupos")
    @PreAuthorize("hasRole('DOCENTE')")
    public ResponseEntity<ApiResponse<?>> listarMisGrupos(Authentication authentication) {
        return ResponseEntity.ok(new ApiResponse<>(true,
                "Consulta realizada correctamente.",
                service.listarPorUsuario(authentication.getName())));
    }
}
