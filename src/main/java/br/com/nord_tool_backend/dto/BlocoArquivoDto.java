package br.com.nord_tool_backend.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.time.LocalDateTime;

/** Planilha ou documento avulso do bloco de notas. Na lista vem sem o conteúdo. */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class BlocoArquivoDto {
    private Long id;
    /** PLANILHA ou DOCUMENTO. */
    private String cdTipo;
    private String nmTitulo;
    private String cdCor;
    private Integer nrVersao;
    private LocalDateTime dhCriacao;
    private LocalDateTime dhAlteracao;
    /** Acadêmico (FUNC-17): matéria a que pertence (só na lista). */
    private Long idMateria;
    private String nmMateria;
    /** Compartilhamento v2: true quando é de quem pede; senão, de quem é e o nível (VER ou EDITAR). */
    private Boolean flProprio;
    private String nmDono;
    /** DONO, EDITAR ou VER. */
    private String cdNivel;
    /** JSON das abas (planilha) ou HTML (documento); só com o arquivo aberto. */
    private String conteudo;
}
