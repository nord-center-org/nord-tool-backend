package br.com.nord_tool_backend.dto;

import lombok.Data;

import java.time.LocalDateTime;

/** SAC v6: uma mensagem da conversa do chamado (de quem abriu ou de um administrador), com autor e hora. */
@Data
public class SacMensagemDto {
    /** Nulo na resposta antiga mostrada como primeira mensagem (chamado sem conversa gravada). */
    private Long id;
    private Long idChamado;
    private Long idUsuario;
    private String nmUsuario;
    private String txMensagem;
    private LocalDateTime dhEnvio;
}
