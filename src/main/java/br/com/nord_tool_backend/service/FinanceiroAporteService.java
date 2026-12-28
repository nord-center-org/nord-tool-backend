package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.FinanceiroAporteDto;

/** SPEC-39 E12: nota de aporte de cada ativo da carteira e o destaque do que mais vale aportar agora. */
public interface FinanceiroAporteService {

    /**
     * @param alvos "TICKER:percentual" separados por vírgula (ex.: "HGLG11:30,MXRF11:20"); vazio = mesma fatia
     * @param pesos "alocação,desconto,dividendos" (ex.: "50,30,20"); vazio = 50, 30 e 20
     */
    FinanceiroAporteDto aporte(Long idPessoa, String alvos, String pesos);
}
