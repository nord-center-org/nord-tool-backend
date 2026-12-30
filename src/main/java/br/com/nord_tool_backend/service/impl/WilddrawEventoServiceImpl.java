package br.com.nord_tool_backend.service.impl;

import org.springframework.transaction.annotation.Transactional;

import br.com.nord_tool_backend.dto.WilddrawEventoDto.*;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.repository.WilddrawEventoRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.WilddrawEventoService;
import tools.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class WilddrawEventoServiceImpl implements WilddrawEventoService {
    private static final String[] NOMES = {"Coroa do Guardião", "Arco do Juramento", "Amuleto do Bastião",
        "Broche da Vigília", "Insígnia da Trilha"};
    private static final String[] RARIDADES = {"lendaria", "epica", "rara", "incomum", "comum"};
    private final AutorizacaoService autorizacao;
    private final WilddrawEventoRepository dados;
    private final WilddrawReplayClient replay;
    private final TransactionTemplate transacao;
    private final Clock relogio;

    @Autowired
    WilddrawEventoServiceImpl(AutorizacaoService autorizacao, WilddrawEventoRepository dados,
                              WilddrawReplayClient replay, TransactionTemplate transacao) {
        this(autorizacao, dados, replay, transacao, Clock.systemUTC());
    }

    WilddrawEventoServiceImpl(AutorizacaoService autorizacao, WilddrawEventoRepository dados,
                              WilddrawReplayClient replay, TransactionTemplate transacao, Clock relogio) {
        this.autorizacao = autorizacao;
        this.dados = dados;
        this.replay = replay;
        this.transacao = transacao;
        this.relogio = relogio;
    }

    @Override
    @Transactional(readOnly = true)
    public Visao consultar(String idEdicao) {
        long usuario = autorizacao.exigir(Modulo.GAMES, Acao.LEITURA).getId();
        var edicao = WilddrawCalendario.obter(idEdicao);
        var agora = relogio.instant();
        var classificados = dados.ranking(idEdicao, 100);
        List<Classificado> ranking = new ArrayList<>();
        for (var c : classificados) {
            ranking.add(new Classificado(ranking.size() + 1, c.getNome(), c.getPontos()));
        }
        return new Visao(idEdicao, edicao.getNome(), edicao.ativa(agora),
                dados.iniciouHoje(idEdicao, usuario, dia(agora)), ranking,
                premios(idEdicao, edicao.getPremios()), dados.meusPremios(usuario));
    }

    @Override
    public Tentativa iniciar(String idEdicao) {
        long usuario = autorizacao.exigir(Modulo.GAMES, Acao.ESCRITA).getId();
        var e = WilddrawCalendario.obter(idEdicao);
        exigirAtiva(e, relogio.instant());
        replay.exigirScript();
        return transacao.execute(status -> {
            dados.registrarEdicao(idEdicao, e.getFim(), e.getPremios());
            var fechamento = dados.bloquearEdicao(idEdicao).orElseThrow();
            Instant agora = relogio.instant();
            exigirAtiva(e, agora);
            if (fechamento.isPremiado() || !agora.isBefore(fechamento.getFim())) {
                throw encerrada();
            }
            UUID id = UUID.randomUUID();
            if (!dados.iniciar(idEdicao, usuario, dia(agora), id, agora)) {
                throw new ConflitoException("WILDDRAW_TENTATIVA_DIARIA", "Você já jogou esta edição hoje");
            }
            return new Tentativa(id, e.getModo(), e.getBioma(), e.getSemente(), e.getLimite());
        });
    }

    @Override
    public Resultado finalizar(UUID id, JsonNode quadros) {
        long usuario = autorizacao.exigir(Modulo.GAMES, Acao.ESCRITA).getId();
        var tentativa = tentativa(id, usuario);
        if (tentativa.getPontos() != null) {
            return new Resultado(tentativa.getPontos());
        }
        var e = WilddrawCalendario.obter(tentativa.getEdicao());
        Instant agora = relogio.instant();
        exigirAtiva(e, agora);
        int ticks = WilddrawReplayClient.validarQuadros(quadros);
        long decorrido = Duration.between(tentativa.getInicio(), agora).toMillis();
        if (decorrido > Duration.ofHours(2).toMillis()) {
            throw new ConflitoException("WILDDRAW_TENTATIVA_EXPIRADA", "A partida expirou");
        }
        if (decorrido + 3_000 < ticks * 1_000L / 60) {
            throw new EntradaInvalidaException("WILDDRAW_REPLAY_INVALIDO", "Replay mais longo que o tempo da partida");
        }
        int verificado = replay.validar(e, quadros);
        return transacao.execute(status -> {
            var fechamento = dados.bloquearEdicao(e.getId()).orElseThrow();
            var atual = tentativa(id, usuario);
            if (atual.getPontos() != null) {
                return new Resultado(atual.getPontos());
            }
            Instant fim = relogio.instant();
            if (fechamento.isPremiado() || !fim.isBefore(fechamento.getFim())) {
                throw encerrada();
            }
            if (!dados.concluir(id, usuario, verificado, fim)) {
                throw new ConflitoException("WILDDRAW_FINALIZACAO_CONFLITO", "Não foi possível finalizar esta partida");
            }
            return new Resultado(verificado);
        });
    }

    void fecharPendentes() {
        for (String id : dados.pendentes(relogio.instant())) {
            transacao.executeWithoutResult(status -> fechar(id));
        }
    }

    private void fechar(String id) {
        var registro = dados.bloquearEdicao(id);
        Instant agora = relogio.instant();
        if (registro.isEmpty() || registro.get().isPremiado() || agora.isBefore(registro.get().getFim())) {
            return;
        }
        var premios = premios(id, registro.get().getPremios());
        var ganhadores = dados.ranking(id, premios.size());
        for (int i = 0; i < ganhadores.size(); i++) {
            dados.premiar(id, ganhadores.get(i).getUsuario(), premios.get(i));
        }
        dados.registrarPremiacao(id, agora);
    }

    private br.com.nord_tool_backend.repository.WilddrawEventoRepository.Registro tentativa(UUID id, long usuario) {
        return dados.tentativa(id, usuario).orElseThrow(
                () -> new NaoEncontradoException("Tentativa não encontrada"));
    }

    private static List<Premio> premios(String id, int total) {
        List<Premio> premios = new ArrayList<>();
        for (int i = 0; i < total; i++) {
            premios.add(new Premio(i + 1, id + "-reliquia-" + (i + 1), NOMES[i], RARIDADES[i]));
        }
        return premios;
    }

    private static void exigirAtiva(WilddrawCalendario.Edicao edicao, Instant instante) {
        if (!edicao.ativa(instante)) { throw encerrada(); }
    }

    private static ConflitoException encerrada() {
        return new ConflitoException("WILDDRAW_EVENTO_INDISPONIVEL", "Esta edição não está aberta");
    }

    private static LocalDate dia(Instant instante) {
        return instante.atZone(WilddrawCalendario.BRASILIA).toLocalDate();
    }
}
