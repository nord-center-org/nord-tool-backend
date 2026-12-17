package br.com.nord_tool_backend.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Apartamento ou ferramenta na busca da Nova Retirada, com a retirada em aberto dele (se houver). */
@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ItemControleChavesConsulta {
    private Long id;
    private String nome;
    /** Status da vistoria do apartamento (nulo para ferramenta). */
    private String nmStatusVistoria;
    private String cdRetiradaAberta;
    private String nmPessoaRetirante;
    private LocalDateTime dtRetiradaAberta;
}
