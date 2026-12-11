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
public class GrupoDetalleResponse {
    private Long id;
    private String nombreGrupo;
    private String estado;
    private Long cursoId;
    private String tallerNombre;
    private Long ofertaId;
    private String cicloTipo;
    private LocalDate cicloFechaInicio;
    private LocalDate cicloFechaFin;
    private Boolean cobraInscripcion;
    private BigDecimal costoInscripcion;
    private BigDecimal costoMensualidad;
    private Long categoriaId;
    private String categoriaNombre;
    private Integer edadMinima;
    private Integer edadMaxima;
    private List<HorarioItem> horarios;
    private List<DocenteItem> docentes;
    private List<AlumnoInscritoItem> alumnos;

    @Data
    @Builder
    public static class HorarioItem {
        private Long id;
        private DayOfWeek dia;
        private LocalTime horaInicio;
        private LocalTime horaFin;
    }

    @Data
    @Builder
    public static class DocenteItem {
        private Long id;
        private String codigo;
        private String nombre;
        private String apellidoPaterno;
        private String apellidoMaterno;
        private String nombreCompleto;
        private String especialidad;
        private String correo;
        private String telefono;
        private String fotoUrl;
    }

    @Data
    @Builder
    public static class AlumnoInscritoItem {
        private Long inscripcionId;
        private Long alumnoId;
        private String matricula;
        private String nombre;
        private String apellidoPaterno;
        private String apellidoMaterno;
        private String nombreCompleto;
        private String estado;
        private LocalDate fechaInscripcion;
        private String fotoUrl;
    }
}
