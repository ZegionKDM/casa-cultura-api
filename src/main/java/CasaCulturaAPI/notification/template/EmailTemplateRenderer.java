package CasaCulturaAPI.notification.template;

import CasaCulturaAPI.feature.configuracion.entity.EmailTemplateConfig;
import CasaCulturaAPI.feature.configuracion.entity.EmailTemplateStyle;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.nio.charset.StandardCharsets;
import java.util.List;

@Component
public class EmailTemplateRenderer {

    private static final String FONT_STACK = "-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif";

    public String renderHtml(EmailContentModel model, EmailTemplateConfig config) {
        EmailTemplateStyle style = config != null && config.getTemplateStyle() != null
                ? config.getTemplateStyle()
                : EmailTemplateStyle.INSTITUCIONAL;
        ThemePalette palette = paletteFor(style);
        BadgePalette badge = badgeFor(model.getTone() != null ? model.getTone() : EmailTone.INFO);

        String institutionName = safeOrDefault(config != null ? config.getInstitutionName() : null,
                "Casa de la Cultura de Tlaxiaco");
        String footerLegend = safeOrDefault(config != null ? config.getFooterLegend() : null,
                "Este correo fue generado automáticamente. Por favor no respondas a esta dirección.");
        String contactInfo = safeOrDefault(config != null ? config.getContactInfo() : null,
                "Fray Lucero #1, Barrio San Diego, Heroica Ciudad de Tlaxiaco, Oaxaca.");
        String copyrightText = safeOrDefault(config != null ? config.getCopyrightText() : null,
                "© 2026 Casa de la Cultura • Heroica Ciudad de Tlaxiaco, Oaxaca");

        String recipientName = safeOrDefault(model.getRecipientName(), "Alumno(a)");
        String bannerTitle = safeOrDefault(model.getBannerTitle(), "Notificación Institucional");
        String introMessage = safeOrDefault(model.getIntroMessage(), "");

        StringBuilder html = new StringBuilder(4096);
        html.append("<!DOCTYPE html>")
                .append("<html lang=\"es\">")
                .append("<head>")
                .append("<meta charset=\"UTF-8\"/>")
                .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\"/>")
                .append("<title>").append(escape(bannerTitle)).append(" - ").append(escape(institutionName)).append("</title>")
                .append("</head>")
                .append("<body style=\"margin:0;padding:0;background-color:").append(palette.outerBg)
                .append(";font-family:").append(FONT_STACK).append(";color:#1F2937;-webkit-font-smoothing:antialiased;\">")
                .append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" width=\"100%\" style=\"background-color:")
                .append(palette.outerBg).append(";padding:28px 12px;\">")
                .append("<tr><td align=\"center\">")
                .append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" width=\"100%\" ")
                .append("style=\"max-width:620px;background-color:#FFFFFF;border-radius:10px;overflow:hidden;border:1px solid ")
                .append(palette.cardBorder).append(";border-collapse:separate;\">");

        // Top accent bar
        html.append("<tr><td style=\"height:5px;line-height:5px;font-size:0;background-color:")
                .append(palette.accentBar).append(";\">&nbsp;</td></tr>");

        // Banner / Header
        html.append("<tr><td style=\"background-color:").append(palette.headerBg)
                .append(";padding:28px 32px;border-bottom:1px solid ").append(palette.headerBottomBorder).append(";\">")
                .append("<p style=\"margin:0 0 8px 0;font-size:12px;font-weight:700;letter-spacing:1.1px;text-transform:uppercase;color:")
                .append(palette.headerEyebrow).append(";font-family:").append(FONT_STACK).append(";\">")
                .append(escape(institutionName))
                .append("</p>")
                .append("<h1 style=\"margin:0;font-size:22px;line-height:1.3;font-weight:700;color:")
                .append(palette.headerTitle).append(";font-family:").append(FONT_STACK).append(";\">")
                .append(escape(bannerTitle))
                .append("</h1>");

        if (model.getStatusBadge() != null && !model.getStatusBadge().isBlank()) {
            html.append("<div style=\"margin-top:14px;\">")
                    .append("<span style=\"display:inline-block;padding:5px 12px;border-radius:999px;font-size:11px;font-weight:700;")
                    .append("letter-spacing:0.6px;text-transform:uppercase;background-color:").append(badge.bg)
                    .append(";color:").append(badge.text).append(";border:1px solid ").append(badge.border).append(";\">")
                    .append(escape(model.getStatusBadge()))
                    .append("</span></div>");
        }
        html.append("</td></tr>");

        // Body Content
        html.append("<tr><td style=\"padding:30px 32px 24px 32px;background-color:#FFFFFF;\">")
                .append("<p style=\"margin:0 0 14px 0;font-size:16px;line-height:1.5;font-weight:600;color:#111827;\">")
                .append("Hola ").append(escape(recipientName)).append(",")
                .append("</p>");

        if (!introMessage.isBlank()) {
            html.append("<p style=\"margin:0 0 22px 0;font-size:14px;line-height:1.65;color:#374151;\">")
                    .append(escapeWithLineBreaks(introMessage))
                    .append("</p>");
        }

        // Highlighted Summary Block
        boolean hasHighlight = model.getHighlightValue() != null && !model.getHighlightValue().isBlank();
        List<EmailDetailRow> rows = model.getDetailRows() != null ? model.getDetailRows() : List.of();

        if (hasHighlight || !rows.isEmpty()) {
            html.append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" width=\"100%\" ")
                    .append("style=\"margin:0 0 22px 0;background-color:").append(palette.summaryBg)
                    .append(";border:1px solid ").append(palette.summaryBorder)
                    .append(";border-radius:8px;border-collapse:separate;\">");

            if (hasHighlight) {
                html.append("<tr><td style=\"padding:18px 20px;border-bottom:")
                        .append(rows.isEmpty() ? "none" : "1px solid " + palette.summaryBorder)
                        .append(";background-color:").append(palette.highlightBg).append(";\">");
                if (model.getHighlightLabel() != null && !model.getHighlightLabel().isBlank()) {
                    html.append("<p style=\"margin:0 0 4px 0;font-size:11px;font-weight:700;letter-spacing:0.8px;text-transform:uppercase;color:")
                            .append(palette.highlightLabel).append(";\">")
                            .append(escape(model.getHighlightLabel()))
                            .append("</p>");
                }
                html.append("<p style=\"margin:0;font-size:26px;line-height:1.2;font-weight:800;color:")
                        .append(palette.highlightValue).append(";\">")
                        .append(escape(model.getHighlightValue()))
                        .append("</p>")
                        .append("</td></tr>");
            }

            if (!rows.isEmpty()) {
                html.append("<tr><td style=\"padding:10px 20px 14px 20px;\">")
                        .append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" width=\"100%\" style=\"border-collapse:collapse;\">");
                for (int i = 0; i < rows.size(); i++) {
                    EmailDetailRow row = rows.get(i);
                    if (row == null) {
                        continue;
                    }
                    String borderBottom = i < rows.size() - 1 ? "border-bottom:1px solid " + palette.rowDivider + ";" : "";
                    html.append("<tr>")
                            .append("<td valign=\"top\" style=\"padding:10px 12px 10px 0;width:42%;font-size:13px;font-weight:600;color:#4B5563;")
                            .append(borderBottom).append("\">")
                            .append(escape(safeOrDefault(row.label(), "")))
                            .append("</td>")
                            .append("<td valign=\"top\" align=\"right\" style=\"padding:10px 0 10px 12px;width:58%;font-size:13px;font-weight:600;color:#111827;")
                            .append(borderBottom).append("\">")
                            .append(escape(safeOrDefault(row.value(), "-")))
                            .append("</td>")
                            .append("</tr>");
                }
                html.append("</table></td></tr>");
            }
            html.append("</table>");
        }

        // Closing note / callout
        if (model.getClosingNote() != null && !model.getClosingNote().isBlank()) {
            html.append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" width=\"100%\" ")
                    .append("style=\"margin:0 0 8px 0;background-color:#F9FAFB;border-left:4px solid ")
                    .append(palette.accentBar).append(";border-radius:4px;\">")
                    .append("<tr><td style=\"padding:14px 16px;font-size:13px;line-height:1.6;color:#374151;\">")
                    .append(escapeWithLineBreaks(model.getClosingNote()))
                    .append("</td></tr></table>");
        }

        html.append("</td></tr>");

        // Footer
        html.append("<tr><td style=\"padding:22px 32px 26px 32px;background-color:").append(palette.footerBg)
                .append(";border-top:1px solid ").append(palette.footerDivider).append(";\">")
                .append("<p style=\"margin:0 0 10px 0;font-size:12px;line-height:1.6;color:#4B5563;\">")
                .append(escapeWithLineBreaks(footerLegend))
                .append("</p>")
                .append("<p style=\"margin:0 0 12px 0;font-size:12px;line-height:1.6;color:#374151;font-weight:500;\">")
                .append(escapeWithLineBreaks(contactInfo))
                .append("</p>")
                .append("<p style=\"margin:0;font-size:11px;line-height:1.5;color:#6B7280;\">")
                .append(escape(copyrightText))
                .append("</p>")
                .append("</td></tr>");

        html.append("</table></td></tr></table></body></html>");
        return html.toString();
    }

    public String renderPlainText(EmailContentModel model, EmailTemplateConfig config) {
        String institutionName = safeOrDefault(config != null ? config.getInstitutionName() : null,
                "Casa de la Cultura de Tlaxiaco");
        String footerLegend = safeOrDefault(config != null ? config.getFooterLegend() : null,
                "Este correo fue generado automáticamente. Por favor no respondas a esta dirección.");
        String contactInfo = safeOrDefault(config != null ? config.getContactInfo() : null,
                "Fray Lucero #1, Barrio San Diego, Heroica Ciudad de Tlaxiaco, Oaxaca.");
        String copyrightText = safeOrDefault(config != null ? config.getCopyrightText() : null,
                "© 2026 Casa de la Cultura • Heroica Ciudad de Tlaxiaco, Oaxaca");

        StringBuilder text = new StringBuilder(1024);
        text.append(institutionName.toUpperCase()).append("\n")
                .append(safeOrDefault(model.getBannerTitle(), "Notificación Institucional")).append("\n");
        if (model.getStatusBadge() != null && !model.getStatusBadge().isBlank()) {
            text.append("Estado: ").append(model.getStatusBadge()).append("\n");
        }
        text.append("------------------------------------------------------------\n\n")
                .append("Hola ").append(safeOrDefault(model.getRecipientName(), "Alumno(a)")).append(",\n\n");

        if (model.getIntroMessage() != null && !model.getIntroMessage().isBlank()) {
            text.append(model.getIntroMessage()).append("\n\n");
        }

        if (model.getHighlightValue() != null && !model.getHighlightValue().isBlank()) {
            String label = safeOrDefault(model.getHighlightLabel(), "Importe");
            text.append(label).append(": ").append(model.getHighlightValue()).append("\n");
        }

        if (model.getDetailRows() != null && !model.getDetailRows().isEmpty()) {
            for (EmailDetailRow row : model.getDetailRows()) {
                if (row != null) {
                    text.append("- ").append(safeOrDefault(row.label(), ""))
                            .append(": ").append(safeOrDefault(row.value(), "-")).append("\n");
                }
            }
            text.append("\n");
        }

        if (model.getClosingNote() != null && !model.getClosingNote().isBlank()) {
            text.append(model.getClosingNote()).append("\n\n");
        }

        text.append("------------------------------------------------------------\n")
                .append(footerLegend).append("\n")
                .append(contactInfo).append("\n")
                .append(copyrightText).append("\n");
        return text.toString();
    }

    private String escape(String value) {
        return HtmlUtils.htmlEscape(value == null ? "" : value, StandardCharsets.UTF_8.name());
    }

    private String escapeWithLineBreaks(String value) {
        String escaped = escape(value);
        return escaped.replace("\r\n", "<br/>").replace("\n", "<br/>");
    }

    private String safeOrDefault(String value, String fallback) {
        return (value != null && !value.isBlank()) ? value.trim() : fallback;
    }

    private ThemePalette paletteFor(EmailTemplateStyle style) {
        return switch (style) {
            case INSTITUCIONAL -> new ThemePalette(
                    "#F7F2F0",
                    "#E8D8D4",
                    "#D96B52",
                    "#7A1B33",
                    "#621428",
                    "#F7D7CE",
                    "#FFFFFF",
                    "#FDF7F5",
                    "#F0D9D2",
                    "#FCEEE9",
                    "#8F2C43",
                    "#7A1B33",
                    "#F0DFDA",
                    "#FAF6F5",
                    "#EAE0DC"
            );
            case CLASICO -> new ThemePalette(
                    "#F1F5F9",
                    "#CBD5E1",
                    "#4F46E5",
                    "#263B5E",
                    "#1E2F4D",
                    "#C7D2FE",
                    "#FFFFFF",
                    "#F8FAFC",
                    "#CBD5E1",
                    "#EEF2FF",
                    "#3730A3",
                    "#1E3A8A",
                    "#E2E8F0",
                    "#F8FAFC",
                    "#E2E8F0"
            );
            case MINIMALISTA -> new ThemePalette(
                    "#F9FAFB",
                    "#E5E7EB",
                    "#111827",
                    "#FFFFFF",
                    "#E5E7EB",
                    "#6B7280",
                    "#111827",
                    "#FFFFFF",
                    "#E5E7EB",
                    "#F9FAFB",
                    "#4B5563",
                    "#111827",
                    "#F3F4F6",
                    "#F9FAFB",
                    "#E5E7EB"
            );
            case MODERNO -> new ThemePalette(
                    "#EEF2F6",
                    "#CBD5E1",
                    "#0EA5E9",
                    "#0F172A",
                    "#1E293B",
                    "#7DD3FC",
                    "#F8FAFC",
                    "#F8FAFC",
                    "#CBD5E1",
                    "#F0F9FF",
                    "#0369A1",
                    "#0F172A",
                    "#E2E8F0",
                    "#F1F5F9",
                    "#CBD5E1"
            );
        };
    }

    private BadgePalette badgeFor(EmailTone tone) {
        return switch (tone) {
            case SUCCESS -> new BadgePalette("#ECFDF5", "#047857", "#A7F3D0");
            case WARNING -> new BadgePalette("#FFFBEB", "#B45309", "#FDE68A");
            case DANGER -> new BadgePalette("#FEF2F2", "#B91C1C", "#FECACA");
            case INFO -> new BadgePalette("#EFF6FF", "#1D4ED8", "#BFDBFE");
        };
    }

    private record ThemePalette(
            String outerBg,
            String cardBorder,
            String accentBar,
            String headerBg,
            String headerBottomBorder,
            String headerEyebrow,
            String headerTitle,
            String summaryBg,
            String summaryBorder,
            String highlightBg,
            String highlightLabel,
            String highlightValue,
            String rowDivider,
            String footerBg,
            String footerDivider
    ) {
    }

    private record BadgePalette(String bg, String text, String border) {
    }
}
