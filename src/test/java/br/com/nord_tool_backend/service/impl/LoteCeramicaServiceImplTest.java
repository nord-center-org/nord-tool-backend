package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.LoteCeramicaDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.form.LoteCeramicaForm;
import br.com.nord_tool_backend.repository.LoteCeramicaRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.ContextoFaseService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collections;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LoteCeramicaServiceImplTest {

    private LoteCeramicaRepository repository;
    private AutorizacaoService autorizacao;
    private ContextoFaseService contexto;
    private LoteCeramicaServiceImpl service;
    private final UsuarioAutenticado u = new UsuarioAutenticado(3L, "e@obra.com", "ENGENHEIRO", Collections.singletonMap(Modulo.MAPEAMENTOS, Acao.ESCRITA), 0, Instant.now());

    @BeforeEach
    void preparar() {
        repository = mock(LoteCeramicaRepository.class);
        autorizacao = mock(AutorizacaoService.class);
        contexto = mock(ContextoFaseService.class);
        service = new LoteCeramicaServiceImpl(repository, autorizacao, contexto);
        when(autorizacao.exigir(any(), any())).thenReturn(u);
        when(contexto.obraEscolhida()).thenReturn(7L);
    }

    private static LoteCeramicaForm form() {
        LoteCeramicaForm f = new LoteCeramicaForm();
        f.setTorre("T1");
        f.setPavimento("3º");
        f.setFornecedor("Fornecedor");
        f.setLote("L-01");
        f.setQtdRecebida(new BigDecimal("100"));
        f.setQtdAplicada(new BigDecimal("40"));
        f.setStatus("Em aplicação");
        f.setDataFabricacao("2026-11-01");
        f.setDataRecebimento("2026-11-10");
        return f;
    }

    @Test
    void criaNaObraEscolhidaComOUsuario() {
        LoteCeramicaDto dto = new LoteCeramicaDto();
        dto.setId(9L);
        when(repository.inserir(eq(7L), any(), eq(3L))).thenReturn(9L);
        when(repository.buscar(9L, 7L)).thenReturn(Optional.of(dto));
        assertEquals(9L, service.criar(form()).getId());
        verify(autorizacao).exigir(Modulo.MAPEAMENTOS, Acao.ESCRITA);
    }

    @Test
    void recusaAplicadoMaiorQueRecebido() {
        LoteCeramicaForm f = form();
        f.setQtdAplicada(new BigDecimal("101"));
        assertThrows(EntradaInvalidaException.class, () -> service.criar(f));
        verify(repository, never()).inserir(anyLong(), any(), anyLong());
    }

    @Test
    void recusaStatusEDatasInvalidos() {
        LoteCeramicaForm f = form();
        f.setStatus("Qualquer");
        assertThrows(EntradaInvalidaException.class, () -> service.criar(f));
        LoteCeramicaForm g = form();
        g.setDataRecebimento("2026-10-01");
        assertThrows(EntradaInvalidaException.class, () -> service.criar(g));
        LoteCeramicaForm h = form();
        h.setDataFabricacao("2026-13-40");
        assertThrows(EntradaInvalidaException.class, () -> service.criar(h));
    }

    @Test
    void alterarOuExcluirLoteDeOutraObraDaNaoEncontrado() {
        when(repository.alterar(eq(5L), eq(7L), any(), eq(3L))).thenReturn(0);
        assertThrows(NaoEncontradoException.class, () -> service.alterar(5L, form()));
        when(repository.excluir(5L, 7L)).thenReturn(0);
        assertThrows(NaoEncontradoException.class, () -> service.excluir(5L));
    }
}
