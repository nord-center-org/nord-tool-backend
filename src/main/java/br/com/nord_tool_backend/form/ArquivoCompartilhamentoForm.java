package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** Dá (ou muda) o acesso de uma pessoa, equipe ou obra. */
@Data
public class ArquivoCompartilhamentoForm {
    @NotBlank(message = "Escolha com quem compartilhar (pessoa, equipe ou obra)")
    private String cdAlcance;
    @NotNull(message = "Escolha com quem compartilhar")
    @Positive(message = "Escolha com quem compartilhar")
    private Long idAlvo;
    @NotBlank(message = "Escolha Ver ou Editar")
    private String cdNivel;
}
