package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

@Data
public class LoteCeramicaForm {
    @NotBlank(message = "Informe a torre")
    @Size(max = 60, message = "A torre deve ter no máximo 60 caracteres")
    private String torre;
    @NotBlank(message = "Informe o pavimento")
    @Size(max = 60, message = "O pavimento deve ter no máximo 60 caracteres")
    private String pavimento;
    @Size(max = 80, message = "O ambiente deve ter no máximo 80 caracteres")
    private String ambiente;
    @NotBlank(message = "Informe o fornecedor")
    @Size(max = 120, message = "O fornecedor deve ter no máximo 120 caracteres")
    private String fornecedor;
    @Size(max = 150, message = "O produto deve ter no máximo 150 caracteres")
    private String produto;
    @NotBlank(message = "Informe o número do lote")
    @Size(max = 60, message = "O lote deve ter no máximo 60 caracteres")
    private String lote;
    @Size(max = 40, message = "A tonalidade deve ter no máximo 40 caracteres")
    private String tonalidade;
    @Size(max = 40, message = "O calibre deve ter no máximo 40 caracteres")
    private String calibre;
    @Pattern(regexp = "^(\\d{4}-\\d{2}-\\d{2})?$", message = "Data de fabricação inválida")
    private String dataFabricacao;
    @Pattern(regexp = "^(\\d{4}-\\d{2}-\\d{2})?$", message = "Data de recebimento inválida")
    private String dataRecebimento;
    @NotNull(message = "Informe a quantidade recebida")
    @DecimalMin(value = "0", message = "A quantidade recebida não pode ser negativa")
    private BigDecimal qtdRecebida;
    @NotNull(message = "Informe a quantidade aplicada")
    @DecimalMin(value = "0", message = "A quantidade aplicada não pode ser negativa")
    private BigDecimal qtdAplicada;
    @Size(max = 60, message = "A nota fiscal deve ter no máximo 60 caracteres")
    private String notaFiscal;
    @NotBlank(message = "Informe o status")
    private String status;
    @Size(max = 4000, message = "As observações devem ter no máximo 4000 caracteres")
    private String observacoes;
}
