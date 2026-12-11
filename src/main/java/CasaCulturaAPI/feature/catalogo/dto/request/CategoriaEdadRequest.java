package CasaCulturaAPI.feature.catalogo.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CategoriaEdadRequest {
    @NotBlank @Size(max = 80)
    private String nombre;

    @Min(value = 0, message = "La edad mínima no puede ser negativa.")
    @Max(value = 120, message = "La edad mínima no puede exceder 120 años.")
    private Integer edadMinima;

    @Min(value = 0, message = "La edad máxima no puede ser negativa.")
    @Max(value = 120, message = "La edad máxima no puede exceder 120 años.")
    private Integer edadMaxima;
}
