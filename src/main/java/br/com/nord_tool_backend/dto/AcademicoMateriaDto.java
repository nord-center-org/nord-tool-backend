package br.com.nord_tool_backend.dto;

import lombok.Data;

/** Matéria de um curso. qtItens conta os cadernos, planilhas e documentos ligados a ela no Bloco de notas. */
@Data
public class AcademicoMateriaDto {
    private Long id;
    private Long idCurso;
    private String nmMateria;
    private String nmProfessor;
    private Integer nrSemestre;
    private Integer nrOrdem;
    private Long qtItens;
}
