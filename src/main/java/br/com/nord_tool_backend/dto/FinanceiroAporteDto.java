package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/**
 * Indicador de aporte da carteira (SPEC-39 E12, P9): nota de 0 a 100 por ativo, com o porquê, e o destaque do que mais
 * vale aportar agora. É só análise: nada é comprado ou vendido.
 */
@Data @AllArgsConstructor @NoArgsConstructor
public class FinanceiroAporteDto {
    /** Ticker com a maior nota, ou nulo sem ativo cotado. */
    private String cdDestaque;
    private int pesoAlocacao;
    private int pesoDesconto;
    private int pesoDividendos;
    /** Verdadeiro quando ninguém definiu alvo e cada ativo vale a mesma fatia. */
    private boolean alvoPadrao;
    private List<Ativo> ativos;
    private String dsAviso;

    @Data @AllArgsConstructor @NoArgsConstructor
    public static class Ativo {
        private String cdTicker;
        private String nmAtivo;
        private BigDecimal vlCotacao;
        /** dd/MM/yyyy HH:mm da cotação. */
        private String dhCotacao;
        private boolean cotacaoAoVivo;
        private BigDecimal pcAtual;
        private BigDecimal pcAlvo;
        /** Nulo quando o provedor não deu a média de 52 semanas. */
        private BigDecimal vlMedia52;
        /** Positivo = preço abaixo da média de 52 semanas. */
        private BigDecimal pcDesconto;
        private BigDecimal pcDividendYield;
        private int nrNotaAlocacao;
        private int nrNotaDesconto;
        private int nrNotaDividendos;
        private int nrNota;
        private String dsPorque;
    }
}
