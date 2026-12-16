package br.com.nord_tool_backend.form;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;
import java.util.List;

/** Várias retiradas recebidas de uma vez. */
@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class RecebimentoLoteControleChavesForm {
    @NotEmpty
    @Size(max = 100)
    private List<Long> idsRequisicao;

    /** Quem trouxe as chaves; sem valor, cada uma vale quem a retirou. */
    @Positive
    private Long idUserDevolucao;
}
