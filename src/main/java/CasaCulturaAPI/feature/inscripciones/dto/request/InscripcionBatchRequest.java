package CasaCulturaAPI.feature.inscripciones.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InscripcionBatchRequest {
    @NotEmpty(message = "Debe proporcionar al menos un alumno para inscribir.")
    private List<Long> alumnoIds;

    @NotNull(message = "El grupo es obligatorio.")
    private Long grupoId;
}
