package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Painel do Controle de Chaves, contado no banco com o escopo de fases e a obra escolhida. */
@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DashboardControleChavesDto {
    private Long qtChavesEmCampo;
    private Long qtChavesNoQuadro;
    private Long qtChavesEntregues;
    /** Retiradas em aberto, da que está há mais tempo em campo para a mais recente. */
    private List<RetiradaControleChavesDto> retiradasAbertas;
    /** Quem está com quantos itens agora, de quem tem mais para quem tem menos. */
    private List<PessoaEmCampoControleChavesDto> porPessoa;
    /** Obra aplicada aos números; nulo quando nenhuma obra foi escolhida ou a escolhida não existe mais. */
    private String idObraAplicada;
}
