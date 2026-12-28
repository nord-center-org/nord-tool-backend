package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.FinanceiroProspeccaoDto;

import java.math.BigDecimal;

/** SPEC-39 E11: compara, para o perfil e o prazo, quanto cada opção rende líquida. Só análise. */
public interface FinanceiroProspeccaoService {

    /** Valores nulos usam o padrão: R$ 10.000, 3 anos, CDB 100% e LCI/LCA 90% do CDI. */
    FinanceiroProspeccaoDto prospectar(BigDecimal valor, Integer anos, BigDecimal pcCdb, BigDecimal pcLci);
}
