package br.com.nord_tool_backend.service.investimento.prospeccao;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Um título à venda no Tesouro Direto: taxa anual de compra (para IPCA+ é a parte real). */
public record TituloTesouro(String nome, String indexador, LocalDate vencimento, BigDecimal taxaAnual) {
}
