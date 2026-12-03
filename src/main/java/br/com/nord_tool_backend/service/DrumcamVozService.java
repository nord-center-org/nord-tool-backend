package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.DrumcamVozSalaDto;
import br.com.nord_tool_backend.websocket.CanalSala;

/** Sala de Voz do Estúdio Drumcam: só o sinal do WebRTC passa pelo servidor; o áudio vai direto entre os músicos. */
public interface DrumcamVozService {

    DrumcamVozSalaDto criar(String nome);

    DrumcamVozSalaDto entrar(String codigo, String nome, String retomar);

    void conectar(String bilhete, CanalSala canal);

    void receber(CanalSala canal, String mensagem);

    void desconectar(CanalSala canal);

    void limpar();
}
