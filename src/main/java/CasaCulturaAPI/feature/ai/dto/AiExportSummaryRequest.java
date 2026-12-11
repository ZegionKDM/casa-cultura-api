package CasaCulturaAPI.feature.ai.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class AiExportSummaryRequest {

    @NotBlank(message = "El título del resumen es obligatorio.")
    @Size(max = 180, message = "El título no puede superar los 180 caracteres.")
    @JsonAlias("titulo")
    private String title;

    @NotBlank(message = "El contenido del resumen es obligatorio.")
    @Size(max = 25000, message = "El contenido del resumen supera el límite permitido.")
    @JsonAlias("contenido")
    private String content;

    @Size(max = 80, message = "La vista actual no puede superar los 80 caracteres.")
    @JsonAlias("vista")
    private String vistaActual;

    @JsonAlias("fuentes")
    private List<String> sources;
}
