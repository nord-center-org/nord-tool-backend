package br.com.nord_tool_backend.dto;

import br.com.nord_tool_backend.domain.PresencaComputador;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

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

    public static ComputadorDto de(PresencaComputador p, boolean online, boolean abaixoDaMinima) {
        return new ComputadorDto(p.getCdAparelho(), p.getNmAparelho(), p.getCdVersao(), p.getCdPlataforma(),
                p.getDhUltimaPresenca(), online, abaixoDaMinima);
    }
}
