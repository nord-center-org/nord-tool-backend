package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Caderno, planilha ou documento criado para uma matéria (o id é o do Bloco de notas). */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AcademicoMaterialDto {
    private String cdTipo;
    private Long id;
    private String nmTitulo;
}
