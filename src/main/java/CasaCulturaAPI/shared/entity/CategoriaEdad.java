package CasaCulturaAPI.shared.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "categorias_edad")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CategoriaEdad extends BaseEntity {
    @Column(nullable = false, unique = true, length = 80)
    private String nombre;
    @Column(name = "edad_minima")
    private Integer edadMinima;
    @Column(name = "edad_maxima")
    private Integer edadMaxima;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private EstadoRegistro estado = EstadoRegistro.ACTIVO;
}
