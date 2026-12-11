package CasaCulturaAPI.feature.alumnos.dto.response;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class AlumnoImportResultResponse {
    private int totalFilas;
    private int importados;
    private int erroresCount;
    private List<AlumnoImportadoItem> alumnosCreados;
    private List<FilaErrorItem> errores;

    @Data
    @Builder
    public static class AlumnoImportadoItem {
        private int fila;
        private Long id;
        private String matricula;
        private String nombreCompleto;
        private String correo;
        private String curp;
        private String estado;
    }

    @Data
    @Builder
    public static class FilaErrorItem {
        private int fila;
        private String nombreReferencia;
        private String motivo;
    }
}
