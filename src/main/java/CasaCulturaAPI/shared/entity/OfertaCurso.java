package CasaCulturaAPI.shared.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "ofertas_curso")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class OfertaCurso extends BaseEntity {
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "curso_id", nullable = false)
    private Curso curso;
    @Column(nullable = false, length = 80)
    private String tipo;
    @Column(nullable = false)
    private LocalDate fechaInicio;
    @Column(nullable = false)
    private LocalDate fechaFin;
    @Column(name = "cobra_inscripcion", nullable = false)
    @Builder.Default
    private Boolean cobraInscripcion = Boolean.TRUE;
    @Column(name = "costo_inscripcion", nullable = false, precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal costoInscripcion = new BigDecimal("300.00");
    @Column(name = "costo_mensualidad", nullable = false, precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal costoMensualidad = new BigDecimal("200.00");
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private EstadoRegistro estado = EstadoRegistro.ACTIVO;
}
