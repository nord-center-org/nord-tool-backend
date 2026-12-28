package br.com.nord_tool_backend.service.investimento;

import br.com.nord_tool_backend.dto.FinanceiroAporteDto;
import br.com.nord_tool_backend.dto.FinanceiroAtivoDto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Nota de aporte de cada ativo (SPEC-39 E12, P9), de 0 a 100, pela soma ponderada de três notas:
 * <ul>
 *   <li>alocação: 100 quando o ativo não tem nada do alvo, 0 quando já chegou ao alvo;</li>
 *   <li>desconto: 100 com o preço 20% ou mais abaixo da média de 52 semanas, 0 na média ou acima;</li>
 *   <li>dividendos: 100 com 12% ou mais de proventos em 12 meses sobre o preço, proporcional abaixo disso.</li>
 * </ul>
 * Sem alvo definido, cada ativo vale a mesma fatia. Sem média de 52 semanas, a nota de desconto é 0.
 */
public final class MelhorAporte {

    public static final String AVISO = "Análise educativa feita com os seus dados. Não é recomendação de investimento, "
            + "e o NordTool não compra nem vende ativos.";
    static final BigDecimal DESCONTO_CHEIO = new BigDecimal("0.20");
    static final BigDecimal DY_CHEIO = new BigDecimal("0.12");
    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private MelhorAporte() {
    }

    /**
     * @param alvos ticker → percentual-alvo (normalizado para somar 100); vazio = mesma fatia para todos
     * @param medias ticker → média de 52 semanas
     * @param pesos alocação, desconto e dividendos
     */
    public static FinanceiroAporteDto calcular(List<FinanceiroAtivoDto> carteira, Map<String, BigDecimal> alvos,
            Map<String, BigDecimal> medias, int[] pesos, LocalDate hoje) {
        List<FinanceiroAtivoDto> cotados = carteira.stream().filter(a -> a.getVlCotacao() != null && a.getVlCotacao().signum() > 0)
                .filter(a -> a.getQtCotas() > 0 || alvos.getOrDefault(a.getCdTicker(), BigDecimal.ZERO).signum() > 0).toList();
        BigDecimal total = cotados.stream().map(a -> a.getVlCotacao().multiply(BigDecimal.valueOf(a.getQtCotas())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal somaAlvos = cotados.stream().map(a -> alvos.getOrDefault(a.getCdTicker(), BigDecimal.ZERO)).reduce(BigDecimal.ZERO, BigDecimal::add);
        boolean padrao = somaAlvos.signum() == 0;
        int somaPesos = pesos[0] + pesos[1] + pesos[2];

        List<FinanceiroAporteDto.Ativo> lista = new ArrayList<>();
        for (FinanceiroAtivoDto a : cotados) {
            BigDecimal preco = a.getVlCotacao();
            BigDecimal atual = total.signum() == 0 ? BigDecimal.ZERO
                    : preco.multiply(BigDecimal.valueOf(a.getQtCotas())).multiply(CEM).divide(total, 2, RoundingMode.HALF_UP);
            BigDecimal alvo = padrao ? CEM.divide(BigDecimal.valueOf(cotados.size()), 2, RoundingMode.HALF_UP)
                    : alvos.getOrDefault(a.getCdTicker(), BigDecimal.ZERO).multiply(CEM).divide(somaAlvos, 2, RoundingMode.HALF_UP);
            int notaAlocacao = alvo.signum() == 0 ? 0 : nota(alvo.subtract(atual).divide(alvo, 4, RoundingMode.HALF_UP));

            BigDecimal media = medias.get(a.getCdTicker());
            BigDecimal desconto = media == null || media.signum() <= 0 ? null
                    : media.subtract(preco).divide(media, 4, RoundingMode.HALF_UP);
            int notaDesconto = desconto == null ? 0 : nota(desconto.divide(DESCONTO_CHEIO, 4, RoundingMode.HALF_UP));

            BigDecimal porCota = a.getProventos() == null ? BigDecimal.ZERO : a.getProventos().stream()
                    .filter(p -> p.getDtCom() != null && p.getVlPorCota() != null && p.getDtCom().isAfter(hoje.minusYears(1)) && !p.getDtCom().isAfter(hoje))
                    .map(FinanceiroAtivoDto.Provento::getVlPorCota).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal dy = porCota.divide(preco, 4, RoundingMode.HALF_UP);
            int notaDy = nota(dy.divide(DY_CHEIO, 4, RoundingMode.HALF_UP));

            int nota = somaPesos == 0 ? 0 : Math.round((float) (pesos[0] * notaAlocacao + pesos[1] * notaDesconto + pesos[2] * notaDy) / somaPesos);
            BigDecimal pcDesconto = desconto == null ? null : desconto.multiply(CEM).setScale(1, RoundingMode.HALF_UP);
            BigDecimal pcDy = dy.multiply(CEM).setScale(1, RoundingMode.HALF_UP);
            lista.add(new FinanceiroAporteDto.Ativo(a.getCdTicker(), a.getNmAtivo(), preco, a.getDhCotacao(), a.isCotacaoAoVivo(), atual, alvo,
                    media == null ? null : media.setScale(2, RoundingMode.HALF_UP), pcDesconto, pcDy, notaAlocacao, notaDesconto, notaDy, nota,
                    porque(alvo.subtract(atual), pcDesconto, pcDy)));
        }
        lista.sort(Comparator.comparingInt(FinanceiroAporteDto.Ativo::getNrNota).reversed().thenComparing(FinanceiroAporteDto.Ativo::getCdTicker));
        return new FinanceiroAporteDto(lista.isEmpty() ? null : lista.get(0).getCdTicker(), pesos[0], pesos[1], pesos[2], padrao, lista, AVISO);
    }

    /** Fração de 0 a 1 (fora disso, corta) → nota inteira de 0 a 100. */
    static int nota(BigDecimal fracao) {
        BigDecimal f = fracao.max(BigDecimal.ZERO).min(BigDecimal.ONE);
        return f.multiply(CEM).setScale(0, RoundingMode.HALF_UP).intValue();
    }

    static String porque(BigDecimal faltaAlvo, BigDecimal pcDesconto, BigDecimal pcDy) {
        List<String> partes = new ArrayList<>();
        BigDecimal pp = faltaAlvo.setScale(1, RoundingMode.HALF_UP);
        partes.add(pp.signum() > 0 ? "está " + br(pp) + " pp abaixo do alvo"
                : pp.signum() < 0 ? "está " + br(pp.negate()) + " pp acima do alvo" : "está no alvo");
        if (pcDesconto == null) partes.add("sem média de 52 semanas");
        else if (pcDesconto.signum() > 0) partes.add("custa " + br(pcDesconto) + "% abaixo da média de 52 semanas");
        else partes.add("custa " + br(pcDesconto.negate()) + "% acima da média de 52 semanas");
        partes.add("rendeu " + br(pcDy) + "% em proventos em 12 meses");
        String s = String.join(", ", partes) + ".";
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String br(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString().replace('.', ',');
    }
}
