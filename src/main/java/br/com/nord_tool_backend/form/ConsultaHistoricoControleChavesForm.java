package br.com.nord_tool_backend.form;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/** Filtros do histórico (P1-14, P1-30, P1-32): vêm da URL e são aplicados no banco. */
@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ConsultaHistoricoControleChavesForm {
    private String busca;
    private String status;
    private String idObra;
    /** Primeiro dia (inclusive). */
    private LocalDate de;
    /** Último dia (inclusive). */
    private LocalDate ate;
    private Long idApartamentoVistoria;
    private Long idFerramenta;
    private Long idUserRetirada;
    private int limite;
    private int pagina;
}
