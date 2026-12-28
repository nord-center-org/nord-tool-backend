package br.com.nord_tool_backend.service.financeiro.importacao;

import br.com.nord_tool_backend.domain.FinanceiroCategoria;
import br.com.nord_tool_backend.domain.FinanceiroRegraCategoria;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Escolhe a categoria de uma movimentação do extrato (SPEC-39 E05), nesta ordem:
 * 1) regra da própria pessoa (a de padrão mais longo que a descrição contém, do mesmo tipo);
 * 2) palavras comuns de extrato para as categorias que a pessoa já tem (pelo nome);
 * 3) nada: fica em "A classificar".
 */
public final class CategorizadorExtrato {

    /** Palavra inteira (ou expressão) no extrato → nomes de categoria que podem recebê-la (o primeiro que a pessoa tiver, do mesmo tipo). */
    private record Palavra(String tipo, List<String> palavras, List<String> categorias) {
    }

    private static final List<Palavra> PADRAO = List.of(
            new Palavra("ENTRADA", List.of("salario", "folha pagamento", "pagto salario", "vencimentos", "decimo terceiro"), List.of("salario")),
            new Palavra("SAIDA", List.of("pagamento fatura", "pag fatura", "pgto fatura", "fatura cartao", "pagto cartao"), List.of("fatura", "cartao")),
            new Palavra("SAIDA", List.of("aluguel", "condominio", "iptu", "financiamento imob"), List.of("moradia", "aluguel", "casa")),
            new Palavra("SAIDA", List.of("netflix", "spotify", "amazon prime", "prime video", "disney", "hbo", "max com", "globoplay",
                    "youtube", "apple com bill", "icloud", "google one", "deezer", "paramount", "assinatura"), List.of("assinaturas", "assinatura")),
            new Palavra("SAIDA", List.of("energia", "enel", "cemig", "copel", "light", "sabesp", "saneamento", "agua", "comgas", "gas natural",
                    "internet", "vivo", "claro", "tim ", "oi fibra"), List.of("contas da casa", "contas", "casa")),
            new Palavra("SAIDA", List.of("aplicacao", "cdb", "tesouro direto", "corretora", "investimento", "lci", "lca"), List.of("investimentos", "investimento")),
            new Palavra("SAIDA", List.of("supermercado", "mercado", "atacadao", "assai", "carrefour", "pao de acucar", "hortifruti"), List.of("mercado", "supermercado", "alimentacao")),
            new Palavra("SAIDA", List.of("posto", "combustivel", "shell", "ipiranga", "petrobras", "br mania"), List.of("combustivel", "transporte", "carro")),
            new Palavra("SAIDA", List.of("uber", "metro", "bilhete unico", "estacionamento", "pedagio", "sem parar"), List.of("transporte", "mobilidade")),
            new Palavra("SAIDA", List.of("ifood", "rappi", "restaurante", "lanchonete", "padaria", "burger", "pizzaria"), List.of("alimentacao", "restaurante", "lazer")),
            new Palavra("SAIDA", List.of("farmacia", "drogaria", "droga raia", "drogasil", "pague menos"), List.of("saude", "farmacia")));

    private CategorizadorExtrato() {
    }

    public static Optional<Long> categoria(MovimentoExtrato m, List<FinanceiroCategoria> categorias, List<FinanceiroRegraCategoria> regras) {
        String tipo = m.entrada() ? "ENTRADA" : "SAIDA";
        String texto = " " + padrao(m.descricao()) + " ";
        for (FinanceiroRegraCategoria r : regras) {
            if (tipo.equals(r.getCdTipo()) && !r.getDsPadrao().isBlank() && texto.contains(" " + r.getDsPadrao() + " ")
                    && ativa(categorias, r.getIdCategoria(), tipo)) {
                return Optional.of(r.getIdCategoria());
            }
        }
        for (Palavra p : PADRAO) {
            if (!p.tipo().equals(tipo) || p.palavras().stream().noneMatch(w -> texto.contains(" " + w.trim() + " "))) continue;
            for (String nome : p.categorias()) {
                Optional<Long> achada = categorias.stream()
                        .filter(c -> tipo.equals(c.getCdTipo()) && !Boolean.FALSE.equals(c.getInAtivo()) && padrao(c.getNmCategoria()).equals(nome))
                        .map(FinanceiroCategoria::getId).findFirst();
                if (achada.isPresent()) return achada;
            }
        }
        return Optional.empty();
    }

    /**
     * A descrição como padrão de regra: sem acento, minúscula, sem números e sem pontuação, porque o extrato põe
     * data, valor ou código no meio ("PIX ENVIADO 27/11 FULANO" e "PIX ENVIADO 03/12 FULANO" são o mesmo padrão).
     */
    public static String padrao(String descricao) {
        if (descricao == null) return "";
        String s = Normalizer.normalize(descricao, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        s = s.replaceAll("[0-9]+", " ").replaceAll("[^a-z]+", " ").trim().replaceAll("\\s+", " ");
        return s.length() > 200 ? s.substring(0, 200).trim() : s;
    }

    private static boolean ativa(List<FinanceiroCategoria> categorias, Long id, String tipo) {
        return categorias.stream().anyMatch(c -> c.getId().equals(id) && tipo.equals(c.getCdTipo()) && !Boolean.FALSE.equals(c.getInAtivo()));
    }
}
