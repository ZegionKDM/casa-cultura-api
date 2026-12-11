package CasaCulturaAPI.feature.bitacora.dto;

import lombok.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BitacoraEventoDto {

    private String id;
    private Long rawId;
    private String modulo;
    private String moduloLabel;
    private String accion;
    private String tipoOperacion;
    private String titulo;
    private String subtitulo;
    private String resumen;
    private String identificador;
    private String estado;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    // Trazabilidad del usuario responsable
    private String usuarioUsername;
    private String usuarioNombre;
    private String usuarioRol;
    private String usuarioRolLabel;
    private boolean esSistema;
    private String creadoPor;
    private String modificadoPor;

    // Especificaciones estructuradas para el modal "Inspeccionar"
    private List<EspecificacionItem> especificaciones;
    private Map<String, Object> detalles;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class EspecificacionItem {
        private String label;
        private String value;
    }
}
