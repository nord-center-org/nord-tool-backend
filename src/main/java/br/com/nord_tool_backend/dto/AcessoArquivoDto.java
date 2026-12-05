package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Painel "Quem tem acesso": o dono no topo, os alcances e o nível de quem está vendo. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AcessoArquivoDto {
    private Long idDono;
    private String nmDono;
    /** DONO | EDITAR | VER */
    private String cdMeuNivel;
    private List<CompartilhamentoDto> itens;
}
