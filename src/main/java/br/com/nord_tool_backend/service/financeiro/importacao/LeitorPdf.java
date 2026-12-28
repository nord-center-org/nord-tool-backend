package br.com.nord_tool_backend.service.financeiro.importacao;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Extrato em PDF (SPEC-39 E04): tira o texto no próprio servidor, sem serviço externo nem IA (P3), e lê as linhas por
 * {@link LeituraTextoExtrato}. PDF escaneado, protegido por senha ou grande demais é recusado com aviso para baixar o OFX.
 */
@Component
@Order(15)
public class LeitorPdf implements LeitorExtrato {

    static final int PAGINAS_MAXIMAS = 60;
    private static final byte[] ASSINATURA = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    @Override
    public String formato() {
        return "PDF";
    }

    @Override
    public boolean reconhece(String nomeArquivo, byte[] conteudo) {
        if (conteudo.length < ASSINATURA.length) return false;
        for (int i = 0; i < ASSINATURA.length; i++) {
            if (conteudo[i] != ASSINATURA[i]) return false;
        }
        return true;
    }

    @Override
    public List<MovimentoExtrato> ler(byte[] conteudo) {
        String texto;
        try (PDDocument doc = Loader.loadPDF(conteudo)) {
            if (doc.getNumberOfPages() > PAGINAS_MAXIMAS) {
                throw new ExtratoIlegivelException("O PDF tem mais de " + PAGINAS_MAXIMAS + " páginas. Baixe um período menor ou o OFX.");
            }
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            texto = stripper.getText(doc);
        } catch (InvalidPasswordException e) {
            throw new ExtratoIlegivelException("O PDF está protegido por senha. Baixe o extrato sem senha ou em OFX.");
        } catch (IOException e) {
            throw new ExtratoIlegivelException("Não consegui abrir este PDF. Baixe o extrato em OFX no app ou site do banco.");
        }
        if (texto.isBlank()) {
            throw new ExtratoIlegivelException("Este PDF é só imagem (escaneado), sem texto para ler. Baixe o extrato em OFX.");
        }
        return LeituraTextoExtrato.ler(texto);
    }
}
