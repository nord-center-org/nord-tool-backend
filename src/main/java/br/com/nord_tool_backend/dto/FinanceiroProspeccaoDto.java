package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/** Prospecção de investimentos pelo perfil (SPEC-39 E11): quanto cada opção rende no prazo, líquido. Só análise. */
@Data @AllArgsConstructor @NoArgsConstructor
public class FinanceiroProspeccaoDto {
    private BigDecimal vlInicial;
    private int nrAnos;
    /** Nulo quando o perfil ainda não foi respondido: aí aparecem todas as opções. */
    private String cdPerfil;
    private BigDecimal pcSelic;
    private String dtSelic;
    private BigDecimal pcCdi;
    private String dtCdi;
    private BigDecimal pcIpca12m;
    private String dtIpca;
    /** Opções que ficaram de fora por não combinarem com o perfil. */
    private int qtForaDoPerfil;
    private List<Opcao> opcoes;
    private String dsAviso;

    @Data @AllArgsConstructor @NoArgsConstructor
    public static class Opcao {
        private String nmOpcao;
        private String nmClasse;
        /** "Selic + 0,06%", "IPCA + 7,5%", "12,5% ao ano", "100% do CDI"; nulo para renda variável. */
        private String dsTaxa;
        private BigDecimal pcBrutoAnual;
        private BigDecimal vlFinalBruto;
        private BigDecimal vlCustodia;
        private BigDecimal vlImposto;
        private BigDecimal vlFinalLiquido;
        private BigDecimal pcLiquidoAnual;
        private String dsConta;
        private String dsCuidado;
    }
}
