package br.com.nord_tool_backend.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data @AllArgsConstructor @NoArgsConstructor
public class CaixinhaResumoDto {
    private BigDecimal total;
    private BigDecimal pago;
    /** total - pago. O nome do JSON fica no getter (abaixo), onde o Jackson 2.18+ o procura. */
    private BigDecimal aPagar;
    private Integer qtLancamentos;
    private Integer qtPagos;
    private Integer qtPendentes;

    /**
     * O Lombok geraria getAPagar(), que o Jackson lê como "apagar". Até o Jackson 2.17 o @JsonProperty no campo
     * renomeava o getter; a partir do 2.18 (Spring Boot 3.5) o getter fica separado e o JSON sairia com "apagar" e
     * "aPagar". Com a anotação no getter, os dois saem iguais.
     */
    @JsonProperty("aPagar")
    public BigDecimal getAPagar() {
        return aPagar;
    }
}
