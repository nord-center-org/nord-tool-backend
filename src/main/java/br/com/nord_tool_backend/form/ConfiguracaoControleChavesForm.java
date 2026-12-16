package br.com.nord_tool_backend.form;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.util.List;

/** Cargos que podem liberar chaves (lista vazia = qualquer cargo com acesso de escrita). */
@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ConfiguracaoControleChavesForm {
    @NotNull
    @Size(max = 200)
    private List<Long> idsCargosLiberadores;
}
