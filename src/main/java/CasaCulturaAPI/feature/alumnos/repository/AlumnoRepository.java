package CasaCulturaAPI.feature.alumnos.repository;

import CasaCulturaAPI.shared.entity.Alumno;
import CasaCulturaAPI.shared.entity.EstadoRegistro;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AlumnoRepository extends JpaRepository<Alumno, Long> {
    Optional<Alumno> findByPersonaId(Long personaId);
    Optional<Alumno> findByQrCredentialHashAndEstado(String hash, EstadoRegistro estado);
    Optional<Alumno> findByQrCredentialHash(String hash);
    Optional<Alumno> findByMatriculaIgnoreCaseAndEstado(String matricula, EstadoRegistro estado);
    Optional<Alumno> findByMatriculaIgnoreCase(String matricula);
    boolean existsByMatriculaIgnoreCase(String matricula);

    @Query("SELECT a FROM Alumno a " +
           "JOIN FETCH a.persona p " +
           "WHERE a.persona.id NOT IN (SELECT u.persona.id FROM Usuario u WHERE u.persona IS NOT NULL AND u.estado = CasaCulturaAPI.shared.entity.EstadoRegistro.ACTIVO) " +
           "AND (a.estado = :estado OR a.estado IS NULL)")
    List<Alumno> findAlumnosSinUsuarioConPersona(@Param("estado") EstadoRegistro estado);
}
