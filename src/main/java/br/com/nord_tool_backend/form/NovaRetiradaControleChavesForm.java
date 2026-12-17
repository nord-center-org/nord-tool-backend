package br.com.nord_tool_backend.form;

import br.com.nord_tool_backend.domain.RequisicaoChave;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;

import java.time.LocalDateTime;

@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class NovaRetiradaControleChavesForm {
    @NotBlank
    private String nmTipoItem;

    @Positive
    private Long idApartamentoVistoria;

    @Positive
    private Long idFerramenta;

    @NotNull
    @Positive
    private Long idUserRetirada;

    /** Ignorado: quem libera é sempre o usuário logado. Mantido para clientes antigos. */
    private Long idUserLiberacao;

    /** Até quando a chave deve voltar (opcional). */
    private LocalDateTime dtPrevisaoDevolucao;

    /** Para que a chave foi retirada (opcional, ex.: "Vistoria" ou "Reparo · fechadura"). */
    @Size(max = 150)
    private String dsMotivo;

    public RequisicaoChave converterToDomain() {
        return RequisicaoChave.builder()
                .idApartamentoVistoria(idApartamentoVistoria)
                .idFerramenta(idFerramenta)
                .cdTipoItemRequisicao(nmTipoItem)
                .idUserRetirada(idUserRetirada)
                .idUserLiberacao(idUserLiberacao)
                .dtPrevisaoDevolucao(dtPrevisaoDevolucao)
                .dsMotivo(dsMotivo)
                .build();
    }
}
