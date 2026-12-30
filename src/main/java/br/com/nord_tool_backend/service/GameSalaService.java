package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.GameSalaDto;
import br.com.nord_tool_backend.dto.GameSalaPrivacidadeDto;
import br.com.nord_tool_backend.dto.GameSalaSnesResumoDto;
import java.util.List;
import tools.jackson.databind.node.ObjectNode;
import br.com.nord_tool_backend.websocket.CanalSala;

public interface GameSalaService {

    /** Abre uma sala para um jogo; quem cria hospeda (vaga 0, a tela grande). */
    default GameSalaDto criar(String jogo) { return criar(jogo, null); }

    GameSalaDto criar(String jogo, String dispositivo);

    int MAX_ESTADO_INICIAL_SNES = 1024 * 1024;

    GameSalaDto criarSnesDeEstado(String jogo, String dispositivo, String rom, String motor, byte[] estado);

    ObjectNode estadoInicialSnes(String codigo, String dispositivo);

    /** Entra (ou volta) numa sala pelo código; a mesma pessoa volta sempre para a mesma vaga. */
    GameSalaDto entrar(String codigo);
    GameSalaDto entrar(String codigo, String convite);
    GameSalaDto entrar(String codigo, String convite, boolean assistir);
    GameSalaPrivacidadeDto privacidade(String codigo);
    GameSalaPrivacidadeDto alterarPrivacidade(String codigo, boolean privada);
    GameSalaPrivacidadeDto renovarConvite(String codigo);
    ObjectNode consultarAvisosWilddraw();
    ObjectNode preferenciaAvisosWilddraw(boolean habilitado);
    ObjectNode convidarAvisoWilddraw(String codigo, String destino);
    ObjectNode aceitarAvisoWilddraw(String id);
    ObjectNode dispensarAvisoWilddraw(String id);

    /** Etapa 47 do NordGames: com {@code assistir}, sala cheia ou em partida vira espectador e entra na rodada seguinte. */
    default GameSalaDto entrar(String codigo, boolean assistir) { return entrar(codigo); }

    /** Entra somente numa partida de SNES; não ocupa vagas de salas em modo controle. */
    default GameSalaDto entrarSnes(String codigo) { return entrarSnes(codigo, null); }

    GameSalaDto entrarSnes(String codigo, String dispositivo);

    List<GameSalaSnesResumoDto> salasSnes();

    List<GameSalaSnesResumoDto> salasNativas();

    default void fecharSnes(String codigo) { fecharSnes(codigo, null); }

    void fecharSnes(String codigo, String dispositivo);

    default ObjectNode quadrosSnes(String codigo, int desde) { return quadrosSnes(codigo, desde, null); }

    ObjectNode quadrosSnes(String codigo, int desde, String dispositivo);

    /** Liga a conexão ao bilhete; bilhete inválido, usado ou vencido fecha a conexão. */
    void conectar(String bilhete, CanalSala canal);

    void receber(CanalSala canal, String mensagem);

    void desconectar(CanalSala canal);

    /** Fecha as salas vazias ou antigas. */
    void limpar();
}
