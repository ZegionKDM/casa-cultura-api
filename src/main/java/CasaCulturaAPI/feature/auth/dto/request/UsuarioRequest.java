package CasaCulturaAPI.feature.auth.dto.request;

import jakarta.validation.constraints.*;
import lombok.Data;

import java.time.LocalDate;

@Data
public class UsuarioRequest {
    private Long personaId;

    @Size(max = 80)
    private String nombre;

    @Size(max = 80)
    private String apellidoPaterno;

    @Size(max = 80)
    private String apellidoMaterno;

    private LocalDate fechaNacimiento;

    @Size(max = 255)
    private String direccion;

    @Size(max = 30)
    private String matricula;

    @Email
    @Size(max = 160)
    private String correo;

    @Size(max = 20)
    private String telefono;

    @Size(max = 500)
    private String fotoUrl;

    @NotNull private Long rolId;
    @NotBlank @Size(max = 80) private String nombreUsuario;
    @NotBlank @Size(min = 8, max = 100) private String password;
    private Boolean debeCambiarPassword;
}
