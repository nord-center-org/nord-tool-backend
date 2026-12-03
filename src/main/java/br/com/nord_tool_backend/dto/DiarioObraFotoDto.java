package br.com.nord_tool_backend.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;

/** Foto do diário de obra (FUNC-09). */
@Data
public class DiarioObraFotoDto {
    private Long id;
    private Long idDiario;
    @JsonIgnore
    private Long idArquivo;
    /** Versão da imagem para o cache do navegador (muda quando o arquivo muda). */
    private Long idImagem;
    private String txLegenda;
    private Integer nrOrdem;
    private String nmUsuario;
    private LocalDateTime dhEnvio;
}
