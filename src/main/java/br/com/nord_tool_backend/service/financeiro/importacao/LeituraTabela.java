package br.com.nord_tool_backend.service.financeiro.importacao;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Lê um extrato em tabela (CSV ou XLSX): acha a linha de cabeçalho e as colunas de data, descrição e valor
 * (ou crédito e débito) pelo nome, em qualquer banco. Linhas de saldo e sem data ou valor ficam de fora.
 */
public final class LeituraTabela {

    private static final int LINHAS_PARA_CABECALHO = 30;
    private static final Pattern SALDO = Pattern.compile("^(saldo|s a l d o|saldo do dia|saldo anterior|saldo final|total)\\b.*");
    private static final DateTimeFormatter[] DATAS = {
            DateTimeFormatter.ofPattern("dd/MM/yyyy"), DateTimeFormatter.ofPattern("d/M/yyyy"), DateTimeFormatter.ofPattern("dd/MM/yy"),
            DateTimeFormatter.ISO_LOCAL_DATE, DateTimeFormatter.ofPattern("dd-MM-yyyy"), DateTimeFormatter.ofPattern("dd.MM.yyyy")};

    private LeituraTabela() {
    }

    /** Colunas achadas no cabeçalho; -1 quando não há. */
    record Colunas(int data, int descricao, int valor, int credito, int debito, int tipo) {
        boolean completa() {
            return data >= 0 && (valor >= 0 || credito >= 0 || debito >= 0);
        }
    }

    public static List<MovimentoExtrato> ler(List<List<String>> linhas) {
        for (int i = 0; i < Math.min(LINHAS_PARA_CABECALHO, linhas.size()); i++) {
            Colunas c = colunas(linhas.get(i));
            if (c.completa()) return movimentos(linhas.subList(i + 1, linhas.size()), c);
        }
        throw new ExtratoIlegivelException("Não achei as colunas de data e valor no extrato. Baixe em OFX ou confira o cabeçalho.");
    }

    static Colunas colunas(List<String> cabecalho) {
        int data = -1, descricao = -1, valor = -1, credito = -1, debito = -1, tipo = -1;
        for (int i = 0; i < cabecalho.size(); i++) {
            String h = normalizar(cabecalho.get(i));
            if (h.isEmpty()) continue;
            if (data < 0 && (h.startsWith("data") || h.equals("date") || h.equals("dia")) && !h.contains("balancete")) data = i;
            else if (descricao < 0 && (h.startsWith("descri") || h.startsWith("historico") || h.equals("lancamento")
                    || h.startsWith("lancamentos") || h.startsWith("memo") || h.startsWith("estabelecimento") || h.equals("detalhes")
                    || h.startsWith("description") || h.equals("title"))) descricao = i;
            else if (credito < 0 && (h.startsWith("credito") || h.startsWith("entrada") || h.equals("credit"))) credito = i;
            else if (debito < 0 && (h.startsWith("debito") || h.startsWith("saida") || h.equals("debit"))) debito = i;
            else if (valor < 0 && (h.startsWith("valor") || h.equals("amount") || h.equals("value")) && !h.contains("saldo")) valor = i;
            else if (tipo < 0 && (h.equals("tipo") || h.equals("d c") || h.equals("c d"))) tipo = i;
        }
        return new Colunas(data, descricao, valor, credito, debito, tipo);
    }

    private static List<MovimentoExtrato> movimentos(List<List<String>> linhas, Colunas c) {
        List<MovimentoExtrato> lista = new ArrayList<>();
        for (List<String> l : linhas) {
            Optional<LocalDate> data = data(celula(l, c.data()));
            if (data.isEmpty()) continue;
            String descricao = celula(l, c.descricao()).trim();
            if (SALDO.matcher(normalizar(descricao)).matches()) continue;
            Optional<BigDecimal> valor = valor(l, c);
            if (valor.isEmpty() || valor.get().signum() == 0) continue;
            lista.add(new MovimentoExtrato(data.get(), descricao, valor.get()));
        }
        return lista;
    }

    private static Optional<BigDecimal> valor(List<String> l, Colunas c) {
        if (c.valor() >= 0) {
            Optional<BigDecimal> v = numero(celula(l, c.valor()));
            if (v.isPresent() && c.tipo() >= 0 && normalizar(celula(l, c.tipo())).startsWith("d")) return Optional.of(v.get().abs().negate());
            if (v.isPresent()) return v;
        }
        Optional<BigDecimal> credito = c.credito() >= 0 ? numero(celula(l, c.credito())) : Optional.empty();
        if (credito.isPresent() && credito.get().signum() != 0) return Optional.of(credito.get().abs());
        Optional<BigDecimal> debito = c.debito() >= 0 ? numero(celula(l, c.debito())) : Optional.empty();
        return debito.map(d -> d.abs().negate());
    }

    private static String celula(List<String> l, int i) {
        return i >= 0 && i < l.size() && l.get(i) != null ? l.get(i) : "";
    }

    public static Optional<LocalDate> data(String texto) {
        String t = texto == null ? "" : texto.trim();
        if (t.length() > 10 && t.charAt(10) == ' ') t = t.substring(0, 10);
        for (DateTimeFormatter f : DATAS) {
            try {
                return Optional.of(LocalDate.parse(t, f));
            } catch (DateTimeParseException ignored) {
                // tenta o próximo formato
            }
        }
        return Optional.empty();
    }

    /** "1.234,56", "-1234.56", "R$ 1.234,56 D", "(12,00)" → número com sinal. */
    public static Optional<BigDecimal> numero(String texto) {
        if (texto == null) return Optional.empty();
        String t = texto.trim().replace("R$", "").replace("\u00a0", "").replace(" ", "");
        if (t.isEmpty()) return Optional.empty();
        boolean negativo = t.startsWith("-") || t.endsWith("-") || (t.startsWith("(") && t.endsWith(")"))
                || t.toUpperCase(Locale.ROOT).endsWith("D");
        t = t.replaceAll("[^0-9,.]", "");
        if (t.isEmpty()) return Optional.empty();
        int virgula = t.lastIndexOf(',');
        int ponto = t.lastIndexOf('.');
        if (virgula > ponto) t = t.replace(".", "").replace(',', '.');
        else if (ponto > virgula && virgula >= 0) t = t.replace(",", "");
        else if (virgula < 0 && t.indexOf('.') != t.lastIndexOf('.')) t = t.replace(".", "");
        try {
            BigDecimal v = new BigDecimal(t);
            return Optional.of(negativo ? v.negate() : v);
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    static String normalizar(String texto) {
        if (texto == null) return "";
        String s = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        return s.replaceAll("[^a-z0-9]+", " ").trim();
    }
}
