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
        /** Registrado sem gerar pendências (ciclo configurado depois de já ter começado no pavimento). */
        private boolean semPendencias;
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
        /** FV original da cadeia quando esta é uma reinspeção; vazio nas demais. */
        private Long idFvOrigem;
    }

    /** Uma linha do histórico da FV: criação, link colado, mudança de status ou reinspeção aberta. */
    @Data
    public static class Evento {
        /** CRIACAO, LINK, STATUS ou REINSPECAO. */
        private String cdEvento;
        private String cdStatusDe;
        private String cdStatusPara;
        private String txLink;
        /** Motivo do cancelamento ou nome da reinspeção aberta. */
        private String txObservacao;
        private String nmUsuario;
        private String dhEvento;
    }

    /** Resultado da mudança de status em lote: quais FVs passaram e quais ficaram de fora (com o motivo). */
    @Data
    public static class StatusEmLote {
        private List<Long> atualizadas = new ArrayList<>();
        private List<Recusa> recusadas = new ArrayList<>();
    }

    @Data
    public static class Recusa {
        private Long id;
        private String nmFv;
        private String motivo;
    }

    /** Resultado do registro de inícios: quantos ciclos começaram agora e quantas pendências nasceram. */
    @Data
    public static class Inicios {
        private int novos;
        private int pendencias;
    }
}
