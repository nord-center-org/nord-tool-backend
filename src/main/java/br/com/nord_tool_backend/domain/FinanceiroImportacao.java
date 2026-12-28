package br.com.nord_tool_backend.domain;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Um extrato anexado na Gestão financeira (SPEC-39 E02). O arquivo não é guardado: só o hash e as contagens. */
@Getter @Setter @NoArgsConstructor
public class FinanceiroImportacao extends GlobalDomain {
    private String cdFormato;
    private String cdHashArquivo;
    private LocalDate dtInicio;
    private LocalDate dtFim;
    private Integer qtLinhas;
    private Integer qtLancadas;
    private Integer qtRepetidas;
    private Integer qtMesFechado;
    private Integer qtAClassificar;
    /** SPEC-39 E13 e E14: de que conta é o extrato e o que a conferência achou. */
    private String nmConta;
    private Integer qtJaLancadas;
    private Integer qtTransferencias;
    private Integer qtRevisar;
    private Integer qtCategoriasNovas;
    /** CONCLUIDA | DESFEITA */
    private String cdSituacao;
    private Long idUsuarioCriacao;
    private LocalDateTime dhCriacao;
}
