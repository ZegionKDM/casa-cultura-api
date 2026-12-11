package CasaCulturaAPI.feature.ai.service;

import CasaCulturaAPI.feature.ai.domain.AiUserRole;
import CasaCulturaAPI.feature.auth.repository.UsuarioRepository;
import CasaCulturaAPI.shared.entity.EstadoRegistro;
import CasaCulturaAPI.shared.entity.Usuario;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class AiAuthenticatedUserResolver {

    private final UsuarioRepository usuarioRepository;

    /**
     * Obtiene el usuario autenticado y su rol EXCLUSIVAMENTE desde el JWT en SecurityContextHolder
     * y lo valida contra el registro activo en base de datos dentro de una transacción de solo lectura.
     */
    @Transactional(readOnly = true)
    public AuthenticatedAiUser resolveCurrent() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        AiUserRole roleFromJwt = AiUserRole.fromAuthentication(authentication);

        String username = authentication.getName();
        Usuario usuario = usuarioRepository.findByNombreUsuario(username)
                .filter(u -> u.getEstado() == EstadoRegistro.ACTIVO)
                .orElseThrow(() -> new AccessDeniedException("Usuario autenticado no encontrado o inactivo."));

        String dbRole = usuario.getRol() != null ? usuario.getRol().getNombre().toUpperCase() : "";
        AiUserRole effectiveRole;
        if ("SUPER_ADMIN".equals(dbRole) || "ROLE_SUPER_ADMIN".equals(dbRole)) {
            effectiveRole = AiUserRole.SUPER_ADMIN;
        } else if ("SUPERVISOR".equals(dbRole) || "ROLE_SUPERVISOR".equals(dbRole)) {
            effectiveRole = AiUserRole.SUPERVISOR;
        } else {
            throw new AccessDeniedException("El rol actual no cuenta con permisos para el Asistente de IA.");
        }

        if (effectiveRole != roleFromJwt) {
            throw new AccessDeniedException("Inconsistencia de permisos de sesión. Vuelve a iniciar sesión.");
        }

        String displayName = usuario.getNombreUsuario();
        if (usuario.getPersona() != null) {
            String full = ((usuario.getPersona().getNombre() != null ? usuario.getPersona().getNombre() : "")
                    + " " + (usuario.getPersona().getApellidoPaterno() != null ? usuario.getPersona().getApellidoPaterno() : "")).trim();
            if (!full.isBlank()) {
                displayName = full;
            }
        }
        return new AuthenticatedAiUser(usuario.getId(), usuario.getNombreUsuario(), displayName, effectiveRole);
    }

    public record AuthenticatedAiUser(Long userId, String username, String displayName, AiUserRole role) {
    }
}
