package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

@Data
public class AcademicoCursoForm {
    @NotBlank(message = "Dê um nome ao curso")
    @Size(max = 120, message = "O nome do curso tem no máximo 120 caracteres")
    private String nmCurso;
    @Size(max = 120, message = "O nome da instituição tem no máximo 120 caracteres")
    private String nmInstituicao;
    @Size(max = 60, message = "O período tem no máximo 60 caracteres")
    private String txPeriodo;
    @Size(max = 20000, message = "A ementa tem no máximo 20.000 caracteres")
    private String txEmenta;
    /** Só ao criar: as matérias do curso (a grade colada). */
    @Valid
    @Size(max = 120, message = "No máximo 120 matérias por vez")
    private List<AcademicoMateriaForm> materias;
    /** Só ao criar: abre um caderno no Bloco de notas para cada matéria. */
    private Boolean criarCadernos;
}
