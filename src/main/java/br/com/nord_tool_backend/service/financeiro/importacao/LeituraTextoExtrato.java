package br.com.nord_tool_backend.service.financeiro.importacao;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lê as movimentações do texto de um extrato (o que sai do PDF), linha a linha, por um perfil genérico: a linha começa
 * com a data (dd/MM ou dd/MM/aaaa), tem a descrição e termina com o valor, às vezes seguido do saldo. O sinal vem de
 * "-", "D" ou "C". Saldos, totais e linhas sem valor ficam de fora. SPEC-39 E04.
 */
public final class LeituraTextoExtrato {

    private static final String VALOR = "(?:R\\$\\s?)?-?\\s?(?:\\d{1,3}(?:\\.\\d{3})+|\\d+),\\d{2}\\s?[-DC]?";
    private static final Pattern LINHA = Pattern.compile(
            "^\\s*(\\d{2}/\\d{2}(?:/\\d{2,4})?)\\s+(.+?)\\s+(" + VALOR + ")(?:\\s+(" + VALOR + "))?\\s*$");
    private static final Pattern DATA_COMPLETA = Pattern.compile("\\b(\\d{2}/\\d{2}/\\d{4})\\b");
    private static final Pattern SALDO = Pattern.compile("^(saldo|s a l d o|total|subtotal|resumo)\\b.*");
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private LeituraTextoExtrato() {
    }

    public static List<MovimentoExtrato> ler(String texto) {
        LocalDate referencia = ultimaDataCompleta(texto);
        List<MovimentoExtrato> lista = new ArrayList<>();
        boolean temSaida = false;
        for (String linha : texto.split("\\R")) {
            Matcher m = LINHA.matcher(linha);
            if (!m.matches()) continue;
            String descricao = m.group(2).trim();
            if (SALDO.matcher(LeituraTabela.normalizar(descricao)).matches()) continue;
            Optional<LocalDate> data = data(m.group(1), referencia);
            Optional<BigDecimal> valor = valor(m.group(3));
            if (data.isEmpty() || valor.isEmpty() || valor.get().signum() == 0) continue;
            temSaida |= valor.get().signum() < 0;
            lista.add(new MovimentoExtrato(data.get(), descricao, valor.get()));
        }
        if (lista.isEmpty()) {
            throw new ExtratoIlegivelException("Não reconheci as movimentações deste PDF. Baixe o extrato em OFX no app ou site do banco.");
        }
        if (!temSaida) {
            throw new ExtratoIlegivelException("Neste PDF não deu para saber o que é entrada e o que é saída. Baixe o extrato em OFX.");
        }
        return lista;
    }

    /** "C" ou sem marca = entrada; "-" ou "D" = saída. */
    static Optional<BigDecimal> valor(String texto) {
        String t = texto.trim();
        boolean credito = t.endsWith("C");
        Optional<BigDecimal> v = LeituraTabela.numero(credito ? t.substring(0, t.length() - 1) : t);
        return credito ? v.map(BigDecimal::abs) : v;
    }

    /** dd/MM sem ano usa o ano da data mais nova do extrato; mês depois dela é do ano anterior. */
    static Optional<LocalDate> data(String texto, LocalDate referencia) {
        try {
            if (texto.length() == 5) {
                if (referencia == null) return Optional.empty();
                int dia = Integer.parseInt(texto.substring(0, 2));
                int mes = Integer.parseInt(texto.substring(3, 5));
                int ano = mes > referencia.getMonthValue() ? referencia.getYear() - 1 : referencia.getYear();
                return Optional.of(LocalDate.of(ano, mes, dia));
            }
            return LeituraTabela.data(texto);
        } catch (DateTimeException | NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static LocalDate ultimaDataCompleta(String texto) {
        LocalDate maior = null;
        Matcher m = DATA_COMPLETA.matcher(texto);
        while (m.find()) {
            try {
                LocalDate d = LocalDate.parse(m.group(1), DIA);
                if (maior == null || d.isAfter(maior)) maior = d;
            } catch (DateTimeException ignored) {
                // não é data
            }
        }
        return maior;
    }
}
