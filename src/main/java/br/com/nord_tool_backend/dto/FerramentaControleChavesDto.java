package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class FerramentaControleChavesDto {
    private Long idFerramenta;
    private String nmFerramenta;
    /** A ferramenta está em campo agora (retirada aberta). */
    private Boolean inEmCampo;
    private String cdCodigoRetirada;
    private String nmPessoaRetirante;
    private String dtRetirada;
}
