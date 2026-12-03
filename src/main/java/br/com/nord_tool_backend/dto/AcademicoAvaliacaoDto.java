package br.com.nord_tool_backend.dto;

import lombok.Data;

import java.time.LocalDate;

/**
 * Prova, entrega ou trabalho. A data segue o item do cronograma quando ele existe (mudar lá muda aqui);
 * nmStatusCronograma é o status do item (finalizada = já feita).
 */
@Data
public class AcademicoAvaliacaoDto {
    private Long id;
    private Long idMateria;
    private String nmMateria;
    private Long idCurso;
    private String nmCurso;
    private String cdTipo;
    private String nmTitulo;
    private LocalDate dtAvaliacao;
    private String nmHorario;
    private String txObservacao;
    private Long idCronogramaSemanal;
    private String nmStatusCronograma;
}
