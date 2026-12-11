package CasaCulturaAPI.feature.auth.dto.request;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PasswordChangeRequest {
    @NotBlank
    @JsonAlias({"currentPassword", "oldPassword"})
    private String passwordActual;

    @NotBlank
    @Size(min = 8, max = 100)
    @JsonAlias({"newPassword"})
    private String passwordNueva;
}
