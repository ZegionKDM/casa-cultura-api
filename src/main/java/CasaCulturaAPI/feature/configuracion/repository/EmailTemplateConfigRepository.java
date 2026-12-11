package CasaCulturaAPI.feature.configuracion.repository;

import CasaCulturaAPI.feature.configuracion.entity.EmailTemplateConfig;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmailTemplateConfigRepository extends JpaRepository<EmailTemplateConfig, Long> {
}
