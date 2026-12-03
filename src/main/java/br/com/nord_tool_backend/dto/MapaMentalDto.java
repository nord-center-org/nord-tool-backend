package br.com.nord_tool_backend.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.time.LocalDateTime;

/** Mapa mental (FUNC-11). Na lista vem sem o conteúdo. */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MapaMentalDto {
    private Long id;
    /** LIVRE (pessoal) ou FLUXO (fluxo de atividades da equipe). */
    private String cdTipo;
    private String nmTitulo;
    private Integer nrVersao;
    private Long idDono;
    private String nmDono;
    private String nmAlteracao;
    private LocalDateTime dhCriacao;
    private LocalDateTime dhAlteracao;
    /** JSON do mapa (nós e ramos); só com o mapa aberto. */
    private String txConteudo;
}
