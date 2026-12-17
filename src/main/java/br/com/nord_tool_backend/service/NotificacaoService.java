package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.NotificacaoCaixaDto;
import br.com.nord_tool_backend.dto.NotificacaoConfigDto;
import br.com.nord_tool_backend.dto.NotificacaoPreferenciaDto;
import br.com.nord_tool_backend.dto.PushInscricaoDto;
import br.com.nord_tool_backend.form.NotificacaoPreferenciaForm;
import br.com.nord_tool_backend.form.PushInscricaoForm;
import br.com.nord_tool_backend.security.UsuarioAutenticado;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface NotificacaoService {
    NotificacaoConfigDto config();

    void inscrever(PushInscricaoForm form);

    void cancelar(String endpoint);

    List<PushInscricaoDto> meusAparelhos();

    NotificacaoPreferenciaDto preferencias();

    NotificacaoPreferenciaDto salvarPreferencias(NotificacaoPreferenciaForm form);

    /** Manda um aviso de teste para os aparelhos da pessoa; devolve quantos. */
    int testar();

    // eventos (nunca lançam: aviso não pode quebrar a ação)
    void demandaCriada(Long idDemanda, UsuarioAutenticado ator);

    void demandaAlterada(Long idDemanda, UsuarioAutenticado ator, String oQue);

    void demandaCompartilhada(Long idDemanda, UsuarioAutenticado ator, Collection<Long> novos);

    void sacRespondido(Long idDono, Long idChamado, String titulo, String status, UsuarioAutenticado ator);

    /** SAC v6: chamado novo. Avisa quem tem ADMIN no SAC (menos quem abriu), pela preferência do SAC. */
    void sacAberto(Long idChamado, String titulo, UsuarioAutenticado ator);

    /** SAC v6: quem abriu disse que não resolveu e o chamado voltou para a esteira. Avisa quem tem ADMIN no SAC. */
    void sacReaberto(Long idChamado, String titulo, UsuarioAutenticado ator);

    /**
     * SAC v6: mensagem nova na conversa do chamado. Avisa o outro lado: quem abriu, quando escreve um administrador;
     * quem tem ADMIN no SAC, quando escreve quem abriu.
     */
    void sacMensagem(Long idDono, Long idChamado, String titulo, String trecho, UsuarioAutenticado ator);

    /**
     * Lugia v8: mensagem nova numa conversa com pessoa no chat da Lugia. Avisa só quem recebeu; {@code deQuem} é o nome
     * mostrado (o do assistente, quando a pessoa responde como Rodolfo) e {@code trecho}, o começo do texto.
     */
    void lugiaMensagem(Long idDestino, Long idConversa, String deQuem, String trecho, UsuarioAutenticado ator);

    /**
     * Caixa de notificações da pessoa (lida pelo app Android em segundo plano): os avisos depois de {@code depois}.
     * Sem {@code depois}, só diz de onde começar (o app não mostra avisos antigos ao instalar).
     */
    NotificacaoCaixaDto caixa(Long depois);

    /** Alguém alterou algo no NordTool: avisa os administradores (nunca lança, roda fora da requisição). */
    void atividade(UsuarioAutenticado autor, String metodo, String caminho);

    /**
     * Controle de Chaves v3: a chave passou da previsão de devolução. Avisa quem liberou (caixa do app e Web Push);
     * nunca lança, porque roda na rotina do servidor.
     */
    void chaveAtrasada(Long idDestino, Long idRequisicao, String titulo, String corpo);

    /** Lembretes do horário agendado e do prazo do dia (chamado a cada minuto). */
    void lembretes();

    /**
     * Diário de obra v2: lembra quem pode registrar que a obra ainda não tem o dia no diário. Respeita a preferência
     * "prazo do dia", manda uma vez por pessoa, obra e dia (mesmo com mais de um servidor) e nunca lança.
     */
    void diarioSemRegistro(Long idObra, String nmObra, LocalDate dia, Collection<Long> pessoas);
}
