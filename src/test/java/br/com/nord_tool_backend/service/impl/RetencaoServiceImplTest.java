package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.repository.RetencaoRepository;
import br.com.nord_tool_backend.repository.RetencaoRepository.Grupo;
import br.com.nord_tool_backend.service.RetencaoService.Resumo;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.mock.env.MockEnvironment;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RetencaoServiceImplTest {

    private static final Clock RELOGIO = Clock.fixed(Instant.parse("2026-12-19T06:47:00Z"), ZoneId.of("America/Sao_Paulo"));
    private static final LocalDateTime AGORA = LocalDateTime.now(RELOGIO);

    private RetencaoRepository repository;
    private MockEnvironment ambiente;
    private ListAppender<ILoggingEvent> logs;
    private final Logger logger = (Logger) LoggerFactory.getLogger(RetencaoServiceImpl.class);

    @BeforeEach
    void setUp() {
        repository = mock(RetencaoRepository.class);
        ambiente = new MockEnvironment();
        logs = new ListAppender<>();
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(logs);
    }

    private List<String> resumosNoLog() {
        return logs.list.stream().map(ILoggingEvent::getFormattedMessage).filter(m -> m.startsWith("retencao_resumo")).toList();
    }

    private RetencaoServiceImpl servico(boolean habilitada) {
        return new RetencaoServiceImpl(repository, new ObjectMapper(), RELOGIO, ambiente, habilitada);
    }

    @Test
    void desligadoSoContaEApagaNada() {
        when(repository.contar(eq(Grupo.LUGIA_CONVERSA), any())).thenReturn(4);
        when(repository.contar(eq(Grupo.EMAIL_ENVIO), any())).thenReturn(2);

        Resumo resumo = servico(false).executar();

        assertEquals("SIMULACAO", resumo.modo());
        assertEquals("OK", resumo.situacao());
        assertEquals(6, resumo.total());
        assertEquals(4, resumo.grupos().get("LUGIA_CONVERSA"));
        assertEquals(Grupo.values().length, resumo.grupos().size());
        verify(repository, never()).apagar(any(), any());
        verify(repository).contar(Grupo.LUGIA_CONVERSA, AGORA.minusDays(365));
        verify(repository).contar(Grupo.ACESSO_AUDITORIA, AGORA.minusDays(730));
        verify(repository).contar(Grupo.EMAIL_CONFIRMACAO, AGORA.minusDays(7));
        ArgumentCaptor<String> texto = ArgumentCaptor.forClass(String.class);
        verify(repository).registrar(eq(AGORA), eq(AGORA), eq("OK"), eq(6), texto.capture());
        assertTrue(texto.getValue().contains("\"modo\":\"SIMULACAO\""));
        assertTrue(texto.getValue().contains("\"LUGIA_CONVERSA\":4"));
    }

    @Test
    void ligadoApagaCadaGrupoPeloPrazo() {
        when(repository.apagar(eq(Grupo.SENHA_REDEFINICAO), any())).thenReturn(3);

        Resumo resumo = servico(true).executar();

        assertEquals("EXPURGO", resumo.modo());
        assertEquals(3, resumo.total());
        verify(repository, never()).contar(any(), any());
        verify(repository).apagar(Grupo.SENHA_REDEFINICAO, AGORA.minusDays(7));
        verify(repository).apagar(Grupo.APARELHO_REVOGADO, AGORA.minusDays(30));
        verify(repository).apagar(Grupo.EMAIL_ENVIO, AGORA.minusDays(90));
        verify(repository).apagar(Grupo.COMPARTILHAMENTO_HISTORICO, AGORA.minusDays(730));
        verify(repository).apagar(Grupo.RESUMO_RETENCAO, AGORA.minusDays(365));
    }

    @Test
    void grupoQueFalhaNaoImpedeOsOutros() {
        when(repository.apagar(eq(Grupo.EMAIL_CONFIRMACAO), any())).thenThrow(new IllegalStateException("banco fora"));
        when(repository.apagar(eq(Grupo.ACESSO_AUDITORIA), any())).thenReturn(5);

        Resumo resumo = servico(true).executar();

        assertEquals("PARCIAL", resumo.situacao());
        assertEquals(-1, resumo.grupos().get("EMAIL_CONFIRMACAO"));
        assertEquals(5, resumo.total());
        verify(repository).apagar(Grupo.RESUMO_RETENCAO, AGORA.minusDays(365));
        verify(repository).registrar(any(), any(), eq("PARCIAL"), eq(5), anyString());
    }

    @Test
    void prazoConfiguradoValeEValorPerigosoUsaOPadrao() {
        ambiente.setProperty("nord-tool.retencao.dias.lugia-conversa", " 30 ");
        ambiente.setProperty("nord-tool.retencao.dias.acesso-auditoria", "0");
        ambiente.setProperty("nord-tool.retencao.dias.email-envio", "noventa");
        ambiente.setProperty("nord-tool.retencao.dias.aparelho-revogado", " ");

        servico(true).executar();

        verify(repository).apagar(Grupo.LUGIA_CONVERSA, AGORA.minusDays(30));
        verify(repository).apagar(Grupo.ACESSO_AUDITORIA, AGORA.minusDays(730));
        verify(repository).apagar(Grupo.EMAIL_ENVIO, AGORA.minusDays(90));
        verify(repository).apagar(Grupo.APARELHO_REVOGADO, AGORA.minusDays(30));
    }

    @Test
    void falhaAoGravarOResumoViraParcialENaoAnunciaSucesso() {
        doThrow(new IllegalStateException("dado-pessoal@example.test")).when(repository)
                .registrar(any(), any(), anyString(), anyInt(), anyString());

        Resumo resumo = servico(true).executar();

        assertEquals("PARCIAL", resumo.situacao());
        assertFalse(resumo.registrado());
        List<String> resumos = resumosNoLog();
        assertEquals(1, resumos.size());
        assertTrue(resumos.get(0).contains("situacao=PARCIAL registrado=false modo=EXPURGO"));
        assertTrue(logs.list.stream().noneMatch(e -> e.getFormattedMessage().contains("dado-pessoal@example.test")));
    }

    @Test
    void sucessoSoEAnunciadoDepoisDeGravar() {
        doAnswer(invocacao -> {
            assertTrue(resumosNoLog().isEmpty(), "anunciou antes de gravar");
            return null;
        }).when(repository).registrar(any(), any(), anyString(), anyInt(), anyString());

        Resumo resumo = servico(true).executar();

        assertEquals("OK", resumo.situacao());
        assertTrue(resumo.registrado());
        assertTrue(resumosNoLog().get(0).contains("situacao=OK registrado=true modo=EXPURGO"));
    }

    @Test
    void grupoQueFalhaNaoVazaAMensagemNoLog() {
        when(repository.contar(eq(Grupo.LUGIA_CONVERSA), any())).thenThrow(new IllegalStateException("dado-pessoal@example.test"));
        ambiente.setProperty("nord-tool.retencao.dias.email-envio", "dado-pessoal@example.test");

        servico(false).executar();

        assertTrue(logs.list.stream().noneMatch(e -> e.getFormattedMessage().contains("dado-pessoal@example.test")));
        assertTrue(resumosNoLog().get(0).contains("situacao=PARCIAL registrado=true modo=SIMULACAO"));
    }
}
