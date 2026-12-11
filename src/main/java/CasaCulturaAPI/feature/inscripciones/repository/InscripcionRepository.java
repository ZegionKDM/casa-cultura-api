package CasaCulturaAPI.feature.inscripciones.repository;

import CasaCulturaAPI.shared.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface InscripcionRepository extends JpaRepository<Inscripcion, Long> {
    List<Inscripcion> findByAlumnoAndEstado(Alumno alumno, EstadoInscripcion estado);
    List<Inscripcion> findByAlumnoId(Long alumnoId);
    List<Inscripcion> findByGrupoAndEstado(Grupo grupo, EstadoInscripcion estado);
    List<Inscripcion> findByGrupoIdInAndEstado(List<Long> grupoIds, EstadoInscripcion estado);
    List<Inscripcion> findByGrupoId(Long grupoId);
    long countByGrupoAndEstado(Grupo grupo, EstadoInscripcion estado);

    @Query("SELECT i FROM Inscripcion i " +
           "JOIN FETCH i.alumno a " +
           "JOIN FETCH a.persona p " +
           "JOIN FETCH i.grupo g " +
           "LEFT JOIN FETCH g.oferta o " +
           "LEFT JOIN FETCH o.curso c " +
           "WHERE i.estado = :estado")
    List<Inscripcion> findInscripcionesActivasConDetalle(@Param("estado") EstadoInscripcion estado);

    @Query("SELECT i FROM Inscripcion i " +
           "JOIN FETCH i.alumno a " +
           "JOIN FETCH a.persona p " +
           "JOIN FETCH i.grupo g " +
           "LEFT JOIN FETCH g.oferta o " +
           "LEFT JOIN FETCH o.curso c " +
           "WHERE i.id = :id")
    Optional<Inscripcion> findByIdConDetalle(@Param("id") Long id);
}
