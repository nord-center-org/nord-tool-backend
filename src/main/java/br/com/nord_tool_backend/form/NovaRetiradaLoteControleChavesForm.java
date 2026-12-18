package br.com.nord_tool_backend.form;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

/** Várias chaves (ou ferramentas) retiradas juntas pela mesma pessoa. */
@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class NovaRetiradaLoteControleChavesForm {
    @NotBlank
    private String nmTipoItem;

    /** Ids dos apartamentos (tipo APARTAMENTO) ou das ferramentas (tipo FERRAMENTA). */
    @NotEmpty
    @Size(max = 50)
    private List<Long> idsItem;

    @NotNull
    @Positive
    private Long idUserRetirada;

    private LocalDateTime dtPrevisaoDevolucao;

    @Size(max = 150)
    private String dsMotivo;
}
