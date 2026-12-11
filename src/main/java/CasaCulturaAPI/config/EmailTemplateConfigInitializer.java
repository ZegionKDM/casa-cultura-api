package CasaCulturaAPI.config;

import CasaCulturaAPI.feature.configuracion.service.EmailTemplateConfigService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class EmailTemplateConfigInitializer implements ApplicationRunner {

    private final EmailTemplateConfigService emailTemplateConfigService;

    @Override
    public void run(ApplicationArguments args) {
        try {
            emailTemplateConfigService.asegurarConfiguracionPorDefecto();
        } catch (Exception ex) {
            log.warn("No se pudo precargar la configuración por defecto de plantillas de correo al iniciar: {}", ex.getMessage());
        }
    }
}
