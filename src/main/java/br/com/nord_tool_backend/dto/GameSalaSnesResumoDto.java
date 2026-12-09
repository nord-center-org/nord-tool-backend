package br.com.nord_tool_backend.dto;

import lombok.Value;
import java.util.List;

@Value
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
}
