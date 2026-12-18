package br.com.nord_tool_backend.form;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

@Data
public class CubicagemForm {
    @NotBlank(message = "Dê um nome à cubicagem")
    @Size(max = 120, message = "O nome tem no máximo 120 caracteres")
    private String nmTitulo;
    @DecimalMin(value = "0", message = "A perda vai de 0 a 50%")
    @DecimalMax(value = "50", message = "A perda vai de 0 a 50%")
    private BigDecimal nrPerda;
    /** Lista de peças, como a tela monta. */
    private JsonNode pecas;
    /** Obrigatória ao alterar. */
    private Integer nrVersao;
}
