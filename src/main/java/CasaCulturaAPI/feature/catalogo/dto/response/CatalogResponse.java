package CasaCulturaAPI.feature.catalogo.dto.response;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Data
@Builder
public class CatalogResponse {
    private Long id;
    private String nombre;
    private Integer edadMinima;
    private Integer edadMaxima;
    private String tipo;
    private Long cursoId;
    private Long ofertaId;
    private Long categoriaId;
    private Long grupoId;
    private String nombreGrupo;
    private LocalDate fechaInicio;
    private LocalDate fechaFin;
    private Boolean cobraInscripcion;
    private BigDecimal costoInscripcion;
    private BigDecimal costoMensualidad;
    private DayOfWeek dia;
    private LocalTime horaInicio;
    private LocalTime horaFin;
    private List<Long> docenteIds;
    private List<DocenteResumen> docentes;

    @Data
    @Builder
    public static class DocenteResumen {
        private Long id;
        private String nombre;
        private String apellidoPaterno;
        private String apellidoMaterno;
        private String especialidad;
        private String codigo;
        private String fotoUrl;
    }
}
