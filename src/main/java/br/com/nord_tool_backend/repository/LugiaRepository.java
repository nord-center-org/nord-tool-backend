package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.LugiaAssistenteDto;
import br.com.nord_tool_backend.dto.LugiaConversaDto;
import br.com.nord_tool_backend.dto.LugiaMensagemDto;
import br.com.nord_tool_backend.dto.LugiaPessoaDto;

import java.util.List;
import java.util.Optional;

public interface LugiaRepository {

    List<LugiaConversaDto> listarConversas(Long idUsuario);

    /** Conversa do usuário (vazio se não existir ou for de outra pessoa). */
    Optional<LugiaConversaDto> buscarConversa(Long idUsuario, Long idConversa);

    Long criarConversa(Long idUsuario, String titulo);

    /** v5: conversa do usuário com outra pessoa (sem IA). */
    /** v5/v7: conversa com uma pessoa; {@code assistente} (ex.: rodolfo) quando a pessoa responde por um assistente. */
    Long criarConversaComPessoa(Long idUsuario, String titulo, Long idPessoa, String assistente);

    /** v5: marca a conversa como lida pelo usuário (dono ou pessoa). */
    void marcarLida(Long idConversa, Long idUsuario);

    /** v5: pessoas ativas e aprovadas, menos o próprio usuário. */
    List<LugiaPessoaDto> pessoas(Long idUsuario);

    /** v7: integrantes humanos ativos da Central da Equipe, com o login (ativo e aprovado) que responde por cada um. */
    List<LugiaAssistenteDto> assistentes();

    /** v7: liga a ficha ao login (ou desliga, com null). Falso quando a ficha não existe ou não é humana. */
    boolean ligarAssistente(String codigo, Long idUsuario);

    /** v7: o login existe, está ativo e aprovado. */
    boolean usuarioApto(Long idUsuario);

    boolean renomear(Long idUsuario, Long idConversa, String titulo);

    boolean excluir(Long idUsuario, Long idConversa);

    void definirSessaoAgente(Long idConversa, String sessao);

    /** SPEC-10 E03: a conversa teve dado sensível e fica marcada até o fim. */
    void marcarDadoSensivel(Long idConversa);

    List<LugiaMensagemDto> mensagens(Long idConversa);

    void adicionarMensagem(Long idConversa, LugiaMensagemDto mensagem, String modelo, Integer tokensEntrada, Integer tokensSaida);

    Optional<String> lerConfiguracao(String chave);

    void gravarConfiguracao(String chave, String valor);
}
