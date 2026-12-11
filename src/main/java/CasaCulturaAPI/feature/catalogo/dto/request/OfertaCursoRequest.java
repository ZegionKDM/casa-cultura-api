package CasaCulturaAPI.feature.catalogo.dto.request;

import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class OfertaCursoRequest {
    @NotNull private Long cursoId;
    @NotBlank @Size(max = 80) private String tipo;
    @NotNull private LocalDate fechaInicio;
    @NotNull private LocalDate fechaFin;
    private Boolean cobraInscripcion;
    @DecimalMin(value = "0.00", message = "El costo de inscripción no puede ser negativo.")
    private BigDecimal costoInscripcion;
    @DecimalMin(value = "0.00", message = "El costo de mensualidad no puede ser negativo.")
    private BigDecimal costoMensualidad;
}
