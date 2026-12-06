package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.LugiaTempoRealService;
import br.com.nord_tool_backend.service.NotificacaoService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * v8: canal de avisos (SSE) por pessoa, só em memória. A tela da Lugia abre o canal e, quando chega mensagem numa
 * conversa com pessoa, recebe o evento {@code mensagem} com o id da conversa e busca o conteúdo pela API de sempre
 * (o evento não leva o texto). Um sinal a cada 20 s mantém a conexão viva atrás do proxy. Com mais de uma instância
 * do backend, o aviso só chega a quem está conectado na mesma; a notificação no celular e a atualização periódica da
 * tela continuam valendo.
 */
@Slf4j
@Service
public class LugiaTempoRealServiceImpl implements LugiaTempoRealService {

    /** A tela reconecta sozinha quando o tempo acaba. */
    static final long TEMPO_CANAL_MS = 30L * 60 * 1000;
    /** Abas abertas por pessoa; a mais antiga fecha quando passa disso. */
    static final int MAX_CANAIS_POR_PESSOA = 5;

    private final AutorizacaoService autorizacao;
    private final NotificacaoService notificacoes;
    private final Map<Long, List<SseEmitter>> canais = new ConcurrentHashMap<>();

    public LugiaTempoRealServiceImpl(AutorizacaoService autorizacao, NotificacaoService notificacoes) {
        this.autorizacao = autorizacao;
        this.notificacoes = notificacoes;
    }

    @Override
    public SseEmitter inscrever() {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.LUGIA, Acao.LEITURA);
        Long id = u.getId();
        SseEmitter canal = novoCanal();
        List<SseEmitter> daPessoa = canais.computeIfAbsent(id, k -> new CopyOnWriteArrayList<>());
        daPessoa.add(canal);
        while (daPessoa.size() > MAX_CANAIS_POR_PESSOA) {
            SseEmitter antigo = daPessoa.remove(0);
            antigo.complete();
        }
        Runnable sair = () -> remover(id, canal);
        canal.onCompletion(sair);
        canal.onTimeout(sair);
        canal.onError(e -> sair.run());
        enviar(id, canal, SseEmitter.event().name("pronto").data(Collections.singletonMap("ok", true)));
        return canal;
    }

    @Override
    public void mensagemNova(Long idConversa, Long idDestino, String deQuem, String trecho, UsuarioAutenticado autor) {
        try {
            Map<String, Object> dados = new LinkedHashMap<>();
            dados.put("idConversa", idConversa);
            dados.put("idAutor", autor.getId());
            avisar(idDestino, dados);
            // As outras abas de quem escreveu também atualizam.
            if (!Objects.equals(idDestino, autor.getId())) avisar(autor.getId(), dados);
            if (idDestino != null && !Objects.equals(idDestino, autor.getId())) {
                notificacoes.lugiaMensagem(idDestino, idConversa, deQuem, trecho, autor);
            }
        } catch (RuntimeException e) {
            log.warn("Lugia: aviso em tempo real não enviado: {}", e.getMessage());
        }
    }

    /** Sinal de vida: sem ele, o proxy derruba a conexão parada e a tela só percebe na próxima mensagem. */
    @Scheduled(fixedDelay = 20_000L)
    public void manterVivos() {
        canais.forEach((id, lista) -> {
            for (SseEmitter canal : lista) enviar(id, canal, SseEmitter.event().comment("ok"));
        });
    }

    /** Quantos canais a pessoa tem abertos (para os testes e para o log). */
    int abertos(Long idUsuario) {
        List<SseEmitter> lista = canais.get(idUsuario);
        return lista == null ? 0 : lista.size();
    }

    SseEmitter novoCanal() {
        return new SseEmitter(TEMPO_CANAL_MS);
    }

    private void avisar(Long idUsuario, Map<String, Object> dados) {
        if (idUsuario == null) return;
        List<SseEmitter> lista = canais.get(idUsuario);
        if (lista == null) return;
        for (SseEmitter canal : lista) enviar(idUsuario, canal, SseEmitter.event().name("mensagem").data(dados));
    }

    private void enviar(Long idUsuario, SseEmitter canal, SseEmitter.SseEventBuilder evento) {
        try {
            canal.send(evento);
        } catch (IOException | IllegalStateException e) {
            // Aba fechada ou conexão caída: tira da lista; a tela reconecta sozinha se ainda estiver aberta.
            remover(idUsuario, canal);
            try {
                canal.completeWithError(e);
            } catch (RuntimeException jaFechado) {
                log.debug("Lugia: canal já fechado: {}", jaFechado.getMessage());
            }
        }
    }

    private void remover(Long idUsuario, SseEmitter canal) {
        canais.computeIfPresent(idUsuario, (k, lista) -> {
            lista.remove(canal);
            return lista.isEmpty() ? null : lista;
        });
    }
}
