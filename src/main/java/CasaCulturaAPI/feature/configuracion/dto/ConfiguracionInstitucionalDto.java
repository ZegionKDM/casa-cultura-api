package CasaCulturaAPI.feature.configuracion.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConfiguracionInstitucionalDto {
    @NotBlank(message = "El nombre de la institución es obligatorio")
    private String nombreInstitucion;
    private String nombreCorto;
    private String direccion;
    private String telefono;
    private String correo;
    private String director;
    private String horarioAtencion;
    private String cicloActivo;
    private String credencialPlantillaUrl;
    private String diplomaPlantillaUrl;
}
