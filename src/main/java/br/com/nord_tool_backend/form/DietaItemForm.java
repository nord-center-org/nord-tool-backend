package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Um alimento de um prato ou receita: quantidade em gramas e os macros dessa quantidade. Também é o formato devolvido. */
@Data
public class DietaItemForm {
    @NotBlank(message = "Informe o alimento")
    @Size(max = 80, message = "O alimento deve ter no máximo 80 caracteres")
    private String nmAlimento;

    @NotNull(message = "Informe a quantidade")
    @DecimalMin(value = "0", message = "Quantidade: de 0 a 5000 g")
    @DecimalMax(value = "5000", message = "Quantidade: de 0 a 5000 g")
    private BigDecimal nrQuantidadeG;

    @NotNull(message = "Informe as calorias")
    @DecimalMin(value = "0", message = "Calorias: de 0 a 10000")
    @DecimalMax(value = "10000", message = "Calorias: de 0 a 10000")
    private BigDecimal nrKcal;

    @DecimalMin(value = "0", message = "Proteína: de 0 a 1000 g")
    @DecimalMax(value = "1000", message = "Proteína: de 0 a 1000 g")
    private BigDecimal nrProteinaG;

    @DecimalMin(value = "0", message = "Carboidrato: de 0 a 1000 g")
    @DecimalMax(value = "1000", message = "Carboidrato: de 0 a 1000 g")
    private BigDecimal nrCarboidratoG;

    @DecimalMin(value = "0", message = "Gordura: de 0 a 1000 g")
    @DecimalMax(value = "1000", message = "Gordura: de 0 a 1000 g")
    private BigDecimal nrGorduraG;
}
