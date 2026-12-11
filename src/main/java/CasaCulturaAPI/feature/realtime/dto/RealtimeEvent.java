package CasaCulturaAPI.feature.realtime.dto;

import java.time.Instant;

/**
 * Evento ligero transmitido por Server-Sent Events (SSE) para sincronizar vistas en tiempo real.
 */
public record RealtimeEvent(
        String modulo,
        String accion,
        String timestamp,
        String actor
) {
    public static RealtimeEvent of(String modulo, String accion, String actor) {
        return new RealtimeEvent(
                modulo,
                accion,
                Instant.now().toString(),
                actor
        );
    }
}
