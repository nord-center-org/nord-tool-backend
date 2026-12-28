package br.com.nord_tool_backend.dto;

import br.com.nord_tool_backend.domain.FinanceiroImportacao;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Resumo de uma importação de extrato: o que entrou, o que já existia e o que ficou para classificar. */
@Data @AllArgsConstructor @NoArgsConstructor
public class FinanceiroImportacaoDto {
    private Long idImportacao;
    private String cdFormato;
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "dd/MM/yyyy", locale = "pt_BR")
    private LocalDate dtInicio;
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "dd/MM/yyyy", locale = "pt_BR")
    private LocalDate dtFim;
    private int qtLinhas;
    private int qtLancadas;
    private int qtRepetidas;
    private int qtMesFechado;
    private int qtAClassificar;
    /** CONCLUIDA | DESFEITA */
    private String cdSituacao;
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "dd/MM/yyyy HH:mm", locale = "pt_BR")
    private LocalDateTime dhCriacao;
    /** SPEC-39 E13 a E15: de que conta é o extrato e o que a conferência achou. */
    private String nmConta;
    private int qtJaLancadas;
    private int qtTransferencias;
    private int qtRevisar;
    private int qtCategoriasNovas;
    /** Só na resposta da importação (não fica gravado): o que vale a pessoa olhar, até 50. */
    private List<FinanceiroAchadoDto> achados = new ArrayList<>();

    public static FinanceiroImportacaoDto de(FinanceiroImportacao i) {
        return new FinanceiroImportacaoDto(i.getId(), i.getCdFormato(), i.getDtInicio(), i.getDtFim(), n(i.getQtLinhas()),
                n(i.getQtLancadas()), n(i.getQtRepetidas()), n(i.getQtMesFechado()), n(i.getQtAClassificar()),
                i.getCdSituacao(), i.getDhCriacao(), i.getNmConta(), n(i.getQtJaLancadas()), n(i.getQtTransferencias()),
                n(i.getQtRevisar()), n(i.getQtCategoriasNovas()), new ArrayList<>());
    }

    private static int n(Integer v) {
        return v == null ? 0 : v;
    }
}
