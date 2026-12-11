package CasaCulturaAPI.feature.auth.dto.request;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CrearUsuarioDirectoRequest {
    @Size(max = 80, message = "El nombre de usuario no puede superar 80 caracteres")
    private String nombreUsuario;

    @Size(min = 8, max = 100, message = "La contraseña debe tener entre 8 y 100 caracteres")
    private String password;
}
