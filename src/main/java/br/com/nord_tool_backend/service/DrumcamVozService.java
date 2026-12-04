package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.DrumcamVozSalaDto;
import br.com.nord_tool_backend.dto.DrumcamVozSalaAbertaDto;
import br.com.nord_tool_backend.websocket.CanalSala;

import java.util.List;

/** Sala de Voz do Estúdio Drumcam: só o sinal do WebRTC passa pelo servidor; o áudio vai direto entre os músicos. */
public interface DrumcamVozService {

    default DrumcamVozSalaDto criar(String nome) {
        return criar(nome, null, false);
    }

    DrumcamVozSalaDto criar(String nome, String titulo, boolean listada);

    List<DrumcamVozSalaAbertaDto> abertas();

    DrumcamVozSalaDto entrar(String codigo, String nome, String retomar);

    void conectar(String bilhete, CanalSala canal);

    void receber(CanalSala canal, String mensagem);

    void desconectar(CanalSala canal);

    void limpar();
}
