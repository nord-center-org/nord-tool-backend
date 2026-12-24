package br.com.nord_tool_backend.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class LugiaConversaDto {
    private Long id;
    private String titulo;
    private LocalDateTime atualizadaEm;
    /** Sessão do agente Claude ligada à conversa (modo executar). */
    @JsonIgnore
    private String sessaoAgente;
    /** v5: dono da conversa e, quando é conversa com uma pessoa, quem é ela. */
    private Long idDono;
    private String nmDono;
    private Long idPessoa;
    private String nmPessoa;
    /** v5: quando o outro lado leu a conversa pela última vez (conversa com pessoa). */
    private LocalDateTime lidaPeloOutroEm;
    /** v5: mensagens do outro lado que você ainda não leu. */
    private Integer naoLidas;

    /** v7: conversa com um assistente humano (ex.: rodolfo); null é conversa com IA ou com uma pessoa qualquer. */
    private String assistente;
    /** SPEC-10 E03: a conversa já teve dado sensível (anexo ou chat dos cadernos) e fica assim até o fim. */
    private Boolean dadoSensivel;
}
