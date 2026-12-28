package br.com.nord_tool_backend.service.financeiro.importacao;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** OFX (SGML da versão 1 ou XML da 2), o formato que quase todo banco exporta. SPEC-39 E03. */
@Component
@Order(10)
public class LeitorOfx implements LeitorExtrato {

    private static final Pattern TRANSACAO = Pattern.compile("<STMTTRN>(.*?)(?=</STMTTRN>|<STMTTRN>|</BANKTRANLIST>|$)",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern CHARSET = Pattern.compile("CHARSET:\\s*(\\S+)", Pattern.CASE_INSENSITIVE);

    @Override
    public String formato() {
        return "OFX";
    }

    @Override
    public boolean reconhece(String nomeArquivo, byte[] conteudo) {
        String inicio = new String(conteudo, 0, Math.min(conteudo.length, 2048), StandardCharsets.ISO_8859_1).toUpperCase(Locale.ROOT);
        return inicio.contains("OFXHEADER") || inicio.contains("<OFX>");
    }

    @Override
    public List<MovimentoExtrato> ler(byte[] conteudo) {
        String texto = new String(conteudo, charset(conteudo));
        List<MovimentoExtrato> lista = new ArrayList<>();
        Matcher m = TRANSACAO.matcher(texto);
        while (m.find()) {
            String bloco = m.group(1);
            Optional<LocalDate> data = tag(bloco, "DTPOSTED").flatMap(LeitorOfx::data);
            Optional<BigDecimal> valor = tag(bloco, "TRNAMT").flatMap(LeituraTabela::numero);
            if (data.isEmpty() || valor.isEmpty() || valor.get().signum() == 0) continue;
            String memo = tag(bloco, "MEMO").orElse("");
            String nome = tag(bloco, "NAME").orElse("");
            String descricao = memo.isBlank() ? nome : (nome.isBlank() || memo.contains(nome) ? memo : nome + " " + memo);
            lista.add(new MovimentoExtrato(data.get(), descricao.trim(), valor.get()));
        }
        if (lista.isEmpty() && !texto.toUpperCase(Locale.ROOT).contains("<STMTTRN>")) {
            throw new ExtratoIlegivelException("O arquivo OFX não tem movimentações.");
        }
        return lista;
    }

    private static Optional<String> tag(String bloco, String nome) {
        Matcher m = Pattern.compile("<" + nome + ">([^<\\r\\n]*)", Pattern.CASE_INSENSITIVE).matcher(bloco);
        return m.find() ? Optional.of(desfazerEntidades(m.group(1).trim())) : Optional.empty();
    }

    private static String desfazerEntidades(String s) {
        return s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">");
    }

    /** 20261203, 20261203120000 ou 20261203120000[-3:BRT]: só o dia importa. */
    static Optional<LocalDate> data(String texto) {
        if (texto.length() < 8) return Optional.empty();
        try {
            return Optional.of(LocalDate.of(Integer.parseInt(texto.substring(0, 4)), Integer.parseInt(texto.substring(4, 6)),
                    Integer.parseInt(texto.substring(6, 8))));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    private static Charset charset(byte[] conteudo) {
        String cabecalho = new String(conteudo, 0, Math.min(conteudo.length, 1024), StandardCharsets.ISO_8859_1);
        Matcher m = CHARSET.matcher(cabecalho);
        if (cabecalho.contains("encoding=\"UTF-8\"") || cabecalho.contains("encoding='UTF-8'")) return StandardCharsets.UTF_8;
        if (m.find() && m.group(1).contains("1252")) return Charset.forName("windows-1252");
        return LeitorCsv.utf8Valido(conteudo) ? StandardCharsets.UTF_8 : Charset.forName("windows-1252");
    }
}
