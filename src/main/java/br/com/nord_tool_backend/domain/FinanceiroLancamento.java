package br.com.nord_tool_backend.domain;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter @Setter @NoArgsConstructor
public class FinanceiroLancamento extends GlobalDomain {
    private String cdRequisicao;
    /** Dia 1 do mês a que o lançamento pertence. */
    private LocalDate dtCompetencia;
    private LocalDate dtLancamento;
    private Long idCategoria;
    /** Vêm dos joins com categoria, pessoa e usuário. */
    private String nmCategoria;
    private String cdTipo;
    private Long idPessoa;
    private String nmPessoa;
    private String dsLancamento;
    private BigDecimal vlLancamento;
    private Boolean inRealizado;
    /** Preenchido nos lançamentos gerados por uma recorrência. */
    private Long idRecorrencia;
    /** Preenchido nos lançamentos criados por uma importação de extrato (SPEC-39). */
    private Long idImportacao;
    /** SPEC-39 E13: conta de onde veio o extrato (nula nos manuais). */
    private String nmConta;
    /** SPEC-39 E13: entrou, mas parece com outro lançamento; a pessoa mantém ou apaga. */
    private Boolean inRevisar;
    private String dsRevisar;
    /** SPEC-39 E14: saída numa conta e entrada na outra da própria pessoa; fica fora dos totais. */
    private Boolean inTransferencia;
    private Long idLancamentoPar;
    private Integer nrParcela;
    private Integer qtParcela;
    private Long idUsuarioCriacao;
    private String nmUsuarioCriacao;
    private Integer nrVersao;
    private LocalDateTime dhAlteracao;
}
