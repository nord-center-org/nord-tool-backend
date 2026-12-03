package br.com.nord_tool_backend.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Lote de cerâmica de uma obra, com os nomes de campo que a tela usa. */
@Data
public class LoteCeramicaDto {
    private Long id;
    private String torre;
    private String pavimento;
    private String ambiente;
    private String fornecedor;
    private String produto;
    private String lote;
    private String tonalidade;
    private String calibre;
    /** yyyy-MM-dd ou vazio. */
    private String dataFabricacao;
    private String dataRecebimento;
    private BigDecimal qtdRecebida;
    private BigDecimal qtdAplicada;
    private String notaFiscal;
    private String status;
    private String observacoes;
    private String nmUsuario;
    private LocalDateTime dhAtualizacao;
}
