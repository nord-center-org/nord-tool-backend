package br.com.nord_tool_backend.dto;

import lombok.Data;

import java.time.LocalDateTime;

/** Uma linha de "Quem tem acesso": pessoa, equipe ou obra, com o nível. */
@Data
public class CompartilhamentoDto {
    /** USUARIO | EQUIPE | OBRA */
    private String cdAlcance;
    private Long idAlvo;
    private String nmAlvo;
    /** VER | EDITAR */
    private String cdNivel;
    /** Quantas pessoas o alcance cobre (1 para pessoa). */
    private Long qtPessoas;
    private LocalDateTime dhCriacao;
}
