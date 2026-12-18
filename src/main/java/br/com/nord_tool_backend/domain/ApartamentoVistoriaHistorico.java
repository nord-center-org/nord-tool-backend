package br.com.nord_tool_backend.domain;

import lombok.EqualsAndHashCode;
import lombok.Builder;
import lombok.Data;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

@EqualsAndHashCode(callSuper = false)
@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ApartamentoVistoriaHistorico extends GlobalDomain implements Serializable {
    @Serial
    private static final long serialVersionUID = 325243634534646L;

    private Long id;
    private Long idApartamentoVistoria;
    private Integer nrVersao;
    private String nmAtributo;
    private String txAnterior;
    private String txAtual;
    private LocalDateTime dtAlteracao;
    private String nmUsuario;
}
