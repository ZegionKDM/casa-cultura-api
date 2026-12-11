package CasaCulturaAPI.feature.auth.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UsuarioUpdateRequest {
    private Long rolId;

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

    @Size(min = 8, max = 100)
    private String password;

    private String estado;
}
