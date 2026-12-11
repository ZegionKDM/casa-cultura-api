package CasaCulturaAPI.feature.bitacora.entity;

import CasaCulturaAPI.shared.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.*;

@Entity
@Table(name = "bitacora_actividad")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BitacoraActividad extends BaseEntity {

    @Column(nullable = false, length = 40)
    private String modulo;

    @Column(nullable = false, length = 100)
    private String accion;

    @Column(name = "tipo_operacion", nullable = false, length = 30)
    private String tipoOperacion;

    @Column(name = "entidad_id")
    private Long entidadId;

    @Column(nullable = false, length = 255)
    private String titulo;

    @Column(length = 500)
    private String subtitulo;

    @Column(length = 500)
    private String resumen;

    @Column(length = 100)
    private String identificador;

    @Column(length = 50)
    private String estado;

    @Column(name = "usuario_username", length = 100)
    private String usuarioUsername;

    @Column(name = "usuario_nombre", length = 200)
    private String usuarioNombre;

    @Column(name = "usuario_rol", length = 60)
    private String usuarioRol;

    @Column(name = "detalles_json", columnDefinition = "TEXT")
    private String detallesJson;
}
