package CasaCulturaAPI.feature.asistencias.dto.response;

import CasaCulturaAPI.shared.entity.EstadoAsistencia;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AsistenciaResponse {
    private Long id;
    private String fotoUrl;
    private String matricula;
    private String alumno;
    private String grupo;
    private LocalDate fecha;
    private LocalDateTime horaRegistro;
    private EstadoAsistencia estado;
    private Boolean yaRegistrado;
    private String mensaje;
}
