package br.com.nord_tool_backend.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Uma linha do histórico do dia no diário de obra (v2): ABERTO, FECHADO ou REABERTO, com quem, quando e o motivo.
 * Sem {@code id}, a linha foi montada a partir do próprio dia (dia registrado antes do histórico existir).
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DiarioObraEventoDto {
    private Long id;
    private Long idDiario;
    /** ABERTO, FECHADO ou REABERTO. */
    private String cdEvento;
    private Long idUsuario;
    private String nmUsuario;
    private LocalDateTime dhEvento;
    private String txMotivo;
    @JsonIgnore
    private Long idArquivoPdf;
    /** Versão do PDF que esta linha guardou (1, 2…); só na primeira linha que traz aquele PDF. */
    private Integer nrVersaoPdf;
}
