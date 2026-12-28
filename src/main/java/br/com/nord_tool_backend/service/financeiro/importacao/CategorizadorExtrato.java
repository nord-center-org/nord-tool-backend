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
 * 3) nada: a categoria a criar ({@link #categoriaParaCriar}) ou "A classificar".
 */
public final class CategorizadorExtrato {

    /**
     * Palavra inteira (ou expressão) no extrato → nomes de categoria que podem recebê-la (o primeiro que a pessoa tiver,
     * do mesmo tipo) e, se ela não tiver nenhuma, a categoria a criar (SPEC-39 E15, P13), com o nome das planilhas de
     * controle mensal mais usadas e o jeito de projetar.
     */
    private record Palavra(String tipo, List<String> palavras, List<String> categorias, String criar, String projecao) {
    }

    /** Uma categoria que o NordTool cria sozinho quando a pessoa ainda não tem uma para esse tipo de gasto. */
    public record CategoriaNova(String nome, String tipo, String projecao) {
    }

    private static final String MEDIA = "VARIAVEL_MEDIA";
    private static final String MANUAL = "MANUAL";

    private static final List<Palavra> PADRAO = List.of(
            new Palavra("ENTRADA", List.of("salario", "folha pagamento", "pagto salario", "vencimentos", "decimo terceiro"), List.of("salario"),
                    "Salário", "FIXA_MEDIA"),
            new Palavra("ENTRADA", List.of("rendimento", "rendimentos", "rend pago", "juros recebidos", "dividendos", "jcp", "proventos"),
                    List.of("rendimentos", "investimentos"), "Rendimentos", MANUAL),
            new Palavra("ENTRADA", List.of("estorno", "reembolso", "devolucao", "cashback"), List.of("estornos", "reembolsos"), "Estornos", MANUAL),
            new Palavra("SAIDA", List.of("pagamento fatura", "pag fatura", "pgto fatura", "fatura cartao", "pagto cartao"),
                    List.of("fatura do cartao", "fatura", "cartao"), "Fatura do cartão", MEDIA),
            new Palavra("SAIDA", List.of("aluguel", "condominio", "iptu", "financiamento imob"), List.of("moradia", "aluguel", "casa"), "Moradia", MEDIA),
            new Palavra("SAIDA", List.of("netflix", "spotify", "amazon prime", "prime video", "disney", "hbo", "max com", "globoplay",
                    "youtube", "apple com bill", "icloud", "google one", "deezer", "paramount", "assinatura"), List.of("assinaturas", "assinatura"),
                    "Assinaturas", MEDIA),
            new Palavra("SAIDA", List.of("energia", "enel", "cemig", "copel", "light", "sabesp", "saneamento", "agua", "comgas", "gas natural",
                    "internet", "vivo", "claro", "tim ", "oi fibra"), List.of("contas da casa", "contas", "casa"), "Contas da casa", MEDIA),
            new Palavra("SAIDA", List.of("aplicacao", "cdb", "tesouro direto", "corretora", "investimento", "lci", "lca"),
                    List.of("investimentos", "investimento"), "Investimentos", MANUAL),
            // antes de Mercado: "mercado livre" é compra, não supermercado
            new Palavra("SAIDA", List.of("amazon", "mercado livre", "mercadolivre", "shopee", "magalu", "magazine luiza", "americanas",
                    "aliexpress", "shein", "renner", "riachuelo"), List.of("compras"), "Compras", MEDIA),
            new Palavra("SAIDA", List.of("supermercado", "mercado", "atacadao", "assai", "carrefour", "pao de acucar", "hortifruti"),
                    List.of("mercado", "supermercado", "alimentacao"), "Mercado", MEDIA),
            new Palavra("SAIDA", List.of("posto", "combustivel", "shell", "ipiranga", "petrobras", "br mania"), List.of("combustivel", "transporte", "carro"),
                    "Combustível", MEDIA),
            new Palavra("SAIDA", List.of("uber", "metro", "bilhete unico", "estacionamento", "pedagio", "sem parar", "taxi", "onibus"),
                    List.of("transporte", "mobilidade"), "Transporte", MEDIA),
            new Palavra("SAIDA", List.of("ifood", "rappi", "restaurante", "lanchonete", "padaria", "burger", "pizzaria"),
                    List.of("alimentacao fora", "alimentacao", "restaurante", "lazer"), "Alimentação fora", MEDIA),
            new Palavra("SAIDA", List.of("farmacia", "drogaria", "droga raia", "drogasil", "pague menos", "hospital", "clinica", "laboratorio",
                    "unimed", "amil", "hapvida", "dentista", "odonto"), List.of("saude", "farmacia"), "Saúde", MEDIA),
            new Palavra("SAIDA", List.of("escola", "colegio", "faculdade", "universidade", "curso", "udemy", "alura", "livraria"),
                    List.of("educacao"), "Educação", MEDIA),
            new Palavra("SAIDA", List.of("cinema", "ingresso", "ingressos", "sympla", "eventim", "steam", "playstation", "xbox", "nintendo"),
                    List.of("lazer"), "Lazer", MEDIA),
            new Palavra("SAIDA", List.of("petz", "cobasi", "petshop", "pet shop", "veterinario", "veterinaria"), List.of("pets", "pet"), "Pets", MEDIA),
            new Palavra("SAIDA", List.of("hotel", "pousada", "airbnb", "booking", "decolar", "latam", "gol linhas", "azul linhas", "passagem"),
                    List.of("viagem", "viagens"), "Viagem", MEDIA),
            new Palavra("SAIDA", List.of("barbearia", "salao", "cabeleireiro", "manicure", "estetica", "academia", "smart fit", "smartfit"),
                    List.of("cuidados pessoais", "beleza"), "Cuidados pessoais", MEDIA),
            new Palavra("SAIDA", List.of("tarifa", "iof", "anuidade", "juros", "multa", "ipva", "licenciamento", "darf", "imposto", "cesta servicos"),
                    List.of("impostos e tarifas", "tarifas", "impostos"), "Impostos e tarifas", MEDIA));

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
        // o primeiro tipo de gasto reconhecido decide: sem categoria para ele, a E15 cria (em vez de cair num tipo errado)
        Optional<Palavra> grupo = PADRAO.stream()
                .filter(p -> p.tipo().equals(tipo) && p.palavras().stream().anyMatch(w -> texto.contains(" " + w.trim() + " "))).findFirst();
        if (grupo.isEmpty()) return Optional.empty();
        for (String nome : grupo.get().categorias()) {
            Optional<Long> achada = categorias.stream()
                    .filter(c -> tipo.equals(c.getCdTipo()) && !Boolean.FALSE.equals(c.getInAtivo()) && padrao(c.getNmCategoria()).equals(nome))
                    .map(FinanceiroCategoria::getId).findFirst();
            if (achada.isPresent()) return achada;
        }
        return Optional.empty();
    }

    /**
     * SPEC-39 E15: quando {@link #categoria} não achou nada, a categoria a criar para esse tipo de gasto, se ele for
     * reconhecido. O que não for reconhecido fica em "A classificar".
     */
    public static Optional<CategoriaNova> categoriaParaCriar(MovimentoExtrato m) {
        String tipo = m.entrada() ? "ENTRADA" : "SAIDA";
        String texto = " " + padrao(m.descricao()) + " ";
        return PADRAO.stream().filter(p -> p.tipo().equals(tipo) && p.palavras().stream().anyMatch(w -> texto.contains(" " + w.trim() + " ")))
                .findFirst().map(p -> new CategoriaNova(p.criar(), tipo, p.projecao()));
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
