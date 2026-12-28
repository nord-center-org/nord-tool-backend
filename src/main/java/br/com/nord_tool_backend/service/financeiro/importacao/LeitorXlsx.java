package br.com.nord_tool_backend.service.financeiro.importacao;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Planilha do banco (XLSX ou XLS): lê a primeira aba que tiver as colunas de data e valor. SPEC-39 E03. */
@Component
@Order(20)
public class LeitorXlsx implements LeitorExtrato {

    private static final int LINHAS_MAXIMAS = 10000;
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Override
    public String formato() {
        return "XLSX";
    }

    @Override
    public boolean reconhece(String nomeArquivo, byte[] conteudo) {
        if (conteudo.length < 4) return false;
        boolean zip = conteudo[0] == 'P' && conteudo[1] == 'K';
        boolean ole = (conteudo[0] & 0xFF) == 0xD0 && (conteudo[1] & 0xFF) == 0xCF && (conteudo[2] & 0xFF) == 0x11 && (conteudo[3] & 0xFF) == 0xE0;
        return zip || ole;
    }

    @Override
    public List<MovimentoExtrato> ler(byte[] conteudo) {
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(conteudo))) {
            DataFormatter formato = new DataFormatter();
            ExtratoIlegivelException ultimo = null;
            for (int s = 0; s < wb.getNumberOfSheets(); s++) {
                try {
                    return LeituraTabela.ler(linhas(wb.getSheetAt(s), formato));
                } catch (ExtratoIlegivelException e) {
                    ultimo = e;
                }
            }
            throw ultimo != null ? ultimo : new ExtratoIlegivelException("A planilha não tem abas.");
        } catch (IOException | RuntimeException e) {
            if (e instanceof ExtratoIlegivelException ilegivel) throw ilegivel;
            throw new ExtratoIlegivelException("Não consegui abrir a planilha do extrato.");
        }
    }

    private static List<List<String>> linhas(Sheet aba, DataFormatter formato) {
        List<List<String>> linhas = new ArrayList<>();
        for (Row r : aba) {
            if (linhas.size() >= LINHAS_MAXIMAS) break;
            List<String> celulas = new ArrayList<>();
            for (int c = 0; c < Math.max(0, r.getLastCellNum()); c++) celulas.add(texto(r.getCell(c), formato));
            linhas.add(celulas);
        }
        return linhas;
    }

    private static String texto(Cell cell, DataFormatter formato) {
        if (cell == null) return "";
        CellType tipo = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
        if (tipo == CellType.NUMERIC) {
            if (DateUtil.isCellDateFormatted(cell)) return cell.getLocalDateTimeCellValue().toLocalDate().format(DIA);
            return BigDecimal.valueOf(cell.getNumericCellValue()).toPlainString();
        }
        if (tipo == CellType.STRING) return cell.getStringCellValue();
        return formato.formatCellValue(cell);
    }
}
