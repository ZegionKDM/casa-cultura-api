package CasaCulturaAPI.feature.configuracion.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class EmailTemplateTestRequest {

    @NotBlank(message = "El correo destinatario es obligatorio.")
    @Email(message = "El correo destinatario no tiene un formato válido.")
    @JsonAlias({"correo", "destinatario"})
    private String email;
}
