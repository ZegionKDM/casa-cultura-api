package CasaCulturaAPI.feature.pagos.repository;

import CasaCulturaAPI.shared.entity.EstadoPago;
import CasaCulturaAPI.shared.entity.Inscripcion;
import CasaCulturaAPI.shared.entity.Pago;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PagoRepository extends JpaRepository<Pago, Long> {
    List<Pago> findByInscripcion(Inscripcion inscripcion);
    List<Pago> findByInscripcionIn(Collection<Inscripcion> inscripciones);
    List<Pago> findByEstado(EstadoPago estado);
    List<Pago> findByEstadoIn(Collection<EstadoPago> estados);
    List<Pago> findByEstadoAndFechaVencimientoBetween(EstadoPago estado, LocalDate inicio, LocalDate fin);
    List<Pago> findByEstadoAndFechaVencimientoLessThanEqual(EstadoPago estado, LocalDate fecha);
    boolean existsByReferenciaIgnoreCase(String referencia);

    @Query("SELECT p FROM Pago p " +
           "JOIN FETCH p.inscripcion i " +
           "JOIN FETCH i.alumno a " +
           "JOIN FETCH a.persona per " +
           "LEFT JOIN FETCH i.grupo g " +
           "WHERE p.estado IN :estados")
    List<Pago> findPagosConDetallePorEstados(@Param("estados") Collection<EstadoPago> estados);

    @Query("SELECT p FROM Pago p " +
           "JOIN FETCH p.inscripcion i " +
           "JOIN FETCH i.alumno a " +
           "JOIN FETCH a.persona per " +
           "LEFT JOIN FETCH i.grupo g " +
           "WHERE p.id = :id")
    Optional<Pago> findByIdConDetalle(@Param("id") Long id);
}
