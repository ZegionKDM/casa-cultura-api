package CasaCulturaAPI.feature.configuracion.repository;

import CasaCulturaAPI.feature.configuracion.entity.ConfiguracionInstitucional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ConfiguracionInstitucionalRepository extends JpaRepository<ConfiguracionInstitucional, Long> {
}
