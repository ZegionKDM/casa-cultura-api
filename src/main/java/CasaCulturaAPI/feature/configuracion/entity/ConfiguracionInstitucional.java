package CasaCulturaAPI.feature.configuracion.entity;

import CasaCulturaAPI.shared.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.*;

@Entity
@Table(name = "configuracion_institucion")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConfiguracionInstitucional extends BaseEntity {

    @Column(nullable = false, length = 200)
    private String nombreInstitucion;

    @Column(length = 100)
    private String nombreCorto;

    @Column(length = 255)
    private String direccion;

    @Column(length = 50)
    private String telefono;

    @Column(length = 100)
    private String correo;

    @Column(length = 150)
    private String director;

    @Column(length = 150)
    private String horarioAtencion;

    @Column(length = 50)
    private String cicloActivo;

    @Column(name = "credencial_plantilla_url", length = 500)
    private String credencialPlantillaUrl;

    @Column(name = "diploma_plantilla_url", length = 500)
    private String diplomaPlantillaUrl;
}
