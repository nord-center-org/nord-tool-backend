package br.com.nord_tool_backend.dto;

import br.com.nord_tool_backend.domain.PresencaComputador;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data @AllArgsConstructor @NoArgsConstructor
public class ComputadorDto {
    private String cdAparelho;
    private String nmAparelho;
    private String cdVersao;
    private String cdPlataforma;
    /** Instante ISO do último sinal; a tela mostra "há X minutos". */
    private Instant dhUltimaPresenca;
    private boolean inOnline;
    /** Verdadeiro quando a versão está abaixo da mínima: o Exe mostra o aviso de atualizar. */
    private boolean inAbaixoDaMinima;
    /**
     * Comandos pedidos pelo celular ou pelo site (SPEC-40 E013). Na resposta do sinal são os que o Exe deve executar
     * agora (e saem da fila); na listagem são os que ainda esperam o próximo sinal.
     */
    private List<String> cdComandos;

    public static ComputadorDto de(PresencaComputador p, boolean online, boolean abaixoDaMinima, List<String> comandos) {
        return new ComputadorDto(p.getCdAparelho(), p.getNmAparelho(), p.getCdVersao(), p.getCdPlataforma(),
                p.getDhUltimaPresenca(), online, abaixoDaMinima, comandos == null ? List.of() : List.copyOf(comandos));
    }
}
