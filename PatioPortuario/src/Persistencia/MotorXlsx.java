package Persistencia;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Motor leve e 100% Java puro (sem bibliotecas externas) para criar, ler e editar
 * arquivos .xlsx reais no padrao Office Open XML (compativel com Excel, Numbers e LibreOffice).
 */
public final class MotorXlsx {

    private MotorXlsx() {
    }

    public static void escreverArquivo(Path caminho, Map<String, List<List<String>>> abas, String senhaProtecaoExcel)
            throws IOException {
        Path pai = caminho.getParent();
        if (pai != null && !Files.exists(pai)) {
            Files.createDirectories(pai);
        }
        if (Files.exists(caminho)) {
            caminho.toFile().setWritable(true);
        }
        byte[] bytes = escreverParaBytes(abas, senhaProtecaoExcel);
        Files.write(caminho, bytes);
    }

    public static byte[] escreverParaBytes(Map<String, List<List<String>>> abas, String senhaProtecaoExcel)
            throws IOException {
        if (abas == null || abas.isEmpty()) {
            throw new IllegalArgumentException("A planilha .xlsx precisa ter ao menos uma aba.");
        }

        List<Map.Entry<String, List<List<String>>>> listaAbas = new ArrayList<>(abas.entrySet());
        String hashExcel = CriptografiaPlanilha.gerarHashProtecaoExcel(senhaProtecaoExcel);

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
            adicionarEntrada(zos, "[Content_Types].xml", gerarContentTypesXml(listaAbas.size()));
            adicionarEntrada(zos, "_rels/.rels", gerarRootRelsXml());
            adicionarEntrada(zos, "xl/workbook.xml", gerarWorkbookXml(listaAbas, hashExcel));
            adicionarEntrada(zos, "xl/_rels/workbook.xml.rels", gerarWorkbookRelsXml(listaAbas.size()));
            adicionarEntrada(zos, "xl/styles.xml", gerarStylesXml());

            for (int i = 0; i < listaAbas.size(); i++) {
                List<List<String>> linhas = listaAbas.get(i).getValue();
                adicionarEntrada(zos, "xl/worksheets/sheet" + (i + 1) + ".xml", gerarSheetXml(linhas, hashExcel));
            }
        }
        return baos.toByteArray();
    }

    public static LinkedHashMap<String, List<List<String>>> lerArquivo(Path caminho) throws IOException {
        byte[] bytes = Files.readAllBytes(caminho);
        return lerDeBytes(bytes);
    }

    public static LinkedHashMap<String, List<List<String>>> lerDeBytes(byte[] bytesXlsx) throws IOException {
        Map<String, byte[]> entradasZip = extrairEntradasZip(bytesXlsx);
        LinkedHashMap<String, List<List<String>>> resultado = new LinkedHashMap<>();

        byte[] workbookBytes = entradasZip.get("xl/workbook.xml");
        byte[] relsBytes = entradasZip.get("xl/_rels/workbook.xml.rels");
        if (workbookBytes == null || relsBytes == null) {
            throw new IOException("Arquivo .xlsx invalido: estrutura xl/workbook.xml ausente.");
        }

        List<String> sharedStrings = lerSharedStrings(entradasZip.get("xl/sharedStrings.xml"));
        Map<String, String> relIdParaTarget = lerRelacionamentosWorkbook(relsBytes);
        LinkedHashMap<String, String> nomeAbaParaTarget = lerMapaAbas(workbookBytes, relIdParaTarget);

        for (Map.Entry<String, String> aba : nomeAbaParaTarget.entrySet()) {
            String caminhoInterno = normalizarCaminhoZip(aba.getValue());
            byte[] sheetBytes = entradasZip.get(caminhoInterno);
            if (sheetBytes != null) {
                resultado.put(aba.getKey(), lerSheetXml(sheetBytes, sharedStrings));
            } else {
                resultado.put(aba.getKey(), new ArrayList<>());
            }
        }
        return resultado;
    }

    // ==================== GERACAO OOXML ====================

    private static void adicionarEntrada(ZipOutputStream zos, String nomeEntrada, String conteudoXml) throws IOException {
        ZipEntry entry = new ZipEntry(nomeEntrada);
        zos.putNextEntry(entry);
        zos.write(conteudoXml.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private static String gerarContentTypesXml(int totalAbas) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
        sb.append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">");
        sb.append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>");
        sb.append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>");
        sb.append("<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>");
        sb.append("<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>");
        for (int i = 1; i <= totalAbas; i++) {
            sb.append("<Override PartName=\"/xl/worksheets/sheet").append(i)
                    .append(".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>");
        }
        sb.append("</Types>");
        return sb.toString();
    }

    private static String gerarRootRelsXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                + "</Relationships>";
    }

    private static String gerarWorkbookXml(List<Map.Entry<String, List<List<String>>>> abas, String hashExcel) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
        sb.append("<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" ")
                .append("xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">");
        if (hashExcel != null && !hashExcel.isEmpty()) {
            sb.append("<workbookProtection workbookPassword=\"").append(hashExcel).append("\" lockStructure=\"1\"/>");
        }
        sb.append("<sheets>");
        for (int i = 0; i < abas.size(); i++) {
            String nomeAba = sanitizarNomeAba(abas.get(i).getKey());
            sb.append("<sheet name=\"").append(escaparXml(nomeAba))
                    .append("\" sheetId=\"").append(i + 1)
                    .append("\" r:id=\"rId").append(i + 1).append("\"/>");
        }
        sb.append("</sheets>");
        sb.append("</workbook>");
        return sb.toString();
    }

    private static String gerarWorkbookRelsXml(int totalAbas) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
        sb.append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">");
        for (int i = 1; i <= totalAbas; i++) {
            sb.append("<Relationship Id=\"rId").append(i)
                    .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" ")
                    .append("Target=\"worksheets/sheet").append(i).append(".xml\"/>");
        }
        sb.append("<Relationship Id=\"rId").append(totalAbas + 1)
                .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>");
        sb.append("</Relationships>");
        return sb.toString();
    }

    private static String gerarStylesXml() {
        // Estilo 0 = celula padrao; Estilo 1 = cabecalho naval azul escuro em negrito com texto branco
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                + "<fonts count=\"2\">"
                + "<font><sz val=\"11\"/><color rgb=\"FF0F172A\"/><name val=\"Calibri\"/></font>"
                + "<font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font>"
                + "</fonts>"
                + "<fills count=\"3\">"
                + "<fill><patternFill patternType=\"none\"/></fill>"
                + "<fill><patternFill patternType=\"gray125\"/></fill>"
                + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF1E3A5F\"/><bgColor indexed=\"64\"/></patternFill></fill>"
                + "</fills>"
                + "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>"
                + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
                + "<cellXfs count=\"2\">"
                + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"
                + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\"/>"
                + "</cellXfs>"
                + "</styleSheet>";
    }

    private static String gerarSheetXml(List<List<String>> linhas, String hashExcel) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">");
        sb.append("<sheetData>");

        if (linhas != null) {
            for (int rowIndex = 0; rowIndex < linhas.size(); rowIndex++) {
                int excelRow = rowIndex + 1;
                List<String> colunas = linhas.get(rowIndex);
                sb.append("<row r=\"").append(excelRow).append("\">");
                if (colunas != null) {
                    for (int colIndex = 0; colIndex < colunas.size(); colIndex++) {
                        String ref = indiceParaColunaExcel(colIndex) + excelRow;
                        String valor = colunas.get(colIndex) == null ? "" : colunas.get(colIndex);
                        String estilo = (rowIndex == 0) ? " s=\"1\"" : "";
                        sb.append("<c r=\"").append(ref).append("\"").append(estilo)
                                .append(" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                                .append(escaparXml(valor))
                                .append("</t></is></c>");
                    }
                }
                sb.append("</row>");
            }
        }

        sb.append("</sheetData>");
        if (hashExcel != null && !hashExcel.isEmpty()) {
            sb.append("<sheetProtection password=\"").append(hashExcel)
                    .append("\" sheet=\"1\" objects=\"1\" scenarios=\"1\"/>");
        }
        sb.append("</worksheet>");
        return sb.toString();
    }

    // ==================== LEITURA OOXML ====================

    private static Map<String, byte[]> extrairEntradasZip(byte[] bytesXlsx) throws IOException {
        Map<String, byte[]> mapa = new HashMap<>();
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(bytesXlsx), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            byte[] buffer = new byte[4096];
            while ((entry = zis.getNextEntry()) != null) {
                if (!entry.isDirectory()) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    int lidos;
                    while ((lidos = zis.read(buffer)) != -1) {
                        out.write(buffer, 0, lidos);
                    }
                    mapa.put(entry.getName(), out.toByteArray());
                }
                zis.closeEntry();
            }
        }
        return mapa;
    }

    private static Document parseXml(byte[] xmlBytes) throws IOException {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            DocumentBuilder builder = factory.newDocumentBuilder();
            return builder.parse(new ByteArrayInputStream(xmlBytes));
        } catch (Exception e) {
            throw new IOException("Erro ao interpretar XML interno do arquivo .xlsx.", e);
        }
    }

    private static List<String> lerSharedStrings(byte[] bytes) throws IOException {
        List<String> lista = new ArrayList<>();
        if (bytes == null) {
            return lista;
        }
        Document doc = parseXml(bytes);
        NodeList sis = doc.getElementsByTagNameNS("*", "si");
        for (int i = 0; i < sis.getLength(); i++) {
            Element si = (Element) sis.item(i);
            NodeList ts = si.getElementsByTagNameNS("*", "t");
            StringBuilder texto = new StringBuilder();
            for (int j = 0; j < ts.getLength(); j++) {
                texto.append(ts.item(j).getTextContent());
            }
            lista.add(texto.toString());
        }
        return lista;
    }

    private static Map<String, String> lerRelacionamentosWorkbook(byte[] relsBytes) throws IOException {
        Map<String, String> mapa = new HashMap<>();
        Document doc = parseXml(relsBytes);
        NodeList rels = doc.getElementsByTagNameNS("*", "Relationship");
        for (int i = 0; i < rels.getLength(); i++) {
            Element el = (Element) rels.item(i);
            mapa.put(el.getAttribute("Id"), el.getAttribute("Target"));
        }
        return mapa;
    }

    private static LinkedHashMap<String, String> lerMapaAbas(byte[] workbookBytes, Map<String, String> rels)
            throws IOException {
        LinkedHashMap<String, String> mapa = new LinkedHashMap<>();
        Document doc = parseXml(workbookBytes);
        NodeList sheets = doc.getElementsByTagNameNS("*", "sheet");
        for (int i = 0; i < sheets.getLength(); i++) {
            Element el = (Element) sheets.item(i);
            String nome = el.getAttribute("name");
            String rId = el.getAttributeNS("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id");
            if (rId == null || rId.isEmpty()) {
                rId = el.getAttribute("r:id");
            }
            String target = rels.get(rId);
            if (target != null) {
                mapa.put(nome, target);
            }
        }
        return mapa;
    }

    private static List<List<String>> lerSheetXml(byte[] sheetBytes, List<String> sharedStrings) throws IOException {
        List<List<String>> linhas = new ArrayList<>();
        Document doc = parseXml(sheetBytes);
        NodeList rows = doc.getElementsByTagNameNS("*", "row");

        for (int i = 0; i < rows.getLength(); i++) {
            Element rowEl = (Element) rows.item(i);
            NodeList cells = rowEl.getElementsByTagNameNS("*", "c");
            List<String> linha = new ArrayList<>();

            for (int j = 0; j < cells.getLength(); j++) {
                Element cell = (Element) cells.item(j);
                String ref = cell.getAttribute("r");
                int colIdx = extrairIndiceColuna(ref, linha.size());
                while (linha.size() <= colIdx) {
                    linha.add("");
                }
                linha.set(colIdx, extrairValorCelula(cell, sharedStrings));
            }
            linhas.add(linha);
        }
        return linhas;
    }

    private static String extrairValorCelula(Element cell, List<String> sharedStrings) {
        String tipo = cell.getAttribute("t");
        if ("inlineStr".equals(tipo)) {
            NodeList ts = cell.getElementsByTagNameNS("*", "t");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < ts.getLength(); i++) {
                sb.append(ts.item(i).getTextContent());
            }
            return sb.toString();
        }
        NodeList vs = cell.getElementsByTagNameNS("*", "v");
        String bruto = vs.getLength() > 0 ? vs.item(0).getTextContent() : "";
        if ("s".equals(tipo)) {
            try {
                int idx = Integer.parseInt(bruto.trim());
                return (idx >= 0 && idx < sharedStrings.size()) ? sharedStrings.get(idx) : "";
            } catch (NumberFormatException e) {
                return "";
            }
        }
        if ("b".equals(tipo)) {
            return "1".equals(bruto.trim()) ? "true" : "false";
        }
        return bruto;
    }

    // ==================== UTILITARIOS ====================

    private static String normalizarCaminhoZip(String target) {
        String limpo = target.startsWith("/") ? target.substring(1) : target;
        if (!limpo.startsWith("xl/")) {
            limpo = "xl/" + limpo;
        }
        return limpo;
    }

    private static String indiceParaColunaExcel(int indiceZero) {
        StringBuilder sb = new StringBuilder();
        int n = indiceZero;
        while (n >= 0) {
            sb.insert(0, (char) ('A' + (n % 26)));
            n = (n / 26) - 1;
        }
        return sb.toString();
    }

    private static int extrairIndiceColuna(String referenciaCelula, int fallback) {
        if (referenciaCelula == null || referenciaCelula.isEmpty()) {
            return fallback;
        }
        int col = 0;
        boolean achouLetra = false;
        for (int i = 0; i < referenciaCelula.length(); i++) {
            char c = referenciaCelula.charAt(i);
            if (c >= 'A' && c <= 'Z') {
                col = col * 26 + (c - 'A' + 1);
                achouLetra = true;
            } else if (c >= 'a' && c <= 'z') {
                col = col * 26 + (c - 'a' + 1);
                achouLetra = true;
            } else {
                break;
            }
        }
        return achouLetra ? (col - 1) : fallback;
    }

    private static String sanitizarNomeAba(String nome) {
        String limpo = (nome == null || nome.isBlank()) ? "Planilha" : nome.replaceAll("[\\\\/?*\\[\\]:]", "_");
        return limpo.length() > 31 ? limpo.substring(0, 31) : limpo;
    }

    private static String escaparXml(String texto) {
        if (texto == null) {
            return "";
        }
        return texto.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
