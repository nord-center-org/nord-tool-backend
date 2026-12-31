package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data @AllArgsConstructor @NoArgsConstructor
public class ComputadorListaDto {
    /** Versão mínima do Exe aceita agora (configurada no deploy). */
    private String cdVersaoMinima;
    private List<ComputadorDto> computadores;
}
