package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.repository.EmailFilaRepository;
import br.com.nord_tool_backend.repository.EmailFilaRepository.Envio;
import br.com.nord_tool_backend.service.CifraParametrosService;
import br.com.nord_tool_backend.service.ProvedorEmailService;
import br.com.nord_tool_backend.service.ProvedorEmailService.ResultadoEnvio;
import br.com.nord_tool_backend.service.ProvedorEmailService.Situacao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmailFilaServiceImplTest {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 18, 15, 0);
    private EmailFilaRepository fila;
    private ProvedorEmailService provedor;
    private EmailFilaServiceImpl service;

    @BeforeEach
    void setUp() {
        fila = mock(EmailFilaRepository.class);
        provedor = mock(ProvedorEmailService.class);
        CifraParametrosService cifra = mock(CifraParametrosService.class);
        when(cifra.decifrar("c")).thenReturn("Assunto\u0000Texto");
        when(cifra.decifrar("ruim")).thenReturn(null);
        when(cifra.decifrar("json")).thenReturn("{\"nome\":\"Ana\"}");
        when(cifra.decifrar("json-errado")).thenReturn("{\"outro\":\"x\"}");
        when(cifra.decifrar("nao-json")).thenReturn("texto solto");
        service = new EmailFilaServiceImpl(fila, provedor, cifra, new ModeloEmailServiceImpl("https://app.nord"),
                JsonMapper.builder().build(), Clock.fixed(Instant.parse("2026-12-18T15:00:00Z"), ZoneOffset.UTC));
    }

    private void lote(Envio... envios) {
        when(fila.reservar(AGORA, AGORA.plusMinutes(10), 20)).thenReturn(List.of(envios));
    }

    @Test
    void filaVaziaNaoFazNada() {
        lote();
        assertEquals(0, service.processar());
        verify(provedor, never()).enviar(anyString(), anyString(), anyString(), any());
    }

    @Test
    void enviaEApagaOConteudo() {
        lote(new Envio(1L, "a@b.com", "NOVA_SENHA", "c", 1));
        when(provedor.enviar("a@b.com", "Assunto", "Texto", null)).thenReturn(ResultadoEnvio.ENVIADO);
        assertEquals(1, service.processar());
        verify(fila).marcarEnviado(1L, AGORA);
    }

    @Test
    void falhaTemporariaReagendaComEsperaCrescenteEEntregaNaQuarta() {
        ResultadoEnvio fora = new ResultadoEnvio(Situacao.FALHA_TEMPORARIA, "MailSendException");
        when(provedor.enviar("a@b.com", "Assunto", "Texto", null)).thenReturn(fora, fora, fora, ResultadoEnvio.ENVIADO);
        int[] espera = {1, 5, 15};
        for (int tentativa = 1; tentativa <= 3; tentativa++) {
            lote(new Envio(1L, "a@b.com", "NOVA_SENHA", "c", tentativa));
            assertEquals(0, service.processar());
            verify(fila).reagendar(1L, AGORA.plusMinutes(espera[tentativa - 1]), "MailSendException");
        }
        lote(new Envio(1L, "a@b.com", "NOVA_SENHA", "c", 4));
        assertEquals(1, service.processar());
        verify(fila).marcarEnviado(1L, AGORA);
        verify(fila, never()).marcarFalhou(any(), any(), any());
    }

    @Test
    void desisteNaQuintaFalhaTemporaria() {
        lote(new Envio(1L, "a@b.com", "NOVA_SENHA", "c", 5));
        when(provedor.enviar("a@b.com", "Assunto", "Texto", null)).thenReturn(new ResultadoEnvio(Situacao.FALHA_TEMPORARIA, "Timeout"));
        service.processar();
        verify(fila).marcarFalhou(1L, AGORA, "Timeout");
        verify(fila, never()).reagendar(any(), any(), any());
    }

    @Test
    void falhaDefinitivaENaoConfiguradoParamNaHora() {
        lote(new Envio(1L, "x", "M", "c", 1), new Envio(2L, "y@b.com", "M", "c", 1));
        when(provedor.enviar("x", "Assunto", "Texto", null)).thenReturn(new ResultadoEnvio(Situacao.FALHA_DEFINITIVA, "MailParseException"));
        when(provedor.enviar("y@b.com", "Assunto", "Texto", null)).thenReturn(new ResultadoEnvio(Situacao.NAO_CONFIGURADO, null));
        assertEquals(0, service.processar());
        verify(fila).marcarFalhou(1L, AGORA, "MailParseException");
        verify(fila).marcarFalhou(2L, AGORA, "NAO_CONFIGURADO");
    }

    @Test
    void conteudoIlegivelEDescartadoSemEnviar() {
        lote(new Envio(1L, "a@b.com", "M", "ruim", 1));
        service.processar();
        verify(fila).marcarFalhou(1L, AGORA, "ConteudoIlegivel");
        verify(provedor, never()).enviar(anyString(), anyString(), anyString(), any());
    }

    @Test
    void erroNumEnvioNaoParaOsOutrosNemOJob() {
        lote(new Envio(1L, "a@b.com", "M", "c", 1), new Envio(2L, "b@b.com", "M", "c", 1));
        when(provedor.enviar("a@b.com", "Assunto", "Texto", null)).thenThrow(new IllegalStateException("x"));
        when(provedor.enviar("b@b.com", "Assunto", "Texto", null)).thenReturn(ResultadoEnvio.ENVIADO);
        assertEquals(1, service.processar());
        verify(fila).marcarEnviado(2L, AGORA);
    }

    @Test
    void bancoForaNaReservaNaoDerrubaOJob() {
        when(fila.reservar(any(), any(), org.mockito.ArgumentMatchers.anyInt())).thenThrow(new IllegalStateException("db"));
        assertEquals(0, service.processar());
    }

    @Test
    void modeloRenderizaNaHoraDoEnvioEmHtmlETexto() {
        lote(new Envio(1L, "a@b.com", "CADASTRO_APROVADO", "json", 1));
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> texto = ArgumentCaptor.forClass(String.class);
        when(provedor.enviar(eq("a@b.com"), eq("NordTool — cadastro aprovado"), texto.capture(), html.capture()))
                .thenReturn(ResultadoEnvio.ENVIADO);
        assertEquals(1, service.processar());
        assertTrue(html.getValue().contains("cid:logo") && html.getValue().contains("Ana"));
        assertTrue(texto.getValue().contains("Ana") && texto.getValue().contains("https://app.nord"));
    }

    @Test
    void modeloDesconhecidoOuParametrosErradosSaoDescartados() {
        lote(new Envio(1L, "a@b.com", "NAO_EXISTE", "json", 1), new Envio(2L, "a@b.com", "CADASTRO_APROVADO", "json-errado", 1),
                new Envio(3L, "a@b.com", "CADASTRO_APROVADO", "nao-json", 1));
        service.processar();
        verify(fila).marcarFalhou(1L, AGORA, "ConteudoIlegivel");
        verify(fila).marcarFalhou(2L, AGORA, "ConteudoIlegivel");
        verify(fila).marcarFalhou(3L, AGORA, "ConteudoIlegivel");
        verify(provedor, never()).enviar(anyString(), anyString(), anyString(), any());
    }
}
