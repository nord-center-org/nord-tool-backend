package br.com.nord_tool_backend.service.investimento.prospeccao;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Selic meta, CDI e IPCA de 12 meses em % ao ano (séries do Banco Central), com a data de cada uma. Nulo = indisponível. */
public record IndicadoresMercado(BigDecimal selic, LocalDate dataSelic, BigDecimal cdi, LocalDate dataCdi, BigDecimal ipca12m, LocalDate dataIpca) {
}
