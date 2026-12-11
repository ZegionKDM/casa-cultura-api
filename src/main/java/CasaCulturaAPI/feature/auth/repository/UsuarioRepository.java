package CasaCulturaAPI.feature.auth.repository;

import CasaCulturaAPI.shared.entity.EstadoRegistro;
import CasaCulturaAPI.shared.entity.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {
    Optional<Usuario> findByNombreUsuario(String nombreUsuario);
    boolean existsByNombreUsuario(String nombreUsuario);
    boolean existsByNombreUsuarioIgnoreCase(String nombreUsuario);
    Optional<Usuario> findByPersonaId(Long personaId);
    boolean existsByPersonaId(Long personaId);
    boolean existsByRolNombreIgnoreCase(String rolNombre);
    long countByRolNombreIgnoreCaseAndEstado(String rolNombre, EstadoRegistro estado);
}
