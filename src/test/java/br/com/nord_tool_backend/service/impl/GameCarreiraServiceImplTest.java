package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.GameCarreiraDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.form.GameCarreiraForm;
import br.com.nord_tool_backend.repository.GameCarreiraRepository;
import br.com.nord_tool_backend.repository.impl.GameCarreiraMemoriaRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GameCarreiraServiceImplTest {
    private static final List<Integer> VITORIA = List.of(0, 1, 2, 3, 4, 5);
    private final AutorizacaoService autorizacao = mock(AutorizacaoService.class);
    private final GameCarreiraMemoriaRepository memoria = new GameCarreiraMemoriaRepository();
    private final GameCarreiraServiceImpl service = new GameCarreiraServiceImpl(autorizacao, memoria);
    private long id = 7L;

    @BeforeEach
    void autenticar() {
        when(autorizacao.exigir(eq(Modulo.GAMES), any(Acao.class))).thenAnswer(c ->
                new UsuarioAutenticado(id, "piloto@example.invalid", "USUARIO", Collections.emptyMap(), 0, Instant.now()));
    }

    @Test
    void criaEstadoPadraoSemGravarESeparaUsuarios() {
        GameCarreiraDto inicial = service.minha();
        verify(autorizacao).exigir(Modulo.GAMES, Acao.LEITURA);
        assertEquals(0, inicial.getCampeonato());
        assertEquals(0, inicial.getEtapa());
        assertEquals(0, inicial.getRevisao());
        assertEquals(0, inicial.getSaldo());
        assertEquals(List.of(0, 0, 0, 0, 0, 0), inicial.getClassificacao());
        assertEquals(Optional.empty(), memoria.buscar(id, "f1"));
        service.registrarResultado(resultado(0L, VITORIA));
        verify(autorizacao).exigir(Modulo.GAMES, Acao.ESCRITA);
        id = 8L;
        assertEquals(inicial, service.minha());
    }

    @Test
    void aplicaPontosPorIdentidadeDoPilotoECalculaCreditosSomenteDoHumano() {
        GameCarreiraDto nova = service.registrarResultado(resultado(0L, List.of(5, 4, 3, 0, 2, 1)));
        assertEquals(List.of(12, 8, 10, 15, 18, 25), nova.getClassificacao());
        assertEquals(200, nova.getSaldo());
        assertEquals(1, nova.getEtapa());
        assertEquals(1, nova.getRevisao());
        assertEquals(nova, service.minha());
    }

    @Test
    void recusaOrdemIncompletaDuplicadaOuComOutraIdentidade() {
        for (List<Integer> ordem : Arrays.asList(null, List.of(0), Arrays.asList(0, 1, 2, 3, 4, null),
                List.of(0, 1, 2, 3, 4, 4), List.of(0, 1, 2, 3, 4, 6), List.of(0, 1, 2, 3, 4, -1))) {
            assertThrows(EntradaInvalidaException.class, () -> service.registrarResultado(resultado(0L, ordem)));
        }
        assertEquals(0, service.minha().getRevisao());
    }

    @Test
    void exigeRevisaoERejeitaReenvioDoMesmoResultado() {
        assertThrows(EntradaInvalidaException.class, () -> service.registrarResultado(resultado(null, VITORIA)));
        assertThrows(EntradaInvalidaException.class, () -> service.registrarResultado(resultado(-1L, VITORIA)));
        service.registrarResultado(resultado(0L, VITORIA));
        assertThrows(ConflitoException.class, () -> service.registrarResultado(resultado(0L, VITORIA)));
        assertEquals(420, service.minha().getSaldo());
    }

    @Test
    void conflitoEntreLeituraESalvamentoNaoPermitePremioDuplicado() {
        GameCarreiraRepository lancamentoConcorrente = mock(GameCarreiraRepository.class);
        when(lancamentoConcorrente.buscar(id, "f1")).thenReturn(Optional.empty());
        GameCarreiraServiceImpl concorrente = new GameCarreiraServiceImpl(autorizacao, lancamentoConcorrente);
        assertThrows(ConflitoException.class, () -> concorrente.registrarResultado(resultado(0L, VITORIA)));
        verify(lancamentoConcorrente).gravar(eq(id), eq("f1"), eq(0L), any(GameCarreiraDto.class));
    }

    @Test
    void preservaPlacarTerminadaAEtapaTresEApenasAvancoReseta() {
        assertThrows(ConflitoException.class, () -> service.avancar(revisao(0L)));
        for (long rev = 0; rev < 3; rev++) service.registrarResultado(resultado(rev, VITORIA));
        GameCarreiraDto fim = service.minha();
        assertEquals(3, fim.getEtapa());
        assertEquals(75, fim.getClassificacao().get(0));
        assertThrows(ConflitoException.class, () -> service.registrarResultado(resultado(3L, VITORIA)));
        GameCarreiraDto compra = service.comprarMelhoria(melhoria(3L, "motor"));
        assertEquals(960, compra.getSaldo());
        GameCarreiraDto seguinte = service.avancar(revisao(4L));
        assertEquals(1, seguinte.getCampeonato());
        assertEquals(0, seguinte.getEtapa());
        assertEquals(List.of(0, 0, 0, 0, 0, 0), seguinte.getClassificacao());
        assertEquals(960, seguinte.getSaldo());
        assertEquals(1, seguinte.getMelhorias().getMotor());
        for (long rev = 5; rev < 8; rev++) service.registrarResultado(resultado(rev, VITORIA));
        assertEquals(2, service.avancar(revisao(8L)).getCampeonato());
        for (long rev = 9; rev < 12; rev++) service.registrarResultado(resultado(rev, VITORIA));
        assertThrows(ConflitoException.class, () -> service.avancar(revisao(12L)));
        assertEquals(3, service.minha().getEtapa());
    }

    @Test
    void lojaValidaTipoSaldoEPrecoProgressivoSemAlterarPontos() {
        assertThrows(EntradaInvalidaException.class, () -> service.comprarMelhoria(melhoria(0L, "aerofolio")));
        assertThrows(ConflitoException.class, () -> service.comprarMelhoria(melhoria(0L, "motor")));
        for (long rev = 0; rev < 3; rev++) service.registrarResultado(resultado(rev, VITORIA));
        assertEquals(960, service.comprarMelhoria(melhoria(3L, "motor")).getSaldo());
        assertEquals(360, service.comprarMelhoria(melhoria(4L, "motor")).getSaldo());
        GameCarreiraDto novo = service.comprarMelhoria(melhoria(5L, "aderencia"));
        assertEquals(60, novo.getSaldo());
        assertEquals(new GameCarreiraDto.Melhorias(2, 1, 0), novo.getMelhorias());
        assertEquals(75, novo.getClassificacao().get(0));
        assertThrows(ConflitoException.class, () -> service.comprarMelhoria(melhoria(6L, "turbo")));
    }

    @Test
    void naoPermiteNivelQuatroMesmoComSaldo() {
        memoria.gravar(id, "f1", 0, new GameCarreiraDto(0, 0, 2000,
                List.of(0, 0, 0, 0, 0, 0), new GameCarreiraDto.Melhorias(0, 0, 2), 1));
        GameCarreiraDto maximo = service.comprarMelhoria(melhoria(1L, "turbo"));
        assertEquals(3, maximo.getMelhorias().getTurbo());
        assertEquals(1100, maximo.getSaldo());
        assertThrows(ConflitoException.class, () -> service.comprarMelhoria(melhoria(2L, "turbo")));
    }

    @Test
    void semPermissaoNaoConsultaNemGravaCarreira() {
        GameCarreiraRepository repositorio = mock(GameCarreiraRepository.class);
        GameCarreiraServiceImpl protegido = new GameCarreiraServiceImpl(autorizacao, repositorio);
        when(autorizacao.exigir(eq(Modulo.GAMES), any(Acao.class))).thenThrow(new AcessoNegadoException("Sem acesso"));
        assertThrows(AcessoNegadoException.class, protegido::minha);
        assertThrows(AcessoNegadoException.class, () -> protegido.registrarResultado(resultado(0L, VITORIA)));
        verifyNoInteractions(repositorio);
    }

    private static GameCarreiraForm revisao(Long revisao) {
        GameCarreiraForm form = new GameCarreiraForm();
        form.setRevisao(revisao);
        return form;
    }

    private static GameCarreiraForm.Resultado resultado(Long revisao, List<Integer> ordem) {
        GameCarreiraForm.Resultado form = new GameCarreiraForm.Resultado();
        form.setRevisao(revisao);
        form.setOrdem(ordem);
        return form;
    }

    private static GameCarreiraForm.Melhoria melhoria(Long revisao, String tipo) {
        GameCarreiraForm.Melhoria form = new GameCarreiraForm.Melhoria();
        form.setRevisao(revisao);
        form.setTipo(tipo);
        return form;
    }
}
