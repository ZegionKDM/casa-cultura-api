package CasaCulturaAPI.feature.bitacora.repository;

import CasaCulturaAPI.feature.bitacora.entity.BitacoraActividad;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BitacoraActividadRepository extends JpaRepository<BitacoraActividad, Long> {
    List<BitacoraActividad> findAllByOrderByCreatedAtDescIdDesc();
    List<BitacoraActividad> findByModuloOrderByCreatedAtDescIdDesc(String modulo);
}
