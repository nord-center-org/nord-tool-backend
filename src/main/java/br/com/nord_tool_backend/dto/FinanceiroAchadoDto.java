package br.com.nord_tool_backend.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Algo que a conferência do extrato achou e a pessoa pode querer ver (SPEC-39 E13 a E15).
 * JA_LANCADA: o lançamento manual que já tinha essa movimentação (o extrato não criou outro);
 * REVISAR: entrou, mas parece com outro (dsMotivo diz qual); TRANSFERENCIA: par entre contas próprias;
 * TRANSFERENCIA_POSSIVEL: pode ser transferência, a pessoa confirma; CATEGORIA_NOVA: categoria criada a partir do extrato.
 */
@Data @AllArgsConstructor @NoArgsConstructor
public class FinanceiroAchadoDto {
    private String cdAchado;
    private Long idLancamento;
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "dd/MM/yyyy", locale = "pt_BR")
    private LocalDate dtLancamento;
    private String dsLancamento;
    private BigDecimal vlLancamento;
    /** ENTRADA | SAIDA */
    private String cdTipo;
    private String dsMotivo;
    /** TRANSFERENCIA_POSSIVEL: o outro lado, para "É transferência" parear os dois. */
    private Long idLancamentoPar;
}
