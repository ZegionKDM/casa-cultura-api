package CasaCulturaAPI.feature.ai.domain;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

public enum AiUserRole {
    SUPER_ADMIN("Super Administrador"),
    SUPERVISOR("Supervisor");

    private final String displayName;

    AiUserRole(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static AiUserRole fromAuthentication(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("Sesión no autenticada para acceder al Asistente de IA.");
        }
        boolean isSuperAdmin = false;
        boolean isSupervisor = false;
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            String auth = authority.getAuthority();
            if ("ROLE_SUPER_ADMIN".equalsIgnoreCase(auth) || "SUPER_ADMIN".equalsIgnoreCase(auth)) {
                isSuperAdmin = true;
            } else if ("ROLE_SUPERVISOR".equalsIgnoreCase(auth) || "SUPERVISOR".equalsIgnoreCase(auth)) {
                isSupervisor = true;
            }
        }
        if (isSuperAdmin) {
            return SUPER_ADMIN;
        }
        if (isSupervisor) {
            return SUPERVISOR;
        }
        throw new AccessDeniedException("Solo los roles Super Administrador y Supervisor tienen acceso al Asistente de IA.");
    }
}
