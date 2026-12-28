package br.com.nord_tool_backend.service.investimento.prospeccao;

import br.com.nord_tool_backend.dto.FinanceiroProspeccaoDto;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Simula, para um valor e um prazo, quanto cada opção de renda fixa rende líquida (SPEC-39 E11): taxa bruta anual
 * composta, custódia de 0,20% ao ano no Tesouro e IR regressivo sobre o ganho (22,5% até 180 dias, 20% até 360,
 * 17,5% até 720 e 15% depois; LCI e LCA isentas). IPCA+ projeta o IPCA dos últimos 12 meses. CDB e LCI/LCA usam o
 * percentual do CDI que a pessoa informa, porque não há fonte pública gratuita das taxas dos bancos. Renda variável
 * entra sem rendimento previsto.
 */
public final class SimuladorProspeccao {

    static final BigDecimal CUSTODIA = new BigDecimal("0.0020");
    private static final BigDecimal CEM = BigDecimal.valueOf(100);
    private static final MathContext MC = MathContext.DECIMAL64;

    private SimuladorProspeccao() {
    }

    /** Opções na ordem do maior líquido; renda variável no fim. */
    public static List<FinanceiroProspeccaoDto.Opcao> simular(BigDecimal valor, int anos, IndicadoresMercado ind, List<TituloTesouro> titulos,
            BigDecimal pcCdb, BigDecimal pcLci, LocalDate hoje) {
        List<FinanceiroProspeccaoDto.Opcao> fixas = new ArrayList<>();
        LocalDate alvo = hoje.plusYears(anos);
        for (String indexador : List.of("SELIC", "IPCA", "PREFIXADO")) {
            escolher(titulos, indexador, alvo).ifPresent(t -> {
                BigDecimal bruta = taxaBruta(t, ind);
                if (bruta != null) {
                    fixas.add(opcao(t.nome(), classe(indexador), descricao(t), bruta, valor, anos, true, false,
                            "PREFIXADO".equals(indexador) || "IPCA".equals(indexador) ? "Vendendo antes do vencimento, o preço pode subir ou cair." : null));
                }
            });
        }
        if (ind.cdi() != null) {
            fixas.add(opcao("CDB " + br(pcCdb) + "% do CDI", "CDB com liquidez diária", br(pcCdb) + "% do CDI",
                    ind.cdi().multiply(pcCdb).divide(CEM, MC), valor, anos, false, false, "Taxa de referência informada por você; confira a do banco. Garantia do FGC até R$ 250 mil."));
            fixas.add(opcao("LCI ou LCA " + br(pcLci) + "% do CDI", "LCI e LCA", br(pcLci) + "% do CDI",
                    ind.cdi().multiply(pcLci).divide(CEM, MC), valor, anos, false, true, "Isenta de IR, mas costuma ter carência; taxa de referência informada por você."));
        }
        fixas.sort(Comparator.comparing(FinanceiroProspeccaoDto.Opcao::getVlFinalLiquido).reversed());
        fixas.add(variavel("Fundos imobiliários", "Fundos imobiliários"));
        fixas.add(variavel("Ações", "Ações"));
        return fixas;
    }

    /** O título com vencimento mais próximo depois do prazo; sem nenhum, o mais longo. */
    static Optional<TituloTesouro> escolher(List<TituloTesouro> titulos, String indexador, LocalDate alvo) {
        List<TituloTesouro> doTipo = titulos.stream().filter(t -> indexador.equals(t.indexador())).toList();
        return doTipo.stream().filter(t -> !t.vencimento().isBefore(alvo)).min(Comparator.comparing(TituloTesouro::vencimento))
                .or(() -> doTipo.stream().max(Comparator.comparing(TituloTesouro::vencimento)));
    }

    static BigDecimal taxaBruta(TituloTesouro t, IndicadoresMercado ind) {
        return switch (t.indexador()) {
            case "SELIC" -> ind.selic() == null ? null : ind.selic().add(t.taxaAnual());
            case "IPCA" -> ind.ipca12m() == null ? null : BigDecimal.ONE.add(ind.ipca12m().divide(CEM, MC))
                    .multiply(BigDecimal.ONE.add(t.taxaAnual().divide(CEM, MC))).subtract(BigDecimal.ONE).multiply(CEM);
            default -> t.taxaAnual();
        };
    }

    public static BigDecimal aliquotaIr(long dias) {
        if (dias <= 180) return new BigDecimal("0.225");
        if (dias <= 360) return new BigDecimal("0.20");
        if (dias <= 720) return new BigDecimal("0.175");
        return new BigDecimal("0.15");
    }

    private static FinanceiroProspeccaoDto.Opcao opcao(String nome, String classe, String dsTaxa, BigDecimal brutaPct, BigDecimal valor, int anos,
            boolean custodia, boolean isento, String cuidado) {
        BigDecimal fator = BigDecimal.ONE.add(brutaPct.divide(CEM, MC)).pow(anos, MC);
        BigDecimal bruto = valor.multiply(fator, MC);
        BigDecimal semCustodia = custodia ? bruto.multiply(BigDecimal.ONE.subtract(CUSTODIA).pow(anos, MC), MC) : bruto;
        BigDecimal vlCustodia = bruto.subtract(semCustodia);
        BigDecimal ganho = semCustodia.subtract(valor).max(BigDecimal.ZERO);
        BigDecimal aliquota = isento ? BigDecimal.ZERO : aliquotaIr(anos * 365L);
        BigDecimal imposto = ganho.multiply(aliquota, MC);
        BigDecimal liquido = semCustodia.subtract(imposto);
        BigDecimal anual = BigDecimal.valueOf(Math.pow(liquido.divide(valor, MC).doubleValue(), 1.0 / anos) - 1).multiply(CEM);
        String conta = "Bruto de " + br(brutaPct.setScale(2, RoundingMode.HALF_UP)) + "% ao ano por " + anos + (anos == 1 ? " ano" : " anos")
                + (custodia ? ", menos 0,2% ao ano de custódia" : "")
                + (isento ? ", sem IR." : ", menos " + br(aliquota.multiply(CEM)) + "% de IR sobre o ganho.");
        return new FinanceiroProspeccaoDto.Opcao(nome, classe, dsTaxa, brutaPct.setScale(2, RoundingMode.HALF_UP), d2(bruto), d2(vlCustodia), d2(imposto),
                d2(liquido), anual.setScale(2, RoundingMode.HALF_UP), conta, cuidado);
    }

    private static FinanceiroProspeccaoDto.Opcao variavel(String nome, String classe) {
        return new FinanceiroProspeccaoDto.Opcao(nome, classe, null, null, null, null, null, null, null,
                "Renda variável: sem rendimento garantido, por isso não entra na conta.", "O valor sobe e desce com o mercado.");
    }

    static String descricao(TituloTesouro t) {
        return switch (t.indexador()) {
            case "SELIC" -> "Selic + " + br(t.taxaAnual()) + "%";
            case "IPCA" -> "IPCA + " + br(t.taxaAnual()) + "%";
            default -> br(t.taxaAnual()) + "% ao ano";
        };
    }

    static String classe(String indexador) {
        return switch (indexador) {
            case "SELIC" -> "Tesouro Selic";
            case "IPCA" -> "Tesouro IPCA+";
            default -> "Tesouro Prefixado";
        };
    }

    private static BigDecimal d2(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    static String br(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString().replace('.', ',');
    }
}
