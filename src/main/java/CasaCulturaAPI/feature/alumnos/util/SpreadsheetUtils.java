package CasaCulturaAPI.feature.alumnos.util;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Lector y generador ligero y seguro (sin XXE ni dependencias externas vulnerables)
 * para archivos CSV y Excel (.xlsx) usados en la importación masiva de alumnos.
 */
public final class SpreadsheetUtils {

    public static final List<String> TEMPLATE_COLUMNS = List.of(
            "nombres",
            "apellido_paterno",
            "apellido_materno",
            "fecha_nacimiento",
            "curp",
            "correo",
            "telefono",
            "direccion"
    );

    private static final List<List<String>> SAMPLE_ROWS = List.of(
            List.of("Sofía", "Martínez", "López", "2012-05-14", "MALS120514MOCLRS01", "sofia.martinez@ejemplo.com", "9531122334", "Calle Hidalgo 12, Centro, Tlaxiaco"),
            List.of("Diego", "Hernández", "Cruz", "2010-11-03", "HECD101103HOCZRG02", "diego.hernandez@ejemplo.com", "9532233445", "Av. Juárez 45, Barrio San Sebastián, Tlaxiaco")
    );

    private static final long MAX_UNCOMPRESSED_BYTES = 15L * 1024 * 1024;
    private static final int MAX_ZIP_ENTRIES = 100;
    private static final int MAX_ROWS = 5000;
    private static final LocalDate EXCEL_EPOCH = LocalDate.of(1899, 12, 30);

    private SpreadsheetUtils() {
    }

    public record ParsedRow(int rowNumber, List<String> cells) {
    }

    public static List<ParsedRow> readCsv(InputStream inputStream) throws IOException {
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String line;
            boolean first = true;
            while ((line = reader.readLine()) != null) {
                if (first) {
                    first = false;
                    if (line.startsWith("\uFEFF")) {
                        line = line.substring(1);
                    }
                }
                lines.add(line);
                if (lines.size() > MAX_ROWS + 1) {
                    throw new IllegalArgumentException("El archivo excede el máximo permitido de " + MAX_ROWS + " filas.");
                }
            }
        }
        if (lines.isEmpty()) {
            return List.of();
        }

        char delimiter = detectDelimiter(lines.get(0));
        List<ParsedRow> rows = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String rawLine = lines.get(i);
            if (rawLine == null || rawLine.trim().isEmpty()) {
                continue;
            }
            List<String> parsed = parseCsvLine(rawLine, delimiter);
            rows.add(new ParsedRow(i + 1, parsed));
        }
        return rows;
    }

    public static List<ParsedRow> readXlsx(InputStream inputStream) throws IOException {
        Map<String, byte[]> entries = readZipEntriesSafely(inputStream);
        List<String> sharedStrings = parseSharedStrings(entries.get("xl/sharedStrings.xml"));
        String sheetPath = resolveFirstWorksheetPath(entries);
        byte[] sheetBytes = entries.get(sheetPath);
        if (sheetBytes == null) {
            throw new IllegalArgumentException("El archivo Excel (.xlsx) no contiene una hoja de cálculo válida.");
        }

        Document sheetDoc = parseXmlSafely(sheetBytes);
        NodeList rowNodes = sheetDoc.getElementsByTagNameNS("*", "row");
        if (rowNodes.getLength() == 0) {
            rowNodes = sheetDoc.getElementsByTagName("row");
        }

        List<ParsedRow> rows = new ArrayList<>();
        for (int i = 0; i < rowNodes.getLength(); i++) {
            Element rowEl = (Element) rowNodes.item(i);
            int rowNum = i + 1;
            String rAttr = rowEl.getAttribute("r");
            if (rAttr != null && !rAttr.isBlank()) {
                try {
                    rowNum = Integer.parseInt(rAttr.trim());
                } catch (NumberFormatException ignored) {
                }
            }

            Map<Integer, String> cellMap = new HashMap<>();
            int maxCol = -1;
            int fallbackCol = 0;
            NodeList children = rowEl.getChildNodes();
            for (int c = 0; c < children.getLength(); c++) {
                Node node = children.item(c);
                if (node.getNodeType() != Node.ELEMENT_NODE) {
                    continue;
                }
                Element cellEl = (Element) node;
                if (!"c".equals(cellEl.getLocalName()) && !"c".equals(cellEl.getTagName())) {
                    continue;
                }
                String ref = cellEl.getAttribute("r");
                int colIdx = (ref != null && !ref.isBlank()) ? columnLettersToIndex(ref) : fallbackCol;
                fallbackCol = colIdx + 1;
                String value = extractCellValue(cellEl, sharedStrings);
                cellMap.put(colIdx, value);
                if (colIdx > maxCol) {
                    maxCol = colIdx;
                }
            }

            if (maxCol < 0) {
                continue;
            }
            List<String> cells = new ArrayList<>(maxCol + 1);
            boolean hasAnyText = false;
            for (int col = 0; col <= maxCol; col++) {
                String v = cellMap.getOrDefault(col, "");
                if (!v.isBlank()) {
                    hasAnyText = true;
                }
                cells.add(v);
            }
            if (hasAnyText) {
                rows.add(new ParsedRow(rowNum, cells));
                if (rows.size() > MAX_ROWS + 1) {
                    throw new IllegalArgumentException("El archivo excede el máximo permitido de " + MAX_ROWS + " filas.");
                }
            }
        }
        return rows;
    }

    public static byte[] buildCsvTemplate() {
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF'); // BOM para compatibilidad directa con Excel en español
        sb.append(String.join(",", TEMPLATE_COLUMNS)).append("\r\n");
        for (List<String> row : SAMPLE_ROWS) {
            List<String> escaped = row.stream().map(SpreadsheetUtils::escapeCsv).toList();
            sb.append(String.join(",", escaped)).append("\r\n");
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    public static byte[] buildXlsxTemplate() throws IOException {
        List<List<String>> rows = new ArrayList<>();
        rows.add(TEMPLATE_COLUMNS);
        rows.addAll(SAMPLE_ROWS);
        return buildXlsx(rows);
    }

    public static byte[] buildXlsx(List<List<String>> rows) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
            writeZipText(zos, "[Content_Types].xml", """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                      <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                      <Default Extension="xml" ContentType="application/xml"/>
                      <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                      <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                      <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
                    </Types>
                    """);

            writeZipText(zos, "_rels/.rels", """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                    </Relationships>
                    """);

            writeZipText(zos, "xl/workbook.xml", """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                              xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                      <sheets>
                        <sheet name="Alumnos" sheetId="1" r:id="rId1"/>
                      </sheets>
                    </workbook>
                    """);

            writeZipText(zos, "xl/_rels/workbook.xml.rels", """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                      <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
                    </Relationships>
                    """);

            writeZipText(zos, "xl/styles.xml", """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                      <fonts count="2">
                        <font><sz val="11"/><name val="Calibri"/></font>
                        <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
                      </fonts>
                      <fills count="3">
                        <fill><patternFill patternType="none"/></fill>
                        <fill><patternFill patternType="gray125"/></fill>
                        <fill><patternFill patternType="solid"><fgColor rgb="FF4051A3"/><bgColor indexed="64"/></patternFill></fill>
                      </fills>
                      <borders count="1">
                        <border><left/><right/><top/><bottom/><diagonal/></border>
                      </borders>
                      <cellStyleXfs count="1">
                        <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
                      </cellStyleXfs>
                      <cellXfs count="2">
                        <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
                        <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
                      </cellXfs>
                    </styleSheet>
                    """);

            writeZipText(zos, "xl/worksheets/sheet1.xml", buildSheetXml(rows));
        }
        return baos.toByteArray();
    }

    public static LocalDate parseExcelOrTextDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String val = raw.trim();
        // Serial numérico de Excel (ej. 41043 -> 2012-05-14)
        if (val.matches("^\\d{4,6}(\\.\\d+)?$")) {
            try {
                long serial = (long) Math.floor(Double.parseDouble(val));
                if (serial >= 1 && serial <= 80000) {
                    return EXCEL_EPOCH.plusDays(serial);
                }
            } catch (NumberFormatException ignored) {
            }
        }
        // YYYY-MM-DD o YYYY/MM/DD
        String normalized = val.replace('/', '-');
        if (normalized.matches("^\\d{4}-\\d{1,2}-\\d{1,2}$")) {
            String[] p = normalized.split("-");
            return LocalDate.of(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
        }
        // DD-MM-YYYY o DD/MM/YYYY
        if (normalized.matches("^\\d{1,2}-\\d{1,2}-\\d{4}$")) {
            String[] p = normalized.split("-");
            return LocalDate.of(Integer.parseInt(p[2]), Integer.parseInt(p[1]), Integer.parseInt(p[0]));
        }
        throw new IllegalArgumentException("Formato de fecha inválido ('" + val + "'). Usa AAAA-MM-DD (ej. 2012-05-14) o DD/MM/AAAA.");
    }

    private static String buildSheetXml(List<List<String>> rows) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n");
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">\n");
        sb.append("  <cols>\n");
        int[] widths = {20, 20, 20, 18, 22, 28, 16, 40};
        for (int i = 0; i < widths.length; i++) {
            sb.append("    <col min=\"").append(i + 1).append("\" max=\"").append(i + 1)
                    .append("\" width=\"").append(widths[i]).append("\" customWidth=\"1\"/>\n");
        }
        sb.append("  </cols>\n");
        sb.append("  <sheetData>\n");

        for (int i = 0; i < rows.size(); i++) {
            appendInlineRow(sb, i + 1, rows.get(i), i == 0);
        }

        sb.append("  </sheetData>\n");
        sb.append("</worksheet>\n");
        return sb.toString();
    }

    private static void appendInlineRow(StringBuilder sb, int rowNumber, List<String> values, boolean headerStyle) {
        sb.append("    <row r=\"").append(rowNumber).append("\">\n");
        for (int i = 0; i < values.size(); i++) {
            String colRef = indexToColumnLetters(i) + rowNumber;
            sb.append("      <c r=\"").append(colRef).append("\" t=\"inlineStr\"");
            if (headerStyle) {
                sb.append(" s=\"1\"");
            }
            sb.append("><is><t>").append(escapeXml(values.get(i))).append("</t></is></c>\n");
        }
        sb.append("    </row>\n");
    }

    private static void writeZipText(ZipOutputStream zos, String name, String content) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private static Map<String, byte[]> readZipEntriesSafely(InputStream inputStream) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        long totalBytes = 0;
        int entryCount = 0;
        byte[] buffer = new byte[8192];

        try (ZipInputStream zis = new ZipInputStream(inputStream)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                entryCount++;
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw new IllegalArgumentException("El archivo Excel contiene demasiados elementos internos.");
                }
                String normalizedName = entry.getName().replace('\\', '/');
                if (normalizedName.contains("..")) {
                    throw new IllegalArgumentException("El archivo Excel contiene rutas no permitidas.");
                }
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                int len;
                while ((len = zis.read(buffer)) != -1) {
                    totalBytes += len;
                    if (totalBytes > MAX_UNCOMPRESSED_BYTES) {
                        throw new IllegalArgumentException("El archivo Excel supera el tamaño máximo seguro al descomprimir.");
                    }
                    out.write(buffer, 0, len);
                }
                entries.put(normalizedName, out.toByteArray());
                zis.closeEntry();
            }
        }
        if (entries.isEmpty()) {
            throw new IllegalArgumentException("El archivo .xlsx está vacío o no tiene un formato Excel válido.");
        }
        return entries;
    }

    private static String resolveFirstWorksheetPath(Map<String, byte[]> entries) {
        if (entries.containsKey("xl/workbook.xml") && entries.containsKey("xl/_rels/workbook.xml.rels")) {
            try {
                Document wbDoc = parseXmlSafely(entries.get("xl/workbook.xml"));
                NodeList sheets = wbDoc.getElementsByTagNameNS("*", "sheet");
                if (sheets.getLength() == 0) {
                    sheets = wbDoc.getElementsByTagName("sheet");
                }
                if (sheets.getLength() > 0) {
                    Element firstSheet = (Element) sheets.item(0);
                    String relId = firstSheet.getAttribute("r:id");
                    if (relId == null || relId.isBlank()) {
                        relId = firstSheet.getAttributeNS("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id");
                    }
                    if (relId != null && !relId.isBlank()) {
                        Document relsDoc = parseXmlSafely(entries.get("xl/_rels/workbook.xml.rels"));
                        NodeList rels = relsDoc.getElementsByTagNameNS("*", "Relationship");
                        if (rels.getLength() == 0) {
                            rels = relsDoc.getElementsByTagName("Relationship");
                        }
                        for (int i = 0; i < rels.getLength(); i++) {
                            Element rel = (Element) rels.item(i);
                            if (relId.equals(rel.getAttribute("Id"))) {
                                String target = rel.getAttribute("Target").replaceFirst("^/", "");
                                String candidate = target.startsWith("xl/") ? target : "xl/" + target;
                                if (entries.containsKey(candidate)) {
                                    return candidate;
                                }
                            }
                        }
                    }
                }
            } catch (Exception ignored) {
                // Fallback a sheet1.xml
            }
        }
        if (entries.containsKey("xl/worksheets/sheet1.xml")) {
            return "xl/worksheets/sheet1.xml";
        }
        return entries.keySet().stream()
                .filter(k -> k.startsWith("xl/worksheets/") && k.endsWith(".xml"))
                .sorted()
                .findFirst()
                .orElse("xl/worksheets/sheet1.xml");
    }

    private static List<String> parseSharedStrings(byte[] xmlBytes) {
        if (xmlBytes == null || xmlBytes.length == 0) {
            return List.of();
        }
        Document doc = parseXmlSafely(xmlBytes);
        NodeList siNodes = doc.getElementsByTagNameNS("*", "si");
        if (siNodes.getLength() == 0) {
            siNodes = doc.getElementsByTagName("si");
        }
        List<String> result = new ArrayList<>(siNodes.getLength());
        for (int i = 0; i < siNodes.getLength(); i++) {
            Element si = (Element) siNodes.item(i);
            result.add(collectTextElements(si));
        }
        return result;
    }

    private static String extractCellValue(Element cellEl, List<String> sharedStrings) {
        String type = cellEl.getAttribute("t");
        if ("inlineStr".equals(type)) {
            return collectTextElements(cellEl).trim();
        }
        String rawValue = getFirstChildText(cellEl, "v");
        if (rawValue == null) {
            return "";
        }
        rawValue = rawValue.trim();
        if ("s".equals(type)) {
            try {
                int idx = Integer.parseInt(rawValue);
                return (idx >= 0 && idx < sharedStrings.size()) ? sharedStrings.get(idx).trim() : "";
            } catch (NumberFormatException e) {
                return "";
            }
        }
        if ("str".equals(type) || "e".equals(type) || "b".equals(type)) {
            return rawValue;
        }
        // Celda numérica: evitar notación científica o ".0" en teléfonos / enteros
        return normalizeNumericString(rawValue);
    }

    private static String normalizeNumericString(String raw) {
        if (raw.isEmpty()) {
            return raw;
        }
        try {
            BigDecimal bd = new BigDecimal(raw).stripTrailingZeros();
            if (bd.scale() <= 0) {
                return bd.toPlainString();
            }
            return bd.toPlainString();
        } catch (NumberFormatException e) {
            return raw;
        }
    }

    private static String collectTextElements(Element parent) {
        NodeList tNodes = parent.getElementsByTagNameNS("*", "t");
        if (tNodes.getLength() == 0) {
            tNodes = parent.getElementsByTagName("t");
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < tNodes.getLength(); i++) {
            String txt = tNodes.item(i).getTextContent();
            if (txt != null) {
                sb.append(txt);
            }
        }
        return sb.toString();
    }

    private static String getFirstChildText(Element parent, String localName) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node n = children.item(i);
            if (n.getNodeType() == Node.ELEMENT_NODE) {
                String ln = n.getLocalName() != null ? n.getLocalName() : n.getNodeName();
                if (localName.equals(ln)) {
                    return n.getTextContent();
                }
            }
        }
        return null;
    }

    private static Document parseXmlSafely(byte[] bytes) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            return builder.parse(new ByteArrayInputStream(bytes));
        } catch (Exception e) {
            throw new IllegalArgumentException("No se pudo leer el contenido XML del archivo Excel (.xlsx). Verifica que no esté dañado.");
        }
    }

    private static int columnLettersToIndex(String cellRef) {
        int col = 0;
        for (int i = 0; i < cellRef.length(); i++) {
            char ch = Character.toUpperCase(cellRef.charAt(i));
            if (ch >= 'A' && ch <= 'Z') {
                col = col * 26 + (ch - 'A' + 1);
            } else {
                break;
            }
        }
        return Math.max(0, col - 1);
    }

    private static String indexToColumnLetters(int index) {
        StringBuilder sb = new StringBuilder();
        int n = index + 1;
        while (n > 0) {
            int rem = (n - 1) % 26;
            sb.insert(0, (char) ('A' + rem));
            n = (n - 1) / 26;
        }
        return sb.toString();
    }

    private static char detectDelimiter(String headerLine) {
        int commas = 0;
        int semicolons = 0;
        boolean inQuotes = false;
        for (int i = 0; i < headerLine.length(); i++) {
            char c = headerLine.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (!inQuotes) {
                if (c == ',') commas++;
                else if (c == ';') semicolons++;
            }
        }
        return semicolons > commas ? ';' : ',';
    }

    private static List<String> parseCsvLine(String line, char delimiter) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    current.append(c);
                }
            } else {
                if (c == '"') {
                    inQuotes = true;
                } else if (c == delimiter) {
                    result.add(current.toString().trim());
                    current.setLength(0);
                } else {
                    current.append(c);
                }
            }
        }
        result.add(current.toString().trim());
        return result;
    }

    private static String escapeCsv(String value) {
        if (value == null) return "";
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private static String escapeXml(String value) {
        if (value == null) return "";
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    public static String normalizeHeader(String raw) {
        if (raw == null) return "";
        String lower = raw.trim().toLowerCase(Locale.ROOT)
                .replace('á', 'a')
                .replace('é', 'e')
                .replace('í', 'i')
                .replace('ó', 'o')
                .replace('ú', 'u')
                .replace('ü', 'u')
                .replace('ñ', 'n');
        return lower.replaceAll("[\\s\\-]+", "_").replaceAll("[^a-z0-9_]", "");
    }
}
