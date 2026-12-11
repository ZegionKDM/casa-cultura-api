package CasaCulturaAPI.feature.ai.service;

import CasaCulturaAPI.feature.ai.domain.AiUserRole;
import CasaCulturaAPI.feature.ai.dto.AiExportSummaryRequest;
import org.openpdf.text.*;
import org.openpdf.text.pdf.*;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class AiDocumentExportService {

    private static final Color GUINDA = new Color(122, 27, 51);
    private static final Color GUINDA_SOFT = new Color(250, 242, 244);
    private static final Color SLATE_DARK = new Color(15, 23, 42);
    private static final Color SLATE_MUTED = new Color(100, 116, 139);
    private static final Color BORDER_LIGHT = new Color(226, 232, 240);

    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Pattern BOLD_PATTERN = Pattern.compile("\\*\\*(.+?)\\*\\*");

    public byte[] generateSummaryPdf(AiExportSummaryRequest request, String requesterName, AiUserRole role) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.LETTER, 46, 46, 44, 52);
            PdfWriter writer = PdfWriter.getInstance(document, out);
            writer.setPageEvent(new InstitutionalFooterEvent());
            document.open();

            addInstitutionalHeader(document);
            addMetadataCard(document, request, requesterName, role);
            addStructuredBody(document, request.getContent());

            document.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("No se pudo generar el documento PDF del resumen: " + ex.getMessage(), ex);
        }
    }

    private void addInstitutionalHeader(Document document) throws DocumentException {
        PdfPTable banner = new PdfPTable(1);
        banner.setWidthPercentage(100);
        banner.setSpacingAfter(14f);

        PdfPCell cell = new PdfPCell();
        cell.setBackgroundColor(GUINDA);
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPaddingTop(14f);
        cell.setPaddingBottom(14f);
        cell.setPaddingLeft(18f);
        cell.setPaddingRight(18f);

        Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, Color.WHITE);
        Font subtitleFont = FontFactory.getFont(FontFactory.HELVETICA, 9.5f, new Color(248, 224, 230));

        Paragraph institution = new Paragraph("CASA DE LA CULTURA DE TLAXIACO", titleFont);
        institution.setSpacingAfter(3f);
        Paragraph subtitle = new Paragraph(
                "Heroica Ciudad de Tlaxiaco, Oaxaca  |  Resumen Ejecutivo del Asistente Institucional de IA",
                subtitleFont);

        cell.addElement(institution);
        cell.addElement(subtitle);
        banner.addCell(cell);
        document.add(banner);
    }

    private void addMetadataCard(Document document, AiExportSummaryRequest request, String requesterName, AiUserRole role)
            throws DocumentException {
        PdfPTable metaTable = new PdfPTable(new float[]{1.2f, 2.8f});
        metaTable.setWidthPercentage(100);
        metaTable.setSpacingAfter(16f);

        Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13, SLATE_DARK);
        PdfPCell titleCell = new PdfPCell(new Phrase(request.getTitle().trim(), titleFont));
        titleCell.setColspan(2);
        titleCell.setBackgroundColor(GUINDA_SOFT);
        titleCell.setBorderColor(BORDER_LIGHT);
        titleCell.setPadding(10f);
        metaTable.addCell(titleCell);

        addMetaRow(metaTable, "Fecha de emisión:", LocalDateTime.now().format(DATE_TIME_FMT) + " hrs");
        addMetaRow(metaTable, "Solicitante:", requesterName + " (" + role.getDisplayName() + ")");
        if (request.getVistaActual() != null && !request.getVistaActual().isBlank()) {
            addMetaRow(metaTable, "Sección consultada:", request.getVistaActual().trim());
        }
        List<String> sources = request.getSources();
        if (sources != null && !sources.isEmpty()) {
            addMetaRow(metaTable, "Fuentes consultadas:", String.join(", ", sources));
        }

        document.add(metaTable);
    }

    private void addMetaRow(PdfPTable table, String label, String value) {
        Font labelFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9.5f, SLATE_MUTED);
        Font valueFont = FontFactory.getFont(FontFactory.HELVETICA, 9.5f, SLATE_DARK);

        PdfPCell labelCell = new PdfPCell(new Phrase(label, labelFont));
        labelCell.setBorderColor(BORDER_LIGHT);
        labelCell.setPadding(6.5f);
        labelCell.setBackgroundColor(Color.WHITE);

        PdfPCell valueCell = new PdfPCell(new Phrase(value, valueFont));
        valueCell.setBorderColor(BORDER_LIGHT);
        valueCell.setPadding(6.5f);
        valueCell.setBackgroundColor(Color.WHITE);

        table.addCell(labelCell);
        table.addCell(valueCell);
    }

    private void addStructuredBody(Document document, String content) throws DocumentException {
        Font h2Font = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, GUINDA);
        Font h3Font = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10.5f, SLATE_DARK);
        Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 10, SLATE_DARK);
        Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, SLATE_DARK);

        String normalized = content.replace("\r\n", "\n").replace("\r", "\n");
        String[] lines = normalized.split("\n");

        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty()) {
                Paragraph spacer = new Paragraph(" ");
                spacer.setLeading(6f);
                document.add(spacer);
                continue;
            }

            if (line.startsWith("### ")) {
                Paragraph p = new Paragraph(stripMarkdown(line.substring(4)), h3Font);
                p.setSpacingBefore(8f);
                p.setSpacingAfter(4f);
                document.add(p);
            } else if (line.startsWith("## ") || line.startsWith("# ")) {
                String text = line.startsWith("## ") ? line.substring(3) : line.substring(2);
                Paragraph p = new Paragraph(stripMarkdown(text), h2Font);
                p.setSpacingBefore(11f);
                p.setSpacingAfter(5f);
                document.add(p);
            } else if (line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ")) {
                String bulletBody = line.substring(2).trim();
                Paragraph p = new Paragraph();
                p.setIndentationLeft(14f);
                p.setFirstLineIndent(-8f);
                p.setLeading(14.5f);
                p.setSpacingAfter(3.5f);
                p.add(new Chunk("•  ", boldFont));
                appendFormattedInline(p, bulletBody, bodyFont, boldFont);
                document.add(p);
            } else {
                Paragraph p = new Paragraph();
                p.setLeading(15f);
                p.setSpacingAfter(5.5f);
                appendFormattedInline(p, line, bodyFont, boldFont);
                document.add(p);
            }
        }
    }

    private void appendFormattedInline(Paragraph paragraph, String text, Font regular, Font bold) {
        Matcher matcher = BOLD_PATTERN.matcher(text);
        int lastEnd = 0;
        while (matcher.find()) {
            if (matcher.start() > lastEnd) {
                paragraph.add(new Chunk(text.substring(lastEnd, matcher.start()), regular));
            }
            paragraph.add(new Chunk(matcher.group(1), bold));
            lastEnd = matcher.end();
        }
        if (lastEnd < text.length()) {
            paragraph.add(new Chunk(text.substring(lastEnd), regular));
        }
    }

    private String stripMarkdown(String text) {
        return text.replace("**", "").replace("__", "").trim();
    }

    private static class InstitutionalFooterEvent extends PdfPageEventHelper {
        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte cb = writer.getDirectContent();
            Font footerFont = FontFactory.getFont(FontFactory.HELVETICA, 8, SLATE_MUTED);
            Phrase footer = new Phrase(
                    "Documento oficial generado por el Sistema Integral de la Casa de la Cultura de Tlaxiaco  |  Página "
                            + writer.getPageNumber(),
                    footerFont);
            ColumnText.showTextAligned(
                    cb,
                    Element.ALIGN_CENTER,
                    footer,
                    (document.right() - document.left()) / 2 + document.leftMargin(),
                    document.bottom() - 18,
                    0
            );
        }
    }
}
