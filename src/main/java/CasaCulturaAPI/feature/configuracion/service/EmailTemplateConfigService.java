package CasaCulturaAPI.feature.configuracion.service;

import CasaCulturaAPI.feature.configuracion.dto.EmailTemplateConfigDto;
import CasaCulturaAPI.feature.configuracion.entity.EmailTemplateConfig;

import java.util.Map;

public interface EmailTemplateConfigService {
    EmailTemplateConfigDto obtener();

    EmailTemplateConfig obtenerConfiguracionEfectiva();

    void asegurarConfiguracionPorDefecto();

    EmailTemplateConfigDto actualizar(EmailTemplateConfigDto dto);

    Map<String, Object> enviarCorreoPrueba(String email);
}
