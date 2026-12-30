package br.com.nord_tool_backend.dto;

import lombok.ToString;
import lombok.Value;

/** Somente a consulta autenticada do anfitrião recebe o convite. */
@Value
public class GameSalaPrivacidadeDto {
    boolean suportada;
    boolean privada;
    @ToString.Exclude String convite;
    String expiraEm;
}
