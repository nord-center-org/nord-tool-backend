package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ApartamentoControleChavesDto {
    private Long idApartamentoVistoria;
    private String nmApartamentoVistoria;
    /** A chave está em campo agora (retirada aberta). */
    private Boolean inEmCampo;
    /** O apartamento já foi entregue (vistoria Aprovado ou Aprovado DAT). */
    private Boolean inEntregue;
    private String cdCodigoRetirada;
    private String nmPessoaRetirante;
    private String dtRetirada;
}
