package br.com.nord_tool_backend.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** Controle de FVs por ciclo da Escadinha. */
public final class FvDto {
    private FvDto() {
    }

    /** FVs que um ciclo exige, na ordem. */
    @Data
    public static class ConfigCiclo {
        private String cdCiclo;
        private List<String> fvs = new ArrayList<>();
    }

    @Data
    public static class Inicio {
        private Long idTorre;
        private String cdPavimento;
        private String cdCiclo;
        private String dhInicio;
    }

    @Data
    public static class Registro {
        private Long id;
        private Long idTorre;
        private String nmTorre;
        private String cdPavimento;
        private String cdCiclo;
        private String nmFv;
        private String txLink;
        /** PENDENTE_CRIAR, ABERTA, EM_ANDAMENTO, APROVADA, REPROVADA ou CANCELADA. */
        private String cdStatus;
        /** Veio da configuração do ciclo (pendência automática). */
        private boolean automatica;
        private String nmUsuario;
        private String dhCriacao;
        private String dhAtualizacao;
    }

    /** Resultado do registro de inícios: quantos ciclos começaram agora e quantas pendências nasceram. */
    @Data
    public static class Inicios {
        private int novos;
        private int pendencias;
    }
}
