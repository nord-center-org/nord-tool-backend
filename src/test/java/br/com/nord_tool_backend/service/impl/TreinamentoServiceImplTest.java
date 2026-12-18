package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.TreinamentoDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.form.TreinamentoImportacaoForm;
import br.com.nord_tool_backend.form.TreinamentoModeloForm;
import br.com.nord_tool_backend.repository.TreinamentoRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.ContextoFaseService;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TreinamentoServiceImplTest {

    private TreinamentoRepository repository;
    private AutorizacaoService autorizacao;
    private TreinamentoServiceImpl service;
    private final UsuarioAutenticado u = new UsuarioAutenticado(3L, "a@obra.com", "ADMIN", Collections.singletonMap(Modulo.TREINAMENTOS, Acao.ESCRITA), 0, Instant.now());

    @BeforeEach
    void preparar() {
        repository = mock(TreinamentoRepository.class);
        autorizacao = mock(AutorizacaoService.class);
        ContextoFaseService contexto = mock(ContextoFaseService.class);
        service = new TreinamentoServiceImpl(repository, autorizacao, contexto, new JsonMapper());
        when(autorizacao.exigir(any(), any())).thenReturn(u);
        when(contexto.obraEscolhida()).thenReturn(7L);
    }

    private static Map<String, String> linha(String... pares) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < pares.length; i += 2) m.put(pares[i], pares[i + 1]);
        return m;
    }

    private TreinamentoImportacaoForm form(boolean simular, List<Map<String, String>> linhas) {
        TreinamentoImportacaoForm f = new TreinamentoImportacaoForm();
        f.setSimular(simular);
        f.setLinhas(linhas);
        return f;
    }

    @Test
    void previaSeparaNovosAtualizadosErrosEDuplicadosSemGravar() {
        when(repository.chaves(7L)).thenReturn(Set.of("ana souza|nr-35"));
        TreinamentoDto.Importacao r = service.importar(form(true, List.of(
                linha("funcionario", " Ana  Souza ", "treinamento", "NR-35", "data", "02/12/2026"),
                linha("funcionario", "Bruno", "treinamento", "NR-18", "data", "46000"),
                linha("funcionario", "bruno", "treinamento", "nr-18"),
                linha("funcionario", "", "treinamento", "NR-10"),
                linha("funcionario", "Caio", "treinamento", "NR-10", "validade", "31/02/2026"),
                linha("funcionario", " ", "treinamento", ""))));
        assertEquals(1, r.getNovos());
        assertEquals(1, r.getAtualizados());
        assertEquals(1, r.getIgnorados());
        assertEquals(1, r.getDuplicados().size());
        assertEquals(4, r.getDuplicados().get(0).getLinha());
        TreinamentoImportacaoForm comTitulo = form(true, List.of(linha("funcionario", "Ana", "treinamento", "NR-35"), linha("funcionario", "ana", "treinamento", "nr-35")));
        comTitulo.setLinhaCabecalho(2);
        TreinamentoDto.Aviso aviso = service.importar(comTitulo).getDuplicados().get(0);
        assertEquals(4, aviso.getLinha());
        assertTrue(aviso.getMensagem().contains("repete a linha 3"));
        assertEquals(2, r.getErros().size());
        assertFalse(r.isGravado());
        verify(repository, never()).gravar(anyLong(), anyList(), anyLong());
        verify(autorizacao, times(2)).exigir(Modulo.TREINAMENTOS, Acao.LEITURA);
    }

    @Test
    @SuppressWarnings("unchecked")
    void gravaUmaVezPorChaveComTreinamentoPadraoEInterpretaCampos() {
        when(repository.chaves(7L)).thenReturn(Set.of());
        TreinamentoImportacaoForm f = form(false, List.of(
                linha("funcionario", "Ana", "data", "2026-11-30", "ativo", "Inativo", "avaliacao", "Pendente"),
                linha("funcionario", "ANA", "ativo", "Sim", "avaliacao", "ok")));
        f.setTreinamentoPadrao("Integração");
        TreinamentoDto.Importacao r = service.importar(f);
        assertTrue(r.isGravado());
        ArgumentCaptor<List<TreinamentoRepository.Linha>> c = ArgumentCaptor.forClass(List.class);
        verify(repository).gravar(eq(7L), c.capture(), eq(3L));
        assertEquals(1, c.getValue().size());
        TreinamentoRepository.Linha l = c.getValue().get(0);
        assertEquals("Integração", l.getTreinamento());
        assertTrue(l.isAtivo());
        assertFalse(l.isAvaliacao());
        assertEquals(null, l.getData());
        assertEquals("2026-11-30", TreinamentoServiceImpl.data("30/11/2026"));
        assertEquals("2025-12-09", TreinamentoServiceImpl.data("46000"));
        verify(autorizacao).exigir(Modulo.TREINAMENTOS, Acao.ESCRITA);
    }

    @Test
    void modeloExigeFuncionarioEDestinosValidos() {
        TreinamentoModeloForm f = new TreinamentoModeloForm();
        f.setNmModelo("Planilha TRC");
        f.setColunas(List.of("Colaborador", "Curso", "Data"));
        f.setDestinos(linha("Curso", "treinamento"));
        assertThrows(EntradaInvalidaException.class, () -> service.salvarModelo(null, f));
        f.setDestinos(linha("Colaborador", "funcionario", "Curso", "salario"));
        assertThrows(EntradaInvalidaException.class, () -> service.salvarModelo(null, f));
        f.setDestinos(linha("Colaborador", "funcionario", "Curso", "funcionario"));
        assertThrows(EntradaInvalidaException.class, () -> service.salvarModelo(null, f));
        f.setDestinos(linha("Colaborador", "funcionario", "Curso", "treinamento", "Data", ""));
        when(repository.inserirModelo(eq(7L), eq("Planilha TRC"), anyString(), eq(3L))).thenReturn(9L);
        TreinamentoRepository.ModeloBruto b = new TreinamentoRepository.ModeloBruto();
        b.setId(9L);
        b.setNmModelo("Planilha TRC");
        b.setTxConfig("{\"colunas\":[\"Colaborador\",\"Curso\",\"Data\"],\"destinos\":{\"Colaborador\":\"funcionario\",\"Curso\":\"treinamento\"}}");
        when(repository.modelos(7L, 9L)).thenReturn(List.of(b));
        TreinamentoDto.Modelo m = service.salvarModelo(null, f);
        assertEquals("funcionario", m.getDestinos().get("Colaborador"));
        assertEquals(3, m.getColunas().size());
        verify(repository).inserirModelo(7L, "Planilha TRC", "{\"colunas\":[\"Colaborador\",\"Curso\",\"Data\"],\"destinos\":{\"Colaborador\":\"funcionario\",\"Curso\":\"treinamento\"}}", 3L);
    }
}
