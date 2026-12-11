package CasaCulturaAPI.feature.realtime.interceptor;

import CasaCulturaAPI.feature.realtime.service.RealtimeEventService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Interceptor que publica eventos SSE ligeros tras operaciones de escritura exitosas (2xx),
 * manteniendo sincronizados los clientes de Super Admin, Supervisor y Docente en tiempo real.
 */
@Component
@RequiredArgsConstructor
public class RealtimeMutationInterceptor implements HandlerInterceptor {

    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final RealtimeEventService realtimeEventService;

    @Override
    public void afterCompletion(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler,
            Exception ex) {
        if (ex != null || request == null || response == null) {
            return;
        }

        String method = request.getMethod();
        if (method == null || !WRITE_METHODS.contains(method.toUpperCase(Locale.ROOT))) {
            return;
        }

        int status = response.getStatus();
        if (status < 200 || status >= 300) {
            return;
        }

        String uri = request.getRequestURI();
        if (uri == null || uri.isBlank()) {
            return;
        }

        List<String> modulos = resolveModules(method, uri);
        if (modulos.isEmpty()) {
            return;
        }

        String accion = resolveAction(method, uri);
        String actor = resolveActor();

        for (String modulo : modulos) {
            realtimeEventService.publish(modulo, accion, actor);
        }
    }

    static List<String> resolveModules(String rawUri) {
        return resolveModules("POST", rawUri);
    }

    static List<String> resolveModules(String method, String rawUri) {
        String uri = rawUri.toLowerCase(Locale.ROOT);
        boolean isDelete = "DELETE".equalsIgnoreCase(method);
        List<String> modulos = new ArrayList<>(4);

        // Excluir endpoints que no representan mutaciones de dominio sincronizables
        if (uri.equals("/api/v1/auth/login")
                || uri.equals("/api/auth/login")
                || uri.equals("/api/v1/auth/refresh")
                || uri.equals("/api/auth/refresh")
                || uri.startsWith("/api/v1/events")
                || uri.startsWith("/api/ai/")
                || uri.startsWith("/api/v1/archivos")
                || uri.startsWith("/api/v1/notificaciones")
                || uri.equals("/api/v1/pagos/test-email")
                || uri.matches("^/api/v1/alumnos/\\d+/credencial/?$")) {
            return modulos;
        }

        if (uri.startsWith("/api/v1/alumnos")) {
            modulos.add("ALUMNOS");
            if (isDelete || uri.endsWith("/usuario") || uri.endsWith("/usuario/")) {
                modulos.add("USUARIOS");
            }
        } else if (uri.startsWith("/api/v1/docentes")) {
            modulos.add("DOCENTES");
            if (isDelete || uri.endsWith("/usuario") || uri.endsWith("/usuario/")) {
                modulos.add("USUARIOS");
            }
        } else if (uri.startsWith("/api/v1/asignaciones-docentes")) {
            modulos.add("GRUPOS");
            modulos.add("DOCENTES");
        } else if (uri.startsWith("/api/v1/grupos")) {
            modulos.add("GRUPOS");
        } else if (uri.startsWith("/api/v1/cursos") || uri.startsWith("/api/v1/ofertas")) {
            modulos.add("TALLERES");
        } else if (uri.startsWith("/api/v1/horarios")) {
            modulos.add("HORARIOS");
        } else if (uri.startsWith("/api/v1/categorias-edad")) {
            modulos.add("CATEGORIAS");
        } else if (uri.startsWith("/api/v1/inscripciones")) {
            modulos.add("INSCRIPCIONES");
            modulos.add("PAGOS");
        } else if (uri.startsWith("/api/v1/pagos")) {
            modulos.add("PAGOS");
        } else if (uri.startsWith("/api/v1/asistencias")
                || (uri.startsWith("/api/v1/portal/docente/") && uri.contains("/asistencias"))) {
            modulos.add("ASISTENCIAS");
        } else if (uri.startsWith("/api/v1/auth/usuarios")
                || uri.startsWith("/api/auth/usuarios")
                || uri.startsWith("/api/v1/roles")
                || uri.startsWith("/api/v1/auth/change-password")
                || uri.startsWith("/api/auth/change-password")
                || uri.startsWith("/api/v1/auth/me/password")) {
            modulos.add("USUARIOS");
        } else if (uri.startsWith("/api/v1/configuracion")
                || uri.startsWith("/api/admin/config/")
                || uri.startsWith("/api/v1/admin/config/")) {
            modulos.add("PLANTILLAS");
        }

        if (!modulos.isEmpty()) {
            modulos.add("BITACORA");
        }

        return modulos;
    }

    static String resolveAction(String method, String rawUri) {
        String uri = rawUri.toLowerCase(Locale.ROOT);
        if (uri.contains("/import")) {
            return "IMPORTED";
        }
        if (uri.contains("/reset")) {
            return "RESET";
        }
        if (uri.endsWith("/baja") || uri.endsWith("/desactivar")) {
            return "DEACTIVATED";
        }
        if (uri.endsWith("/activar") || uri.endsWith("/reactivar")) {
            return "ACTIVATED";
        }
        return switch (method.toUpperCase(Locale.ROOT)) {
            case "POST" -> "CREATED";
            case "DELETE" -> "DELETED";
            default -> "UPDATED";
        };
    }

    private static String resolveActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
            return null;
        }
        return auth.getName();
    }
}
