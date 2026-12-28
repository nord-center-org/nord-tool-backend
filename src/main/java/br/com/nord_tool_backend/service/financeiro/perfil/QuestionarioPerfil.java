package br.com.nord_tool_backend.service.financeiro.perfil;

import br.com.nord_tool_backend.dto.FinanceiroPerfilInvestidorDto;
import br.com.nord_tool_backend.dto.FinanceiroPerguntaPerfilDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Questionário de perfil de investidor (SPEC-39 E10), no espírito da suitability: 8 perguntas valem de 0 a 3 pontos
 * (0 a 24 no total) e 2 só dizem preferências. Até 8 pontos é conservador, até 16 moderado, acima disso arrojado. Prazo
 * de menos de um ano limita a conservador, e reserva de emergência menor que 3 meses limita a moderado. Texto sujeito à
 * aprovação do Nicolas (passo 3 da E10).
 */
public final class QuestionarioPerfil {

    public static final String AVISO = "Análise educativa feita com os seus dados. Não é recomendação de investimento, "
            + "e o NordTool não aplica nem resgata dinheiro.";

    record Opcao(String codigo, String texto, int pontos) {
    }

    record Pergunta(String codigo, String texto, boolean pontua, List<Opcao> opcoes) {
    }

    static final List<Pergunta> PERGUNTAS = List.of(
            new Pergunta("OBJETIVO", "Para que é o dinheiro que você vai investir?", true, List.of(
                    new Opcao("PRESERVAR", "Guardar sem perder valor", 0),
                    new Opcao("RENDA", "Ter uma renda extra todo mês", 1),
                    new Opcao("CRESCER", "Fazer o patrimônio crescer com o tempo", 2),
                    new Opcao("CRESCER_MUITO", "Crescer bastante, mesmo com sobe e desce", 3))),
            new Pergunta("PRAZO", "Quando você pode precisar desse dinheiro?", true, List.of(
                    new Opcao("ATE_1", "Em menos de 1 ano", 0),
                    new Opcao("ATE_3", "Entre 1 e 3 anos", 1),
                    new Opcao("ATE_5", "Entre 3 e 5 anos", 2),
                    new Opcao("MAIS_5", "Daqui a mais de 5 anos", 3))),
            new Pergunta("RESERVA", "Quantos meses das suas despesas você tem guardados para emergência?", true, List.of(
                    new Opcao("NENHUMA", "Nenhum", 0),
                    new Opcao("MENOS_3", "Menos de 3 meses", 1),
                    new Opcao("ATE_6", "Entre 3 e 6 meses", 2),
                    new Opcao("MAIS_6", "Mais de 6 meses", 3))),
            new Pergunta("PERDA", "Se o investimento caísse 10% num mês, o que você faria?", true, List.of(
                    new Opcao("RESGATA_TUDO", "Tiraria tudo", 0),
                    new Opcao("RESGATA_PARTE", "Tiraria uma parte", 1),
                    new Opcao("ESPERA", "Esperaria voltar", 2),
                    new Opcao("APLICA_MAIS", "Aplicaria mais, aproveitando o preço", 3))),
            new Pergunta("EXPERIENCIA", "Com o que você já investiu?", true, List.of(
                    new Opcao("POUPANCA", "Só poupança ou nada", 0),
                    new Opcao("RENDA_FIXA", "Renda fixa (Tesouro, CDB, LCI)", 1),
                    new Opcao("FUNDOS", "Fundos ou ações de vez em quando", 2),
                    new Opcao("ACOES", "Ações e fundos imobiliários com frequência", 3))),
            new Pergunta("COMPROMETIDA", "Quanto da sua renda vai para contas fixas todo mês?", true, List.of(
                    new Opcao("MAIS_70", "Mais de 70%", 0),
                    new Opcao("ATE_70", "Entre 50% e 70%", 1),
                    new Opcao("ATE_50", "Entre 30% e 50%", 2),
                    new Opcao("MENOS_30", "Menos de 30%", 3))),
            new Pergunta("VARIAVEL", "Quanto do que você investe toparia deixar em ações?", true, List.of(
                    new Opcao("NADA", "Nada", 0),
                    new Opcao("ATE_15", "Até 15%", 1),
                    new Opcao("ATE_35", "Entre 15% e 35%", 2),
                    new Opcao("MAIS_35", "Mais de 35%", 3))),
            new Pergunta("DEPENDENCIA", "Você conta com esse dinheiro para as contas do dia a dia?", true, List.of(
                    new Opcao("PRECISA", "Sim, preciso dele", 0),
                    new Opcao("EMERGENCIA", "Só numa emergência", 1),
                    new Opcao("RARAMENTE", "Raramente", 2),
                    new Opcao("NAO", "Não conto com ele", 3))),
            new Pergunta("LIQUIDEZ", "Você precisa poder resgatar a qualquer dia?", false, List.of(
                    new Opcao("DIARIA", "Sim, a qualquer dia", 0),
                    new Opcao("VENCIMENTO", "Não, posso esperar o vencimento", 0))),
            new Pergunta("DIVIDENDOS", "Você gosta de receber dividendos e rendimentos mensais?", false, List.of(
                    new Opcao("SIM", "Sim", 0),
                    new Opcao("NAO", "Tanto faz", 0))));

    private static final Map<String, List<String>> CLASSES = Map.of(
            "CONSERVADOR", List.of("Tesouro Selic", "CDB com liquidez diária", "LCI e LCA"),
            "MODERADO", List.of("Tesouro Selic", "CDB com liquidez diária", "LCI e LCA", "Tesouro IPCA+", "Tesouro Prefixado", "Fundos imobiliários"),
            "ARROJADO", List.of("Tesouro Selic", "CDB com liquidez diária", "LCI e LCA", "Tesouro IPCA+", "Tesouro Prefixado", "Fundos imobiliários", "Ações"));

    private QuestionarioPerfil() {
    }

    public static List<FinanceiroPerguntaPerfilDto> perguntas() {
        return PERGUNTAS.stream().map(p -> new FinanceiroPerguntaPerfilDto(p.codigo(), p.texto(),
                p.opcoes().stream().map(o -> new FinanceiroPerguntaPerfilDto.Opcao(o.codigo(), o.texto())).toList())).toList();
    }

    /** Calcula o perfil; recusa resposta faltando ou opção que não existe. */
    public static FinanceiroPerfilInvestidorDto calcular(Map<String, String> respostas) {
        Map<String, String> limpas = new LinkedHashMap<>();
        int pontos = 0;
        for (Pergunta p : PERGUNTAS) {
            String escolha = respostas == null ? null : respostas.get(p.codigo());
            Opcao o = p.opcoes().stream().filter(x -> x.codigo().equals(escolha)).findFirst()
                    .orElseThrow(() -> new EntradaInvalidaException("Responda: " + p.texto()));
            limpas.put(p.codigo(), o.codigo());
            if (p.pontua()) pontos += o.pontos();
        }
        String perfil = pontos <= 8 ? "CONSERVADOR" : pontos <= 16 ? "MODERADO" : "ARROJADO";
        List<String> porque = new ArrayList<>();
        porque.add(pontos + " de 24 pontos dão o perfil " + nome(perfil) + ".");
        if ("ATE_1".equals(limpas.get("PRAZO")) && !"CONSERVADOR".equals(perfil)) {
            perfil = "CONSERVADOR";
            porque.add("Como o dinheiro pode ser preciso em menos de 1 ano, o perfil fica conservador.");
        } else if (("NENHUMA".equals(limpas.get("RESERVA")) || "MENOS_3".equals(limpas.get("RESERVA"))) && "ARROJADO".equals(perfil)) {
            perfil = "MODERADO";
            porque.add("Sem 3 meses de reserva de emergência, o perfil fica moderado até a reserva estar completa.");
        }
        return new FinanceiroPerfilInvestidorDto(perfil, pontos, limpas, limpas.get("LIQUIDEZ"), "SIM".equals(limpas.get("DIVIDENDOS")),
                null, String.join(" ", porque), CLASSES.get(perfil), AVISO);
    }

    /** As classes e o porquê de um perfil já gravado (recalcula a partir das respostas). */
    public static FinanceiroPerfilInvestidorDto descrever(Map<String, String> respostas, String dhResposta) {
        FinanceiroPerfilInvestidorDto d = calcular(respostas);
        d.setDhResposta(dhResposta);
        return d;
    }

    static String nome(String perfil) {
        return switch (perfil) {
            case "CONSERVADOR" -> "conservador";
            case "MODERADO" -> "moderado";
            default -> "arrojado";
        };
    }
}
