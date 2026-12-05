package br.com.nord_tool_backend.dto;

import lombok.Data;

/**
 * v7: com quem dá para falar no chat da Lugia além das IAs: os integrantes humanos da Central da Equipe (ex.: Rodolfo).
 * {@code idUsuario} e {@code nmUsuario} (o login que responde pela ficha) só vão para quem administra a Lugia.
 */
@Data
public class LugiaAssistenteDto {
    private String codigo;
    private String nome;
    private String cargo;
    private String cor;
    private Long idUsuario;
    private String nmUsuario;
    /** Há um login ativo ligado à ficha: dá para mandar mensagem. */
    private boolean disponivel;
    /** Quem pergunta é o próprio assistente (responde as conversas, não abre uma com ele mesmo). */
    private boolean souEu;
}
