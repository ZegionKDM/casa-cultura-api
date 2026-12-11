package CasaCulturaAPI.feature.configuracion.service;

import CasaCulturaAPI.feature.configuracion.dto.EmailTemplateConfigDto;
import CasaCulturaAPI.feature.configuracion.entity.EmailTemplateConfig;
import CasaCulturaAPI.feature.configuracion.entity.EmailTemplateStyle;
import CasaCulturaAPI.feature.configuracion.repository.EmailTemplateConfigRepository;
import CasaCulturaAPI.notification.EmailNotificationPort;
import CasaCulturaAPI.notification.template.EmailContentModel;
import CasaCulturaAPI.notification.template.EmailDetailRow;
import CasaCulturaAPI.notification.template.EmailTemplateRenderer;
import CasaCulturaAPI.notification.template.EmailTone;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailTemplateConfigServiceImpl implements EmailTemplateConfigService {

    public static final EmailTemplateStyle DEFAULT_STYLE = EmailTemplateStyle.INSTITUCIONAL;
    public static final String DEFAULT_INSTITUTION_NAME = "Casa de la Cultura de Tlaxiaco";
    public static final String DEFAULT_FOOTER_LEGEND =
            "Este correo fue generado automáticamente. Por favor no respondas a esta dirección. "
                    + "Para dudas o aclaraciones, acude o comunícate con nuestras oficinas administrativas.";
    public static final String DEFAULT_CONTACT_INFO =
            "Fray Lucero #1, Barrio San Diego, Heroica Ciudad de Tlaxiaco, Oaxaca | "
                    + "Tel. 953 552 0214 | Lun a Vie 8:00 - 18:00 h, Sáb 9:00 - 14:00 h | "
                    + "casacultura@tlaxiaco.gob.mx";
    public static final String DEFAULT_COPYRIGHT_TEXT =
            "© 2026 Casa de la Cultura • Heroica Ciudad de Tlaxiaco, Oaxaca";

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.forLanguageTag("es-MX"));

    private final EmailTemplateConfigRepository repository;
    private final EmailTemplateRenderer templateRenderer;
    private final EmailNotificationPort emailNotificationPort;

    @Override
    @Transactional
    public EmailTemplateConfigDto obtener() {
        EmailTemplateConfig config = obtenerOCrearEntidad();
        return toDto(config);
    }

    @Override
    @Transactional(readOnly = true)
    public EmailTemplateConfig obtenerConfiguracionEfectiva() {
        return repository.findAll().stream()
                .findFirst()
                .orElseGet(this::buildDefaultEntity);
    }

    @Override
    @Transactional
    public void asegurarConfiguracionPorDefecto() {
        if (repository.count() == 0) {
            repository.save(buildDefaultEntity());
            log.info("Configuración por defecto de plantillas de correo creada automáticamente.");
        }
    }

    @Override
    @Transactional
    public EmailTemplateConfigDto actualizar(EmailTemplateConfigDto dto) {
        EmailTemplateConfig config = repository.findAll().stream()
                .findFirst()
                .orElseGet(this::buildDefaultEntity);

        config.setTemplateStyle(dto.getTemplateStyle() != null ? dto.getTemplateStyle() : DEFAULT_STYLE);
        config.setInstitutionName(trimOrDefault(dto.getInstitutionName(), DEFAULT_INSTITUTION_NAME));
        config.setFooterLegend(trimOrDefault(dto.getFooterLegend(), DEFAULT_FOOTER_LEGEND));
        config.setContactInfo(trimOrDefault(dto.getContactInfo(), DEFAULT_CONTACT_INFO));
        config.setCopyrightText(trimOrDefault(dto.getCopyrightText(), DEFAULT_COPYRIGHT_TEXT));

        EmailTemplateConfig saved = repository.save(config);
        return toDto(saved);
    }

    @Override
    @Transactional
    public Map<String, Object> enviarCorreoPrueba(String email) {
        String destinatario = email != null ? email.trim() : "";
        EmailTemplateConfig config = obtenerOCrearEntidad();
        String asunto = "Correo de Prueba de Plantilla - " + config.getInstitutionName();
        String fechaHora = LocalDateTime.now().format(DATE_TIME_FORMATTER) + " hrs";

        EmailContentModel model = EmailContentModel.builder()
                .bannerTitle("Comprobante de Pago (Vista de Prueba)")
                .statusBadge("PRUEBA DE PLANTILLA")
                .tone(EmailTone.INFO)
                .recipientName("Administrador(a)")
                .introMessage("Este es un envío de prueba generado con la configuración activa de plantillas de correo electrónico. "
                        + "Te permite verificar el estilo visual, el encabezado institucional, el bloque de resumen y el pie de página configurado.")
                .highlightLabel("Monto de Ejemplo")
                .highlightValue("$500.00 MXN")
                .detailRow(new EmailDetailRow("Estilo de plantilla", config.getTemplateStyle().name()))
                .detailRow(new EmailDetailRow("Taller / Concepto", "Música y Artes Plásticas - Cuota de Inscripción"))
                .detailRow(new EmailDetailRow("Periodo", "2026-A"))
                .detailRow(new EmailDetailRow("Fecha y hora de envío", fechaHora))
                .detailRow(new EmailDetailRow("Folio / Referencia", "PRUEBA-2026-0001"))
                .detailRow(new EmailDetailRow("Método de pago", "Efectivo / Ventanilla"))
                .closingNote("Si visualizas correctamente el formato, los colores y el pie de página de este correo, "
                        + "la configuración SMTP y la plantilla institucional se encuentran listas para operar.")
                .build();

        String htmlBody = templateRenderer.renderHtml(model, config);
        String plainText = templateRenderer.renderPlainText(model, config);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("destinatario", destinatario);
        result.put("asunto", asunto);
        result.put("templateStyle", config.getTemplateStyle().name());

        try {
            emailNotificationPort.sendHtml(destinatario, asunto, htmlBody, plainText);
            log.info("Correo de prueba de plantilla ({}) enviado exitosamente a {}", config.getTemplateStyle(), destinatario);
            result.put("exito", true);
            result.put("mensaje", "Correo de prueba enviado exitosamente.");
        } catch (Exception ex) {
            log.error("Error al enviar correo de prueba de plantilla a {}: {}", destinatario, ex.getMessage(), ex);
            result.put("exito", false);
            result.put("error", ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName());
        }
        return result;
    }

    private EmailTemplateConfig obtenerOCrearEntidad() {
        return repository.findAll().stream()
                .findFirst()
                .orElseGet(() -> repository.save(buildDefaultEntity()));
    }

    private EmailTemplateConfig buildDefaultEntity() {
        return EmailTemplateConfig.builder()
                .templateStyle(DEFAULT_STYLE)
                .institutionName(DEFAULT_INSTITUTION_NAME)
                .footerLegend(DEFAULT_FOOTER_LEGEND)
                .contactInfo(DEFAULT_CONTACT_INFO)
                .copyrightText(DEFAULT_COPYRIGHT_TEXT)
                .build();
    }

    private String trimOrDefault(String value, String fallback) {
        return (value != null && !value.isBlank()) ? value.trim() : fallback;
    }

    private EmailTemplateConfigDto toDto(EmailTemplateConfig entity) {
        return EmailTemplateConfigDto.builder()
                .templateStyle(entity.getTemplateStyle())
                .institutionName(entity.getInstitutionName())
                .footerLegend(entity.getFooterLegend())
                .contactInfo(entity.getContactInfo())
                .copyrightText(entity.getCopyrightText())
                .build();
    }
}
