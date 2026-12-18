package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Medidas de um dia (lançar de novo no mesmo dia substitui). Pelo menos uma medida é obrigatória. */
@Data
public class MedidaCorporalForm {
    @NotNull(message = "Informe a data")
    private LocalDate dtMedida;

    @DecimalMin(value = "20", message = "Peso: de 20 a 400 kg")
    @DecimalMax(value = "400", message = "Peso: de 20 a 400 kg")
    private BigDecimal nrPesoKg;

    @DecimalMin(value = "10", message = "Pescoço: de 10 a 100 cm")
    @DecimalMax(value = "100", message = "Pescoço: de 10 a 100 cm")
    private BigDecimal nrPescocoCm;

    @DecimalMin(value = "30", message = "Cintura: de 30 a 300 cm")
    @DecimalMax(value = "300", message = "Cintura: de 30 a 300 cm")
    private BigDecimal nrCinturaCm;

    @DecimalMin(value = "30", message = "Quadril: de 30 a 300 cm")
    @DecimalMax(value = "300", message = "Quadril: de 30 a 300 cm")
    private BigDecimal nrQuadrilCm;

    @DecimalMin(value = "30", message = "Peito: de 30 a 300 cm")
    @DecimalMax(value = "300", message = "Peito: de 30 a 300 cm")
    private BigDecimal nrPeitoCm;

    @DecimalMin(value = "10", message = "Braço: de 10 a 100 cm")
    @DecimalMax(value = "100", message = "Braço: de 10 a 100 cm")
    private BigDecimal nrBracoCm;

    @DecimalMin(value = "20", message = "Coxa: de 20 a 150 cm")
    @DecimalMax(value = "150", message = "Coxa: de 20 a 150 cm")
    private BigDecimal nrCoxaCm;

    @Size(max = 300, message = "A observação deve ter no máximo 300 caracteres")
    private String txObservacao;
}
