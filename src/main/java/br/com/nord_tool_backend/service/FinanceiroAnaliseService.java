package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.FinanceiroAnaliseDto;

import java.math.BigDecimal;

/** SPEC-39 E09: análise dos 6 meses antes da competência e gasto sugerido para ela. */
public interface FinanceiroAnaliseService {

    /** {@code competencia} em yyyy-MM; {@code idPessoa} nulo = todos; {@code pcReserva} nulo = 10. */
    FinanceiroAnaliseDto analisar(String competencia, Long idPessoa, BigDecimal pcReserva);
}
