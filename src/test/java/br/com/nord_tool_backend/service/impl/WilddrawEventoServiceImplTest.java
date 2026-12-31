package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.repository.WilddrawEventoRepository;
import br.com.nord_tool_backend.repository.WilddrawEventoRepository.Competidor;
import br.com.nord_tool_backend.repository.WilddrawEventoRepository.Fechamento;
import br.com.nord_tool_backend.repository.WilddrawEventoRepository.Registro;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WilddrawEventoServiceImplTest {
    private static final Instant AGORA = Instant.parse("2026-12-20T02:00:00Z");
    private static final String MENSAL = "mensal-2026-12";
    private static final String FESTIVAL = "festival-lanternas-2026";
    private static final UUID ID = UUID.randomUUID();
    private final AutorizacaoService auth = mock(AutorizacaoService.class);
    private final WilddrawEventoRepository dados = mock(WilddrawEventoRepository.class);
    private final WilddrawReplayClient replay = mock(WilddrawReplayClient.class);
    private final TransactionTemplate tx = mock(TransactionTemplate.class);
    private final ObjectMapper json = new ObjectMapper();
    private WilddrawEventoServiceImpl service;

    @BeforeEach
    void preparar() {
        service = new WilddrawEventoServiceImpl(auth,dados,replay,tx,Clock.fixed(AGORA,ZoneOffset.UTC));
        var usuario = new UsuarioAutenticado(7L,null,null,null,0,AGORA);
        when(auth.exigir(Modulo.GAMES,Acao.LEITURA)).thenReturn(usuario);
        when(auth.exigir(Modulo.GAMES,Acao.ESCRITA)).thenReturn(usuario);
        when(tx.execute(any())).thenAnswer(i -> i.<TransactionCallback<?>>getArgument(0)
                .doInTransaction(mock(TransactionStatus.class)));
        doAnswer(i -> {
            i.<Consumer<TransactionStatus>>getArgument(0).accept(mock(TransactionStatus.class));
            return null;
        }).when(tx).executeWithoutResult(any());
    }

    @Test
    void reservaSomenteUmaVezNoDiaDeBrasilia() {
        when(dados.bloquearEdicao(MENSAL)).thenReturn(Optional.of(aberto()));
        var dia = LocalDate.of(2026,12,19);
        when(dados.iniciar(eq(MENSAL),eq(7L),eq(dia),any(),eq(AGORA)))
                .thenReturn(true).thenReturn(false);
        var inicio = service.iniciar(MENSAL);
        assertEquals("jardim",inicio.getBioma());
        assertEquals(4,inicio.getLimite());
        assertThrows(ConflitoException.class,() -> service.iniciar(MENSAL));
        verify(auth,times(2)).exigir(Modulo.GAMES,Acao.ESCRITA);
    }

    @Test
    void naoIniciaEdicaoFutura() {
        assertThrows(ConflitoException.class,() -> service.iniciar("mensal-2027-01"));
        verifyNoInteractions(replay,dados);
    }

    @Test
    void rejeitaTentativaForaDaConta() {
        assertThrows(NaoEncontradoException.class,() -> service.finalizar(ID,json.createArrayNode()));
        verifyNoInteractions(replay);
    }

    @Test
    void calculaResultadoSoPeloReplay() throws Exception {
        var quadros = json.readTree("[[60,0,-127,2,null],[1,0,0,0,\"tiro\"]]");
        var partida = new Registro(MENSAL,AGORA.minusSeconds(60),null);
        when(dados.tentativa(ID,7)).thenReturn(Optional.of(partida));
        when(dados.bloquearEdicao(MENSAL)).thenReturn(Optional.of(aberto()));
        when(replay.validar(eq(WilddrawCalendario.obter(MENSAL)),eq(quadros))).thenReturn(347);
        when(dados.concluir(ID,7,347,AGORA)).thenReturn(true);
        assertEquals(347,service.finalizar(ID,quadros).getPontuacao());
        verify(dados).concluir(ID,7,347,AGORA);
    }

    @Test
    void rejeitaReplayComDuracaoOuFormatoImpossivel() throws Exception {
        when(dados.tentativa(ID,7)).thenReturn(Optional.of(new Registro(MENSAL,AGORA,null)));
        for (String entrada : List.of("[]","[[1,0,128,0,null]]","[[2,0,0,0,\"carta\"]]",
                "[[2000,0,0,1,null]]","[[60001,0,0,0,null]]","[[1,0,0,4,null]]")) {
            var quadros = json.readTree(entrada);
            assertThrows(EntradaInvalidaException.class,() -> service.finalizar(ID,quadros));
        }
        verifyNoInteractions(replay);
    }

    @Test
    void repeteRespostaDoResultadoSalvo() {
        when(dados.tentativa(ID,7)).thenReturn(Optional.of(new Registro(MENSAL,AGORA,4)));
        assertEquals(4,service.finalizar(ID,json.createArrayNode()).getPontuacao());
        verifyNoInteractions(replay);
    }

    @Test
    void apuraTopTresEExibeCincoPremiosSazonais() {
        String fechado = "mensal-2026-11";
        when(dados.pendentes(AGORA)).thenReturn(List.of(fechado));
        when(dados.bloquearEdicao(fechado)).thenReturn(Optional.of(new Fechamento(AGORA,3,false)));
        when(dados.ranking(fechado,3)).thenReturn(List.of(new Competidor(11,"Ana",100),
                new Competidor(12,"Beto",90),new Competidor(13,"Caio",80)));
        when(dados.ranking(FESTIVAL,100)).thenReturn(List.of(new Competidor(14,"Dora",60)));
        var visao = service.consultar(FESTIVAL);
        verify(dados, never()).registrarPremiacao(anyString(), any());
        verify(dados, never()).premiar(anyString(), anyLong(), any());
        new WilddrawPremiacaoJob(service).apurar();
        assertTrue(visao.isDisponivel());
        assertEquals(5,visao.getPremios().size());
        assertEquals(1,visao.getRanking().get(0).getPosicao());
        assertEquals(60,visao.getRanking().get(0).getPontuacao());
        verify(dados,times(3)).premiar(eq(fechado),anyLong(),any());
        verify(dados).registrarPremiacao(fechado,AGORA);
        verify(auth).exigir(Modulo.GAMES,Acao.LEITURA);
    }

    private static Fechamento aberto() {
        return new Fechamento(AGORA.plusSeconds(3600),3,false);
    }
}
