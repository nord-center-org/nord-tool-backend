package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** FV cadastrada à mão ou atualizada (nome, link do Snag e status). Torre, pavimento e ciclo só valem no cadastro. */
@Data
public class FvRegistroForm {
    private Long idTorre;
    @Pattern(regexp = "^[A-Za-z0-9_.-]{1,64}$", message = "Pavimento inválido")
    private String pavimento;
    @Pattern(regexp = "^[A-Za-z0-9_.-]{1,64}$", message = "Ciclo inválido")
    private String ciclo;
    @NotBlank(message = "Informe o nome da FV")
    @Size(max = 150, message = "O nome pode ter no máximo 150 caracteres")
    private String nome;
    @Size(max = 500, message = "O link pode ter no máximo 500 caracteres")
    private String link;
    private String status;
    /** Obrigatório quando a FV passa a Cancelada. */
    @Size(max = 300, message = "O motivo pode ter no máximo 300 caracteres")
    private String motivo;
}
