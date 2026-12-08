package br.com.nord_tool_backend.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

@Data @NoArgsConstructor
public class LoginResponseDto {
    private String token;
    /** Instante de expiração do token (ISO-8601, UTC). */
    private String expiraEm;
    /** Duração do token em minutos (o frontend renova antes de expirar enquanto houver atividade). */
    private long inatividadeMinutos;
    /** Fim absoluto da sessão (ISO-8601, UTC): depois disso só com novo login. */
    private String sessaoExpiraEm;
    private UsuarioDto usuario;
    /** Preferência da aba, confirmada somente para o administrador atual. */
    private boolean semInatividade;

    public LoginResponseDto(String token, String expiraEm, long inatividadeMinutos, String sessaoExpiraEm, UsuarioDto usuario) {
        this.token = token;
        this.expiraEm = expiraEm;
        this.inatividadeMinutos = inatividadeMinutos;
        this.sessaoExpiraEm = sessaoExpiraEm;
        this.usuario = usuario;
    }
}
