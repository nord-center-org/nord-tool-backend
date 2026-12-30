package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.repository.WilddrawEventoRepository;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Guarda da reserva e apuração: cota, identidade e replay sempre sob autoridade do servidor. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawCompeticaoTentativasGuardTest {
    private static final Instant AGORA=Instant.parse("2026-12-20T03:15:00Z");
    private static final String EDICAO="mensal-2026-12";
    private static final UUID ID=UUID.randomUUID();
    private static final String SHA="ab".repeat(32);
    private final WilddrawCompeticaoDados dados=mock(WilddrawCompeticaoDados.class);
    private final WilddrawEventoRepository cotas=mock(WilddrawEventoRepository.class);
    private final TransactionTemplate tx=mock(TransactionTemplate.class);
    private final WilddrawCompeticaoTentativas.Verificador replay=mock(WilddrawCompeticaoTentativas.Verificador.class);
    private final ObjectMapper json=new ObjectMapper();
    private final WilddrawCompeticaoRegra regra=regra("medio","v1","motor-test",4);
    private final WilddrawCompeticaoDados.RegraRegistrada registrada=
            new WilddrawCompeticaoDados.RegraRegistrada(99,regra,false);
    private WilddrawCompeticaoTentativas service;

    @BeforeEach void preparar(){
        service=new WilddrawCompeticaoTentativas(dados,cotas,tx,replay,Clock.fixed(AGORA,ZoneOffset.UTC));
        when(tx.execute(any())).thenAnswer(i->i.<TransactionCallback<?>>getArgument(0)
                .doInTransaction(mock(TransactionStatus.class)));
        when(dados.regra(regra.particao())).thenReturn(Optional.of(registrada));
        when(cotas.bloquearEdicao(EDICAO)).thenReturn(Optional.of(new WilddrawEventoRepository.Fechamento(
                regra.getFimEdicao(),3,false)));
    }

    @Test void particaoIdenticaAoContratoTypescript(){
        assertEquals("[\"wilddraw-competicao-v2\",\"mensal-2026-12\",\"selo\",\"medio\",\"v1\","
                + "\"motor-test\",\"jardim\",4294967295,4,\"neutro-v1\"]",regra.particao());
        assertNotEquals(regra.particao(),regra("dificil","v1","motor-test",4).particao());
        assertNotEquals(regra.particao(),regra("medio","v2","motor-test",4).particao());
        assertNotEquals(regra.particao(),regra("medio","v1","motor-new",4).particao());
        assertNotEquals(regra.particao(),regra("medio","v1","motor-test",null).particao());
        assertThrows(IllegalArgumentException.class,()->regra("inventada","v1","motor-test",4));
        assertThrows(IllegalArgumentException.class,()->regra("medio","v1\",","motor-test",4));
    }

    @Test void limitaExpiracaoAoFimDaEdicao(){
        Instant fim=regra.getFimEdicao();
        assertEquals(AGORA.plusSeconds(7200),regra.expiraEm(AGORA));
        assertEquals(fim,regra.expiraEm(fim.minusSeconds(200)));
        assertThrows(IllegalArgumentException.class,()->regra.expiraEm(fim));
        assertEquals(LocalDate.of(2026,12,19),WilddrawCompeticaoRegra.diaBrasilia(AGORA.minusSeconds(3600)));
        assertEquals(LocalDate.of(2026,12,20),WilddrawCompeticaoRegra.diaBrasilia(AGORA));
        assertEquals(3,regra.topRanking());
        assertFalse(regra.premiacaoParticipacao(99));
        assertTrue(regra.premiacaoParticipacao(100));
    }

    @Test void treinoNaoReservaOuGrava(){
        var treino=service.treinar(regra.particao());
        assertFalse(treino.isRanking());assertFalse(treino.isPremio());
        assertEquals(regra,treino.getRegra());
        verifyNoInteractions(cotas,tx,replay);
        verify(dados).regra(regra.particao());
        verifyNoMoreInteractions(dados);
    }

    @Test void reservaUsaDiaDeBrasiliaERegraServidor(){
        when(dados.ativa(EDICAO,7,AGORA)).thenReturn(Optional.empty());
        var r=reserva(AGORA,null);
        when(dados.reservar(eq(registrada),eq(7L),any(),eq(AGORA))).thenReturn(true);
        when(dados.tentativa(any(),eq(7L))).thenAnswer(inv->Optional.of(new WilddrawCompeticaoRegra.Reserva(
                inv.getArgument(0),7,regra,r.getInicio(),r.getExpiraEm(),null)));
        var inicio=service.iniciar(regra.particao(),7);
        assertEquals(regra,inicio.getRegra());
        assertEquals(AGORA.plusSeconds(7200),inicio.getExpiraEm());
        verify(cotas).iniciouHoje(EDICAO,7,LocalDate.of(2026,12,20));
        verify(replay).exigir(regra);
    }

    @Test void bloqueiaCotaLegadaOuDeOutraDificuldade(){
        when(dados.ativa(EDICAO,7,AGORA)).thenReturn(Optional.empty());
        when(cotas.iniciouHoje(EDICAO,7,LocalDate.of(2026,12,20))).thenReturn(true);
        assertThrows(ConflitoException.class,()->service.iniciar(regra.particao(),7));
        verify(dados,never()).reservar(any(),anyLong(),any(),any());
    }

    @Test void retomaMesmoIdAposMeiaNoiteSemNovaReserva(){
        var r=reserva(AGORA.minusSeconds(3600),null);
        when(dados.ativa(EDICAO,7,AGORA)).thenReturn(Optional.of(r));
        assertEquals(ID,service.iniciar(regra.particao(),7).getIdTentativa());
        when(dados.tentativa(ID,7)).thenReturn(Optional.of(r));
        assertEquals(ID,service.retomar(ID,regra.particao(),7).getIdTentativa());
        verify(dados,never()).reservar(any(),anyLong(),any(),any());
        assertThrows(ConflitoException.class,()->service.retomar(ID,"outra-particao",7));
        assertThrows(NaoEncontradoException.class,()->service.retomar(ID,regra.particao(),8));
    }

    @Test void replayVerificadoENaoPontuacaoDoCliente()throws Exception{
        var r=reserva(AGORA.minusSeconds(60),null);
        var quadros=json.readTree("[[60,0,0,0,null]]");
        when(dados.tentativa(ID,7)).thenReturn(Optional.of(r));
        when(replay.validar(regra,quadros)).thenReturn(217);
        when(dados.concluir(ID,7,217,AGORA)).thenReturn(true);
        assertEquals(217,service.finalizar(ID,7,quadros));
        verify(dados).concluir(ID,7,217,AGORA);
    }

    @Test void resultadoIdempotenteEExpiracao()throws Exception{
        var quadros=json.readTree("[[60,0,0,0,null]]");
        when(dados.tentativa(ID,7)).thenReturn(Optional.of(reserva(AGORA.minusSeconds(7500),350)));
        assertEquals(350,service.finalizar(ID,7,quadros));
        when(dados.tentativa(ID,7)).thenReturn(Optional.of(reserva(AGORA.minusSeconds(7500),null)));
        assertThrows(ConflitoException.class,()->service.finalizar(ID,7,quadros));
        verify(replay,never()).validar(any(),any());
        verify(dados,never()).concluir(any(),anyLong(),anyInt(),any());
    }

    @Test void recusaReplayAceleradoERegraNaoProvisionada()throws Exception{
        when(dados.tentativa(ID,7)).thenReturn(Optional.of(reserva(AGORA,null)));
        assertThrows(EntradaInvalidaException.class,()->service.finalizar(ID,7,json.readTree("[[1000,0,0,0,null]]")));
        assertThrows(NaoEncontradoException.class,()->service.iniciar("regra-nao-provisionada",7));
        verify(replay,never()).validar(any(),any());
    }

    private WilddrawCompeticaoRegra.Reserva reserva(Instant inicio,Integer pontos){
        return new WilddrawCompeticaoRegra.Reserva(ID,7,regra,inicio,regra.expiraEm(inicio),pontos);
    }

    private static WilddrawCompeticaoRegra regra(String dificuldade,String versao,String motor,Integer limite){
        return new WilddrawCompeticaoRegra(EDICAO,"selo",dificuldade,versao,motor,"jardim",
                4294967295L,limite,SHA,100,Instant.parse("2027-01-01T03:00:00Z"));
    }
}
