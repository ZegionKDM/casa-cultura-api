package CasaCulturaAPI.feature.catalogo.dto.request;

import jakarta.validation.constraints.*;
import lombok.Data;

import java.util.List;

@Data
public class GrupoRequest {
    @NotNull private Long ofertaId;
    @NotNull private Long categoriaId;
    @NotBlank @Size(max = 100) private String nombreGrupo;
    private List<Long> docenteIds;
}
