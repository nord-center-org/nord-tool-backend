package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.NotificacaoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LugiaTempoRealServiceImplTest {

    /** Canal que guarda o que foi enviado (ou falha no envio, quando pedido). */
    static class CanalDeTeste extends SseEmitter {
        final List<String> enviados = new ArrayList<>();
        boolean falhar;
        boolean fechado;
        Throwable erro;
        Runnable aoFechar;

        CanalDeTeste() {
            super(1000L);
        }

        @Override
        public void send(SseEventBuilder evento) throws IOException {
            if (falhar) throw new IOException("aba fechada");
            enviados.add(evento.build().stream().map(d -> String.valueOf(d.getData())).collect(Collectors.joining()));
        }

        @Override
        public synchronized void complete() {
            fechado = true;
            if (aoFechar != null) aoFechar.run();
        }

        @Override
        public synchronized void completeWithError(Throwable ex) {
            erro = ex;
            throw new IllegalStateException("já fechado");
        }

        @Override
        public synchronized void onCompletion(Runnable callback) {
            aoFechar = callback;
        }

        boolean recebeu(String nomeEvento) {
            return enviados.stream().anyMatch(e -> e.contains("event:" + nomeEvento));
        }
    }

    private AutorizacaoService autorizacao;
    private NotificacaoService notificacoes;
    private final List<CanalDeTeste> criados = new ArrayList<>();
    private LugiaTempoRealServiceImpl servico;

    private static UsuarioAutenticado usuario(long id) {
        return new UsuarioAutenticado(id, id + "@obra.com", "USUARIO", Collections.singletonMap(Modulo.LUGIA, Acao.LEITURA), 0, Instant.now());
    }

    @BeforeEach
    void preparar() {
        autorizacao = mock(AutorizacaoService.class);
        notificacoes = mock(NotificacaoService.class);
        servico = new LugiaTempoRealServiceImpl(autorizacao, notificacoes) {
            @Override
            SseEmitter novoCanal() {
                CanalDeTeste c = new CanalDeTeste();
                criados.add(c);
                return c;
            }
        };
    }

    private CanalDeTeste entrar(long id) {
        when(autorizacao.exigir(Modulo.LUGIA, Acao.LEITURA)).thenReturn(usuario(id));
        return (CanalDeTeste) servico.inscrever();
    }

    @Test
    void inscreverExigeLeituraDaLugiaEAvisaQueEstaPronto() {
        CanalDeTeste canal = entrar(9L);
        verify(autorizacao).exigir(Modulo.LUGIA, Acao.LEITURA);
        assertTrue(canal.recebeu("pronto"));
        assertEquals(1, servico.abertos(9L));
        assertSame(criados.get(0), canal);
    }

    @Test
    void mensagemChegaNaHoraParaQuemRecebeENasOutrasAbasDeQuemEscreveu() {
        CanalDeTeste doNicolas = entrar(9L);
        CanalDeTeste doRodolfo = entrar(3L);
        CanalDeTeste deOutro = entrar(5L);

        servico.mensagemNova(40L, 9L, "Rodolfo", "Bom dia", usuario(3L));

        assertTrue(doNicolas.recebeu("mensagem"));
        assertTrue(doNicolas.enviados.stream().anyMatch(e -> e.contains("\"idConversa\":40") || e.contains("idConversa=40")));
        assertTrue(doRodolfo.recebeu("mensagem"));
        assertTrue(!deOutro.recebeu("mensagem"));
        verify(notificacoes).lugiaMensagem(eq(9L), eq(40L), eq("Rodolfo"), eq("Bom dia"), usuarioComId(3L));
    }

    private static UsuarioAutenticado usuarioComId(long id) {
        return org.mockito.ArgumentMatchers.argThat(u -> u != null && u.getId() == id);
    }

    @Test
    void mensagemParaSiMesmoNaoGeraNotificacao() {
        CanalDeTeste canal = entrar(9L);
        servico.mensagemNova(40L, 9L, null, "nota", usuario(9L));
        assertEquals(1, canal.enviados.stream().filter(e -> e.contains("event:mensagem")).count());
        verify(notificacoes, never()).lugiaMensagem(anyLong(), anyLong(), any(), any(), any());
    }

    @Test
    void semDestinoSoAtualizaQuemEscreveu() {
        CanalDeTeste canal = entrar(9L);
        servico.mensagemNova(40L, null, null, "x", usuario(9L));
        assertTrue(canal.recebeu("mensagem"));
        verify(notificacoes, never()).lugiaMensagem(anyLong(), anyLong(), any(), any(), any());
    }

    @Test
    void quemNaoEstaConectadoRecebeSoANotificacao() {
        servico.mensagemNova(40L, 9L, null, "oi", usuario(3L));
        verify(notificacoes).lugiaMensagem(eq(9L), eq(40L), isNull(), eq("oi"), usuarioComId(3L));
    }

    @Test
    void falhaNaNotificacaoNaoChegaEmQuemEscreveu() {
        doThrow(new IllegalStateException("push fora")).when(notificacoes)
                .lugiaMensagem(anyLong(), anyLong(), any(), anyString(), any());
        servico.mensagemNova(40L, 9L, null, "oi", usuario(3L));
        verify(notificacoes).lugiaMensagem(anyLong(), anyLong(), any(), anyString(), any());
    }

    @Test
    void passandoDoLimiteDeAbasAMaisAntigaFecha() {
        CanalDeTeste primeira = entrar(9L);
        for (int i = 1; i < LugiaTempoRealServiceImpl.MAX_CANAIS_POR_PESSOA; i++) entrar(9L);
        assertEquals(LugiaTempoRealServiceImpl.MAX_CANAIS_POR_PESSOA, servico.abertos(9L));
        entrar(9L);
        assertTrue(primeira.fechado);
        assertEquals(LugiaTempoRealServiceImpl.MAX_CANAIS_POR_PESSOA, servico.abertos(9L));
    }

    @Test
    void canalFechadoSaiDaLista() {
        CanalDeTeste canal = entrar(9L);
        canal.complete();
        assertEquals(0, servico.abertos(9L));
    }

    @Test
    void canalQueFalhaNoEnvioSaiDaListaSemDerrubarOsOutros() {
        CanalDeTeste quebrado = entrar(9L);
        CanalDeTeste bom = entrar(9L);
        quebrado.falhar = true;

        servico.manterVivos();

        assertEquals(1, servico.abertos(9L));
        assertTrue(quebrado.erro instanceof IOException);
        assertTrue(bom.enviados.size() >= 2);
        servico.mensagemNova(40L, 9L, null, "oi", usuario(3L));
        assertTrue(bom.recebeu("mensagem"));
    }

    @Test
    void manterVivosMandaSinalParaTodos() {
        CanalDeTeste a = entrar(9L);
        CanalDeTeste b = entrar(3L);
        servico.manterVivos();
        assertTrue(a.enviados.stream().anyMatch(e -> e.contains(":ok")));
        assertTrue(b.enviados.stream().anyMatch(e -> e.contains(":ok")));
        assertEquals(0, servico.abertos(77L));
    }

    @Test
    void canalDeVerdadeTemTempoDeVida() {
        SseEmitter real = new LugiaTempoRealServiceImpl(autorizacao, notificacoes).novoCanal();
        assertEquals(LugiaTempoRealServiceImpl.TEMPO_CANAL_MS, real.getTimeout());
    }
}
