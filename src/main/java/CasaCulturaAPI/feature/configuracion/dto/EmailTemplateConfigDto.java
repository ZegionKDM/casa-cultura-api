package CasaCulturaAPI.feature.configuracion.dto;

import CasaCulturaAPI.feature.configuracion.entity.EmailTemplateStyle;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmailTemplateConfigDto {

    @NotNull(message = "El estilo de plantilla es obligatorio.")
    private EmailTemplateStyle templateStyle;

    @NotBlank(message = "El nombre de la institución es obligatorio.")
    @Size(max = 200, message = "El nombre de la institución no puede exceder 200 caracteres.")
    private String institutionName;

    @NotBlank(message = "La leyenda informativa del pie de página es obligatoria.")
    @Size(max = 600, message = "La leyenda informativa no puede exceder 600 caracteres.")
    private String footerLegend;

    @NotBlank(message = "La información de contacto es obligatoria.")
    @Size(max = 600, message = "La información de contacto no puede exceder 600 caracteres.")
    private String contactInfo;

    @NotBlank(message = "El texto de derechos de autor es obligatorio.")
    @Size(max = 300, message = "El texto de derechos de autor no puede exceder 300 caracteres.")
    private String copyrightText;
}
