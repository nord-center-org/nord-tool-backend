package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Data
public class MapaMentalForm {
    /** LIVRE ou FLUXO (só ao criar). */
    @Pattern(regexp = "^(LIVRE|FLUXO)$", message = "Tipo inválido")
    private String cdTipo;
    @Size(min = 1, max = 120, message = "O nome tem de 1 a 120 caracteres")
    private String nmTitulo;
    /** JSON do mapa; nulo mantém o que está salvo (ou, ao criar, começa com o nó central). */
    private String txConteudo;
    /** Obrigatória ao alterar. */
    private Integer nrVersao;
}
