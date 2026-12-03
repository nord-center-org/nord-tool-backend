package br.com.nord_tool_backend.dto;

import lombok.Data;

/** Marcação de uma atividade da Escadinha num apartamento (CONCLUIDA ou PENDENCIA), com foto e descrição. */
@Data
public class PendenciaApartamentoDto {
    private Long id;
    private Long idApartamento;
    private Long idTorre;
    /** Célula da Escadinha: pavimento|lado|atividade. */
    private String cdCelula;
    private String nmAtividade;
    private String cdSituacao;
    private String txDescricao;
    private boolean temFoto;
    private String nmUsuario;
    private String dhCriacao;

    @Data
    public static class Resumo {
        private Long idApartamento;
        private int qtPendencias;
        private int qtConcluidas;
        private String dhUltimo;
    }
}
