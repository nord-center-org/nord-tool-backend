package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Quantos itens uma pessoa tem em campo agora. */
@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class PessoaEmCampoControleChavesDto {
    private Long idUserRetirada;
    private String nmPessoaRetirante;
    private Long qtItens;
}
