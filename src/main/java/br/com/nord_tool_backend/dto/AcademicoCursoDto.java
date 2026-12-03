package br.com.nord_tool_backend.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/** Curso do Acadêmico (FUNC-17). Na lista vem sem as matérias; aberto, com elas. */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AcademicoCursoDto {
    private Long id;
    private String nmCurso;
    private String nmInstituicao;
    private String txPeriodo;
    private String txEmenta;
    private LocalDateTime dhCriacao;
    private LocalDateTime dhAlteracao;
    private Long qtMaterias;
    private List<AcademicoMateriaDto> materias;
}
