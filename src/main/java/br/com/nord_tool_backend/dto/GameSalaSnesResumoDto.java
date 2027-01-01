package br.com.nord_tool_backend.dto;

import lombok.Value;
import lombok.AllArgsConstructor;
import java.util.List;

@Value
@AllArgsConstructor
public class GameSalaSnesResumoDto {
    String codigo;
    String jogo;
    int jogadores;
    int espectadores;
    boolean anfitriaoConectado;
    boolean emPartida;
    String anfitriaoNome;
    int maxJogadores;
    List<String> nomesJogadores;
    boolean podeSincronizar;
    String modo;
    GameSalaContratoDto contrato;

    public GameSalaSnesResumoDto(String codigo, String jogo, int jogadores, int espectadores, boolean anfitriaoConectado,
                               boolean emPartida, String anfitriaoNome, int maxJogadores, List<String> nomesJogadores,
                               boolean podeSincronizar) {
        this(codigo, jogo, jogadores, espectadores, anfitriaoConectado, emPartida, anfitriaoNome, maxJogadores,
                nomesJogadores, podeSincronizar, null, null);
    }
}
