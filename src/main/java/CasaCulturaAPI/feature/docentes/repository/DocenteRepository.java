package CasaCulturaAPI.feature.docentes.repository;

import CasaCulturaAPI.shared.entity.Docente;
import CasaCulturaAPI.shared.entity.EstadoRegistro;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface DocenteRepository extends JpaRepository<Docente, Long> {
    Optional<Docente> findByPersonaId(Long personaId);
    boolean existsByCodigoIgnoreCase(String codigo);
    Optional<Docente> findByCodigoIgnoreCase(String codigo);

    @Query("SELECT d FROM Docente d " +
           "JOIN FETCH d.persona p " +
           "WHERE d.persona.id NOT IN (SELECT u.persona.id FROM Usuario u WHERE u.persona IS NOT NULL AND u.estado = CasaCulturaAPI.shared.entity.EstadoRegistro.ACTIVO) " +
           "AND (d.estado = :estado OR d.estado IS NULL)")
    List<Docente> findDocentesSinUsuarioConPersona(@Param("estado") EstadoRegistro estado);
}
