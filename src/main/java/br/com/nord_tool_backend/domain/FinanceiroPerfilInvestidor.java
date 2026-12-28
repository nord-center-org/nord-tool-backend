package br.com.nord_tool_backend.domain;

import lombok.Data;

import java.time.LocalDateTime;

/** Perfil de investidor de um dono (SPEC-39 E10). {@code dsRespostas} é o JSON com os códigos das opções. */
@Data
public class FinanceiroPerfilInvestidor {
    private Long idPerfil;
    private String cdPerfil;
    private Integer nrPontos;
    private String dsRespostas;
    private String cdLiquidez;
    private Boolean inDividendos;
    private LocalDateTime dhResposta;
}
