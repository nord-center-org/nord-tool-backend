package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.ProjetoDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.form.ProjetoEntregaForm;
import br.com.nord_tool_backend.repository.ProjetoRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.ContextoFaseService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjetoServiceImplTest {

    private ProjetoRepository repository;
    private ProjetoServiceImpl service;

    @BeforeEach
    void preparar() {
        repository = mock(ProjetoRepository.class);
        AutorizacaoService autorizacao = mock(AutorizacaoService.class);
        ContextoFaseService contexto = mock(ContextoFaseService.class);
        Clock clock = Clock.fixed(Instant.parse("2026-12-03T13:30:00Z"), ZoneOffset.UTC);
        service = new ProjetoServiceImpl(repository, autorizacao, contexto, clock);
        when(autorizacao.exigir(any(), any())).thenReturn(new UsuarioAutenticado(3L, "a@obra.com", "ADMIN",
                Collections.singletonMap(Modulo.PROJETOS, Acao.ESCRITA), 0, Instant.now()));
        when(contexto.obraEscolhida()).thenReturn(7L);
        ProjetoDto.Pessoa leandro = new ProjetoDto.Pessoa();
        leandro.setNmFuncionario("Leandro Alves");
        leandro.setNmFuncao("Líder dos armadores");
        when(repository.pessoasAtivas(7L)).thenReturn(List.of(leandro));
    }

    private static ProjetoEntregaForm form(String pessoa) {
        ProjetoEntregaForm f = new ProjetoEntregaForm();
        f.setProjeto("  Estrutura   Torre A ");
        f.setDisciplina("Estrutura");
        f.setFolha("EST-03");
        f.setLiberadoPara(pessoa);
        f.setObservacao(" ");
        return f;
    }

    @Test
    void naoLiberaParaNomeForaDoTrcAtivo() {
        assertThrows(EntradaInvalidaException.class, () -> service.registrar(form("Leandro A.")));
        verify(repository, never()).inserir(anyLong(), anyString(), anyString(), anyString(), anyString(), any(), any(), anyLong(), any());
    }

    @Test
    void gravaComONomeEAFuncaoDoTrcEAHoraDeSaoPaulo() {
        when(repository.inserir(anyLong(), anyString(), anyString(), anyString(), anyString(), any(), any(), anyLong(), any())).thenReturn(5L);
        ProjetoDto.Entrega e = new ProjetoDto.Entrega();
        e.setId(5L);
        e.setNrEntrega(3);
        when(repository.entregas(7L)).thenReturn(List.of(e));
        ProjetoDto.Entrega r = service.registrar(form("  leandro   ALVES "));
        assertEquals(3, r.getNrEntrega());
        verify(repository).inserir(7L, "Estrutura Torre A", "Estrutura", "EST-03", "Leandro Alves", "Líder dos armadores", null, 3L,
                LocalDateTime.of(2026, 12, 3, 10, 30));
    }

    @Test
    void excluirEntregaDeOutraObraEhNaoEncontrada() {
        when(repository.excluir(7L, 9L)).thenReturn(0);
        assertThrows(NaoEncontradoException.class, () -> service.excluir(9L));
    }
}
