package br.com.nord_tool_backend.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Mensagem de uma conversa da Lugia. {@code nativo} guarda a resposta original do provedor (JSON), reenviada
 * sem alteração quando a conversa continua no mesmo provedor; nunca vai para a tela.
 */
@Data @NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class LugiaMensagemDto {
    public static final String USUARIO = "usuario";
    public static final String ASSISTENTE = "assistente";
    /** v5: mensagem entre pessoas (conversa com uma pessoa dentro do chat, sem IA). */
    public static final String PESSOA = "pessoa";

    private String papel;
    private String provedor;
    private List<LugiaParteDto> partes;
    @JsonIgnore
    private String nativo;
    /** v5: quem escreveu (só nas conversas com pessoa). */
    private Long idAutor;
    private String nmAutor;
    private LocalDateTime criadaEm;
    /** v6: a mensagem foi a resposta de um assistente humano (ex.: rodolfo). */
    private String assistente;

    public LugiaMensagemDto(String papel, String provedor, List<LugiaParteDto> partes, String nativo) {
        this.papel = papel;
        this.provedor = provedor;
        this.partes = partes;
        this.nativo = nativo;
    }
}
