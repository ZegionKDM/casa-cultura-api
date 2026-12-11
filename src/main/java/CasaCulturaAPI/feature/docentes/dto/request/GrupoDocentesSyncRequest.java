package CasaCulturaAPI.feature.docentes.dto.request;

import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Data
public class GrupoDocentesSyncRequest {
    private List<Long> docenteIds;
    private LocalDate fechaInicio;
    private LocalDate fechaFin;
}
