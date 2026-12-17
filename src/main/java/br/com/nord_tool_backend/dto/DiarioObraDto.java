package br.com.nord_tool_backend.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Um dia do diário de obra (FUNC-09). Na lista vem sem as fotos (só a quantidade e a capa). */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DiarioObraDto {
    private Long id;
    private Long idObra;
    private LocalDate dtDia;
    private String txResumo;
    /** ABERTO ou FECHADO. */
    private String cdStatus;
    @JsonIgnore
    private Long idArquivoPdf;
    private Boolean temPdf;
    private Long idUsuarioCriacao;
    private String nmCriacao;
    private String nmFechamento;
    private LocalDateTime dhCriacao;
    private LocalDateTime dhFechamento;
    private Integer qtFotos;
    private Long idFotoCapa;
    private List<DiarioObraFotoDto> fotos;
    /** Histórico do dia (v2): só ao abrir um dia, do mais antigo ao mais novo. */
    private List<DiarioObraEventoDto> eventos;
    /** Na busca (v2): a primeira legenda que tem o texto procurado. */
    private String txLegendaAchada;
}
