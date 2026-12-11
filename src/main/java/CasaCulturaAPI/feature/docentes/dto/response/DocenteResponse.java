package CasaCulturaAPI.feature.docentes.dto.response;

import CasaCulturaAPI.shared.entity.EstadoRegistro;
import lombok.Builder;
import lombok.Data;

@Data @Builder
public class DocenteResponse {
    private Long id;
    private Long personaId;
    private String codigo;
    private String nombre;
    private String apellidoPaterno;
    private String apellidoMaterno;
    private String telefono;
    private String direccion;
    private String correo;
    private String fotoUrl;
    private String especialidad;
    private EstadoRegistro estado;
}
