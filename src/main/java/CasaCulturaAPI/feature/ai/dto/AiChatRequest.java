package CasaCulturaAPI.feature.ai.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AiChatRequest {

    @NotBlank(message = "El mensaje para el asistente no puede estar vacío.")
    @Size(max = 2000, message = "El mensaje no puede superar los 2000 caracteres.")
    @JsonAlias({"mensaje", "prompt", "pregunta"})
    private String message;

    @Size(max = 60, message = "La vista actual no puede superar los 60 caracteres.")
    @JsonAlias({"vista", "currentView"})
    private String vistaActual;
}
