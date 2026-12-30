package br.com.nord_tool_backend.form;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** Pedido do Estúdio IA (Marketing v4): receita, texto do pedido, formato e semente opcional. */
@Data
public class MarketingIaForm {
    @NotBlank @Size(max = 40) private String receita;
    @NotBlank @Size(min = 3, max = 1500) private String prompt;
    @Pattern(regexp = "VERTICAL|QUADRADO") private String formato;
    @Min(0) @Max(2_147_483_647L) private Long semente;
}
