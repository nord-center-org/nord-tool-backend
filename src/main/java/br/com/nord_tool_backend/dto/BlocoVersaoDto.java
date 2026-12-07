package br.com.nord_tool_backend.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Compartilhamento v2: uma versão anterior do texto (documento do caderno, planilha ou documento avulso), guardada
 * antes de um salvamento a substituir. Na lista vem sem o conteúdo.
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class BlocoVersaoDto {
    private Long id;
    /** DOCUMENTO_CADERNO ou ARQUIVO_BLOCO. */
    private String cdRecurso;
    private Long idRecurso;
    /** A versão que foi substituída. */
    private Integer nrVersao;
    /** Tamanho do conteúdo, em caracteres. */
    private Integer nrTamanho;
    /** Quem salvou por cima desta versão. */
    private String nmAutor;
    private LocalDateTime dhRegistro;
    /** Só ao abrir uma versão. */
    private String conteudo;
}
