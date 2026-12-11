package CasaCulturaAPI.feature.notificaciones.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificacionDto {
    private String id;
    private String tipo;
    private String titulo;
    private String detalle;
    private String fecha;
    private String severidad;
    private String ruta;
    private boolean liberable;
    private Map<String, Object> metadata;
}
