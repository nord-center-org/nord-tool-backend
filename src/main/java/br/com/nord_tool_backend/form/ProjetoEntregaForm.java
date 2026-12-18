package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Nova entrega de folha de projeto. */
@Data
public class ProjetoEntregaForm {
    @NotBlank(message = "Informe o projeto")
    @Size(max = 120, message = "O projeto pode ter no máximo 120 caracteres")
    private String projeto;
    @NotBlank(message = "Informe a disciplina")
    @Size(max = 80, message = "A disciplina pode ter no máximo 80 caracteres")
    private String disciplina;
    @NotBlank(message = "Informe a folha")
    @Size(max = 60, message = "A folha pode ter no máximo 60 caracteres")
    private String folha;
    @NotBlank(message = "Escolha para quem a folha foi liberada")
    @Size(max = 150, message = "Nome grande demais")
    private String liberadoPara;
    @Size(max = 500, message = "A observação pode ter no máximo 500 caracteres")
    private String observacao;
}
