package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Data
public class AcademicoMateriaForm {
    @NotBlank(message = "Dê um nome à matéria")
    @Size(max = 120, message = "O nome da matéria tem no máximo 120 caracteres")
    private String nmMateria;
    @Size(max = 120, message = "O nome do professor tem no máximo 120 caracteres")
    private String nmProfessor;
    @Min(value = 1, message = "O semestre vai de 1 a 20")
    @Max(value = 20, message = "O semestre vai de 1 a 20")
    private Integer nrSemestre;
    /** Posição dentro do semestre; vazio vai para o fim. */
    private Integer nrOrdem;
}
