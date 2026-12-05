package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Com quem dá para compartilhar: pessoas, equipes e obras de quem compartilha. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AlvosCompartilhamentoDto {
    private List<PessoaCronogramaDto> pessoas;
    private List<CronogramaEquipeDto> equipes;
    private List<ObraAlvoDto> obras;

    @Data
    public static class ObraAlvoDto {
        private Long id;
        private String nmObra;
    }
}
