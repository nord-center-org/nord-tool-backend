package br.com.nord_tool_backend.form;

import lombok.Data;
import lombok.ToString;
import jakarta.validation.constraints.Pattern;

@Data
public class GameSalaEntradaForm {
    @Pattern(regexp = "^[A-Za-z0-9_-]{22}$", message = "Convite inválido")
    @ToString.Exclude private String convite;
}
