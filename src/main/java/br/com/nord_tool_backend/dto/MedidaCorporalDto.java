package br.com.nord_tool_backend.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class MedidaCorporalDto {
    private Long id;
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
    private LocalDate dtMedida;
    private BigDecimal nrPesoKg;
    private BigDecimal nrPescocoCm;
    private BigDecimal nrCinturaCm;
    private BigDecimal nrQuadrilCm;
    private BigDecimal nrPeitoCm;
    private BigDecimal nrBracoCm;
    private BigDecimal nrCoxaCm;
    private String txObservacao;
}
