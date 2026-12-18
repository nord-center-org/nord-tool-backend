package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.EscadinhaTorre;
import br.com.nord_tool_backend.dto.PendenciaApartamentoDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.repository.EscadinhaRepository;
import br.com.nord_tool_backend.repository.PendenciaApartamentoRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.ContextoFaseService;
import br.com.nord_tool_backend.storage.ArmazenamentoService;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PendenciaApartamentoServiceImplTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};
    private static final String CHAVE = "p3|A|c1a2";
    private PendenciaApartamentoRepository repository;
    private EscadinhaRepository escadinha;
    private ArmazenamentoService armazenamento;
    private AutorizacaoService autorizacao;
    private PendenciaApartamentoServiceImpl service;
    private final UsuarioAutenticado u = new UsuarioAutenticado(4L, "a@obra.com", "ADMIN", Collections.singletonMap(Modulo.MAPEAMENTOS, Acao.ESCRITA), 0, Instant.now());

    @BeforeEach
    void preparar() {
        repository = mock(PendenciaApartamentoRepository.class);
        escadinha = mock(EscadinhaRepository.class);
        armazenamento = mock(ArmazenamentoService.class);
        autorizacao = mock(AutorizacaoService.class);
        ContextoFaseService contexto = mock(ContextoFaseService.class);
        // 03/12/2026 01:00 UTC = 02/12 22:00 em São Paulo.
        Clock relogio = Clock.fixed(Instant.parse("2026-12-03T01:00:00Z"), ZoneOffset.UTC);
        service = new PendenciaApartamentoServiceImpl(repository, escadinha, autorizacao, contexto, armazenamento, new JsonMapper(), relogio);
        when(autorizacao.exigir(any(), any())).thenReturn(u);
        when(contexto.obraEscolhida()).thenReturn(7L);
        when(repository.apartamentoDaObra(10L, 7L)).thenReturn(true);
        when(escadinha.buscarTorre(7L, 2L)).thenReturn(Optional.of(new EscadinhaTorre()));
        when(escadinha.gravarCelula(eq(7L), eq(2L), anyString(), anyString(), eq(4L))).thenReturn(1);
        PendenciaApartamentoDto d = new PendenciaApartamentoDto();
        d.setId(99L);
        when(repository.registros(7L, null, 99L)).thenReturn(List.of(d));
    }

    @Test
    void concluidaViraExecutadoComADataDeSaoPaulo() {
        when(armazenamento.salvar("f.png", "image/png", PNG)).thenReturn(5L);
        when(repository.inserir(7L, 10L, 2L, CHAVE, "Alvenaria", "CONCLUIDA", null, 5L, 4L, java.time.LocalDateTime.parse("2026-12-02T22:00"))).thenReturn(99L);
        assertEquals(99L, service.marcar(10L, 2L, CHAVE, " Alvenaria ", "concluida", " ", "f.png", PNG).getId());
        verify(escadinha).gravarCelula(7L, 2L, CHAVE, "{\"s\":\"E\",\"d\":\"2026-12-02\",\"u\":4,\"h\":\"2026-12-02T22:00\"}", 4L);
        verify(autorizacao).exigir(Modulo.MAPEAMENTOS, Acao.ESCRITA);
    }

    @Test
    void pendenciaViraEmExecucaoEExigeDescricao() {
        assertThrows(EntradaInvalidaException.class, () -> service.marcar(10L, 2L, CHAVE, "Alvenaria", "PENDENCIA", "", null, null));
        when(repository.inserir(7L, 10L, 2L, CHAVE, "Alvenaria", "PENDENCIA", "Bloco quebrado", null, 4L, java.time.LocalDateTime.parse("2026-12-02T22:00"))).thenReturn(99L);
        service.marcar(10L, 2L, CHAVE, "Alvenaria", "PENDENCIA", "Bloco quebrado", null, null);
        verify(escadinha).gravarCelula(eq(7L), eq(2L), eq(CHAVE), org.mockito.ArgumentMatchers.startsWith("{\"s\":\"X\""), eq(4L));
    }

    @Test
    void recusaApartamentoTorreOuCelulaDeOutraObra() {
        assertThrows(NaoEncontradoException.class, () -> service.marcar(11L, 2L, CHAVE, "A", "CONCLUIDA", null, null, null));
        assertThrows(NaoEncontradoException.class, () -> service.marcar(10L, 3L, CHAVE, "A", "CONCLUIDA", null, null, null));
        assertThrows(EntradaInvalidaException.class, () -> service.marcar(10L, 2L, "x|C|y", "A", "CONCLUIDA", null, null, null));
        assertThrows(EntradaInvalidaException.class, () -> service.marcar(10L, 2L, CHAVE, "A", "ABERTA", null, null, null));
        assertThrows(NaoEncontradoException.class, () -> service.registros(11L));
        verify(escadinha, never()).gravarCelula(anyLong(), anyLong(), anyString(), anyString(), anyLong());
        verify(repository, never()).inserir(anyLong(), anyLong(), anyLong(), anyString(), anyString(), anyString(), isNull(), isNull(), anyLong(), any());
    }
}
