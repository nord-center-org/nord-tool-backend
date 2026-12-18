package br.com.nord_tool_backend.form;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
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
