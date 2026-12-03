package br.com.nord_tool_backend.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** Pendência de canteiro com a sequência de registros (abertura e revisões, com foto). Datas em yyyy-MM-dd. */
@Data
public class PendenciaCanteiroDto {
    private Long id;
    private String nmLocal;
    private String txDescricao;
    private String dtOrigem;
    /** Dia em que foi marcada como corrigida (ou null, se aberta). */
    private String dtCorrigida;
    private String nmUsuario;
    private List<Registro> registros = new ArrayList<>();

    @Data
    public static class Registro {
        private Long id;
        private Long idPendencia;
        private String dtRegistro;
        /** ABERTA, NAO_CORRIGIDA ou CORRIGIDA. */
        private String cdSituacao;
        private boolean temFoto;
        private String txObservacao;
        private String nmUsuario;
    }
}
