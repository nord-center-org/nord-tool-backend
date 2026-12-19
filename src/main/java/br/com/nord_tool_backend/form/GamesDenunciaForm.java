package br.com.nord_tool_backend.form;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class GamesDenunciaForm {
    @NotNull(message = "Informe quem você está denunciando")
    @Positive(message = "Pessoa inválida")
    private Long idDenunciado;
    @NotNull(message = "Informe onde aconteceu")
    @Pattern(regexp = "^(SALA_JOGO|SALA_VOZ)$", message = "Local inválido")
    private String local;
    @NotBlank(message = "Informe a sala")
    @Size(max = 40, message = "Código da sala inválido")
    private String sala;
    @NotNull(message = "Escolha o motivo")
    @Pattern(regexp = "^(ASSEDIO|LINGUAGEM|TRAPACA|CONTEUDO|OUTRO)$", message = "Motivo inválido")
    private String motivo;
    @Size(max = 500, message = "Use até 500 caracteres no detalhe")
    private String detalhe;
}
