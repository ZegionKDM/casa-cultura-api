package CasaCulturaAPI.feature.notificaciones.repository;

import CasaCulturaAPI.feature.notificaciones.entity.NotificacionLiberada;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface NotificacionLiberadaRepository extends JpaRepository<NotificacionLiberada, Long> {
    boolean existsByClave(String clave);
    Optional<NotificacionLiberada> findByClave(String clave);
    void deleteByClave(String clave);
}
