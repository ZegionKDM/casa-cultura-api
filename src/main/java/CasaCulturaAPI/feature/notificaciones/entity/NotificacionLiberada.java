package CasaCulturaAPI.feature.notificaciones.entity;

import CasaCulturaAPI.shared.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "notificaciones_liberadas")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificacionLiberada extends BaseEntity {

    @Column(name = "clave", nullable = false, unique = true, length = 120)
    private String clave;

    @Column(name = "usuario_id")
    private Long usuarioId;

    @Column(name = "fecha_liberacion", nullable = false)
    private LocalDateTime fechaLiberacion;
}
