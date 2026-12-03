package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.PendenciaCanteiroDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.repository.PendenciaCanteiroRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.ContextoFaseService;
import br.com.nord_tool_backend.storage.ArmazenamentoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PendenciaCanteiroServiceImplTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};
    private PendenciaCanteiroRepository repository;
    private AutorizacaoService autorizacao;
    private ContextoFaseService contexto;
    private ArmazenamentoService armazenamento;
    private PendenciaCanteiroServiceImpl service;
    private final UsuarioAutenticado u = new UsuarioAutenticado(1L, "a@obra.com", "ADMIN", Collections.singletonMap(Modulo.MAPEAMENTOS, Acao.ESCRITA), 0, Instant.now());

    @BeforeEach
    void preparar() {
        repository = mock(PendenciaCanteiroRepository.class);
        autorizacao = mock(AutorizacaoService.class);
        contexto = mock(ContextoFaseService.class);
        armazenamento = mock(ArmazenamentoService.class);
        service = new PendenciaCanteiroServiceImpl(repository, autorizacao, contexto, armazenamento);
        when(autorizacao.exigir(any(), any())).thenReturn(u);
        when(contexto.obraEscolhida()).thenReturn(7L);
    }

    private PendenciaCanteiroDto pendencia(String corrigida) {
        PendenciaCanteiroDto p = new PendenciaCanteiroDto();
        p.setId(5L);
        p.setNmLocal("Torre A");
        p.setDtCorrigida(corrigida);
        return p;
    }

    @Test
    void criaComFotoERegistroDeAbertura() {
        when(armazenamento.salvar("p.png", "image/png", PNG)).thenReturn(9L);
        when(repository.inserir(eq(7L), eq("Torre A"), eq("Entulho na escada"), any(), eq(1L))).thenReturn(5L);
        when(repository.listar(eq(7L), eq(5L), eq(true), any())).thenReturn(List.of(pendencia(null)));
        assertEquals(5L, service.criar(" Torre A ", "Entulho na escada", "p.png", PNG).getId());
        verify(repository).inserirRegistro(eq(5L), eq("ABERTA"), eq(9L), isNull(), any(), eq(1L));
        verify(autorizacao).exigir(Modulo.MAPEAMENTOS, Acao.ESCRITA);
    }

    @Test
    void criarExigeLocalDescricaoEFoto() {
        assertThrows(EntradaInvalidaException.class, () -> service.criar(" ", "x", "p.png", PNG));
        assertThrows(EntradaInvalidaException.class, () -> service.criar("A", "", "p.png", PNG));
        assertThrows(EntradaInvalidaException.class, () -> service.criar("A", "x", "p.png", null));
        assertThrows(EntradaInvalidaException.class, () -> service.criar("A", "x", "p.txt", "oi".getBytes()));
        verify(repository, never()).inserir(anyLong(), anyString(), anyString(), any(), anyLong());
    }

    @Test
    void naoCorrigidaRegistraSemFotoEContinuaAberta() {
        when(repository.listar(eq(7L), eq(5L), eq(true), any())).thenReturn(List.of(pendencia(null)));
        service.revisar(5L, "nao_corrigida", " sem material ", null, null);
        verify(repository).inserirRegistro(eq(5L), eq("NAO_CORRIGIDA"), isNull(), eq("sem material"), any(), eq(1L));
        verify(repository, never()).marcarCorrigida(anyLong(), anyLong(), any());
    }

    @Test
    void corrigidaExigeFotoEFechaAPendencia() {
        when(repository.listar(eq(7L), eq(5L), eq(true), any())).thenReturn(List.of(pendencia(null)));
        assertThrows(EntradaInvalidaException.class, () -> service.revisar(5L, "CORRIGIDA", null, null, null));
        when(armazenamento.salvar("d.png", "image/png", PNG)).thenReturn(11L);
        service.revisar(5L, "CORRIGIDA", null, "d.png", PNG);
        verify(repository).inserirRegistro(eq(5L), eq("CORRIGIDA"), eq(11L), isNull(), any(), eq(1L));
        verify(repository).marcarCorrigida(eq(5L), eq(7L), any());
    }

    @Test
    void naoRevisaPendenciaJaCorrigidaNemSituacaoInvalida() {
        when(repository.listar(eq(7L), eq(5L), eq(true), any())).thenReturn(List.of(pendencia("2026-12-01")));
        assertThrows(EntradaInvalidaException.class, () -> service.revisar(5L, "NAO_CORRIGIDA", null, null, null));
        assertThrows(EntradaInvalidaException.class, () -> service.revisar(5L, "ABERTA", null, null, null));
    }

    @Test
    void excluirApagaAsFotosEDaOutraObraDa404() {
        when(repository.arquivos(5L, 7L)).thenReturn(List.of(9L, 11L));
        when(repository.excluir(5L, 7L)).thenReturn(1);
        service.excluir(5L);
        verify(armazenamento).apagar(9L);
        verify(armazenamento).apagar(11L);
        when(repository.excluir(6L, 7L)).thenReturn(0);
        assertThrows(NaoEncontradoException.class, () -> service.excluir(6L));
        when(repository.listar(eq(7L), eq(8L), anyBoolean(), any())).thenReturn(List.of());
        assertThrows(NaoEncontradoException.class, () -> service.revisar(8L, "NAO_CORRIGIDA", null, null, null));
    }
}
