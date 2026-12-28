package br.com.nord_tool_backend.service.financeiro.importacao;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** CSV (ou TXT separado) de qualquer banco: separador, codificação e colunas achados sozinhos. SPEC-39 E03. */
@Component
@Order(30)
public class LeitorCsv implements LeitorExtrato {

    private static final char[] SEPARADORES = {';', ',', '\t', '|'};

    @Override
    public String formato() {
        return "CSV";
    }

    @Override
    public boolean reconhece(String nomeArquivo, byte[] conteudo) {
        String nome = nomeArquivo == null ? "" : nomeArquivo.toLowerCase(Locale.ROOT);
        if (nome.endsWith(".csv") || nome.endsWith(".txt")) return true;
        if (conteudo.length < 4 || conteudo[0] == 'P' && conteudo[1] == 'K' || (conteudo[0] & 0xFF) == 0xD0 || conteudo[0] == '%') return false;
        String inicio = texto(conteudo);
        String primeira = inicio.lines().findFirst().orElse("");
        return separador(inicio) != 0 && !primeira.contains("\u0000");
    }

    @Override
    public List<MovimentoExtrato> ler(byte[] conteudo) {
        String texto = texto(conteudo);
        char sep = separador(texto);
        if (sep == 0) throw new ExtratoIlegivelException("Não reconheci o separador das colunas do CSV.");
        List<List<String>> linhas = new ArrayList<>();
        texto.lines().forEach(l -> linhas.add(campos(l, sep)));
        return LeituraTabela.ler(linhas);
    }

    static String texto(byte[] conteudo) {
        int inicio = conteudo.length >= 3 && (conteudo[0] & 0xFF) == 0xEF && (conteudo[1] & 0xFF) == 0xBB && (conteudo[2] & 0xFF) == 0xBF ? 3 : 0;
        Charset cs = utf8Valido(conteudo) ? StandardCharsets.UTF_8 : Charset.forName("windows-1252");
        return new String(conteudo, inicio, conteudo.length - inicio, cs);
    }

    static boolean utf8Valido(byte[] conteudo) {
        try {
            StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(conteudo));
            return true;
        } catch (CharacterCodingException e) {
            return false;
        }
    }

    /** O separador que mais aparece, do mesmo jeito, nas primeiras linhas com conteúdo. */
    static char separador(String texto) {
        List<String> linhas = texto.lines().filter(l -> !l.isBlank()).limit(15).toList();
        char melhor = 0;
        int maior = 0;
        for (char s : SEPARADORES) {
            int total = 0;
            for (String l : linhas) total += campos(l, s).size() - 1;
            if (total > maior) {
                maior = total;
                melhor = s;
            }
        }
        return maior >= linhas.size() ? melhor : 0;
    }

    /** Campos de uma linha, respeitando aspas ("a;b" é um campo só). */
    static List<String> campos(String linha, char sep) {
        List<String> campos = new ArrayList<>();
        StringBuilder atual = new StringBuilder();
        boolean aspas = false;
        for (int i = 0; i < linha.length(); i++) {
            char c = linha.charAt(i);
            if (c == '"') {
                if (aspas && i + 1 < linha.length() && linha.charAt(i + 1) == '"') {
                    atual.append('"');
                    i++;
                } else {
                    aspas = !aspas;
                }
            } else if (c == sep && !aspas) {
                campos.add(atual.toString().trim());
                atual.setLength(0);
            } else {
                atual.append(c);
            }
        }
        campos.add(atual.toString().trim());
        return campos;
    }
}
