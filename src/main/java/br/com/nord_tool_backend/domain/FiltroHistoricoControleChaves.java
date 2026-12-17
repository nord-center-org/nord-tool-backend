package br.com.nord_tool_backend.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/** Filtros do histórico do Controle de Chaves, já normalizados pelo serviço e aplicados no SQL. */
@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class FiltroHistoricoControleChaves {
    /** Texto já pronto para o ILIKE (vazio = sem busca). */
    private String busca;
    /** Status já validado (vazio = todos). */
    private String status;
    /** Fases da obra escolhida (nulo = todas as fases do escopo). */
    private List<Long> fasesObra;
    /** Início (inclusivo) do período. */
    private LocalDateTime de;
    /** Fim (exclusivo) do período. */
    private LocalDateTime ate;
    private Long idApartamentoVistoria;
    private Long idFerramenta;
    private Long idUserRetirada;
    private int limite;
    private long offset;
}
