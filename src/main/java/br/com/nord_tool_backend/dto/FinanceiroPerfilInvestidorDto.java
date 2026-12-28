package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/** O perfil calculado, com o porquê, o que combina com ele e o aviso fixo (SPEC-39 E10, P8). */
@Data @AllArgsConstructor @NoArgsConstructor
public class FinanceiroPerfilInvestidorDto {
    /** CONSERVADOR | MODERADO | ARROJADO */
    private String cdPerfil;
    /** De 0 a 24. */
    private int nrPontos;
    private Map<String, String> respostas;
    /** DIARIA | VENCIMENTO */
    private String cdLiquidez;
    private boolean inDividendos;
    /** dd/MM/yyyy HH:mm; nulo antes de gravar. */
    private String dhResposta;
    private String dsExplicacao;
    /** Classes de investimento que combinam com o perfil, da mais segura para a mais arriscada. */
    private List<String> classes;
    private String dsAviso;
}
