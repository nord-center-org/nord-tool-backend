package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.GameSalaDto;
import br.com.nord_tool_backend.dto.GameSalaSnesResumoDto;
import java.util.List;
import com.fasterxml.jackson.databind.node.ObjectNode;
import br.com.nord_tool_backend.websocket.CanalSala;

public interface GameSalaService {

    /** Abre uma sala para um jogo; quem cria hospeda (vaga 0, a tela grande). */
    GameSalaDto criar(String jogo);

    /** Entra (ou volta) numa sala pelo código; a mesma pessoa volta sempre para a mesma vaga. */
    GameSalaDto entrar(String codigo);

    /** Entra somente numa partida de SNES; não ocupa vagas de salas em modo controle. */
    GameSalaDto entrarSnes(String codigo);

    List<GameSalaSnesResumoDto> salasSnes();

    List<GameSalaSnesResumoDto> salasNativas();

    void fecharSnes(String codigo);

    ObjectNode quadrosSnes(String codigo, int desde);

    /** Liga a conexão ao bilhete; bilhete inválido, usado ou vencido fecha a conexão. */
    void conectar(String bilhete, CanalSala canal);

    void receber(CanalSala canal, String mensagem);

    void desconectar(CanalSala canal);

    /** Fecha as salas vazias ou antigas. */
    void limpar();
}
