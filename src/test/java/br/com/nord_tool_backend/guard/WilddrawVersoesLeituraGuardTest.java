package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** A selecao de versao e as consultas delegadas compartilham um snapshot. */
class WilddrawVersoesLeituraGuardTest {
    private static final long U=7L;
    private static final UUID ID=UUID.fromString("00000000-0000-4000-8000-000000000003");
    private static final Instant AGORA=Instant.parse("2026-12-31T15:00:00Z");
    private static void snapshot(){
        assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
        assertTrue(TransactionSynchronizationManager.isCurrentTransactionReadOnly());
        assertEquals(TransactionDefinition.ISOLATION_REPEATABLE_READ,TransactionSynchronizationManager.getCurrentTransactionIsolationLevel());
    }
    private static class Gestor extends AbstractPlatformTransactionManager {
        int inicios;
        @Override protected Object doGetTransaction(){return new Object();}
        @Override protected boolean isExistingTransaction(Object transaction){return TransactionSynchronizationManager.isActualTransactionActive();}
        @Override protected void doBegin(Object transaction,TransactionDefinition definition){
            assertTrue(definition.isReadOnly());assertEquals(TransactionDefinition.ISOLATION_REPEATABLE_READ,definition.getIsolationLevel());
            inicios++;
        }
        @Override protected void doCommit(DefaultTransactionStatus status) { }
        @Override protected void doRollback(DefaultTransactionStatus status) { }
    }
    @Test void quatroConsultasCompartilhamSnapshotEntreSeletorEDelegado(){
        var auth=mock(AutorizacaoService.class);var saves=mock(WilddrawSaveDados.class);
        var dados=mock(WilddrawEconomiaDados.class);var progresso=mock(WilddrawEconomiaProgressaoDados.class);
        var json=JsonMapper.builder().findAndAddModules().build();var gestor=new Gestor();var tx=new TransactionTemplate(gestor);
        when(auth.exigir(Modulo.GAMES,Acao.LEITURA)).thenReturn(new UsuarioAutenticado(U,"qa@example.invalid","USUARIO",Collections.emptyMap(),0,AGORA));
        var partida=new WilddrawEconomiaDados.Partida(ID,U,ID,1,ID,WilddrawReplayEconomiaV2Client.VERSAO,3,4,"LIQUIDADA",null);
        when(dados.aberta(U)).thenAnswer(i->{snapshot();return Optional.of(partida);});
        when(dados.porOperacao(U,ID)).thenAnswer(i->{snapshot();return Optional.of(partida);});
        when(dados.partida(U,ID,false)).thenAnswer(i->{snapshot();return Optional.of(partida);});
        when(progresso.regra(U,ID)).thenAnswer(i->{snapshot();return Optional.of(new WilddrawEconomiaProgressaoDados.Regra(1,"jardim",false,Map.of("arco","arco-freixo"),1));});
        when(dados.recibo(U,ID)).thenAnswer(i->{snapshot();return Optional.of(new WilddrawEconomiaDados.Recibo(ID,1,10,20,0,1,true));});
        when(dados.carteira(U)).thenAnswer(i->{snapshot();return new WilddrawEconomiaDados.Carteira(1,20,0);});
        when(progresso.resultado(U,ID)).thenAnswer(i->{snapshot();return Optional.of(json.createObjectNode());});
        when(progresso.campanha(U,false)).thenAnswer(i->{snapshot();return Optional.of(new WilddrawEconomiaProgressaoDados.Campanha(3,2,5));});
        var v2=new WilddrawEconomiaProgressaoServico(auth,saves,dados,progresso,mock(WilddrawReplayEconomiaV2Client.class),tx,json,Clock.fixed(AGORA,ZoneOffset.UTC));
        var versoes=new WilddrawEconomiaVersoesServico(auth,saves,dados,v2,mock(WilddrawEconomiaProgressaoV3Servico.class),tx,false);
        assertInstanceOf(WilddrawEconomiaProgressaoServico.TicketV2.class,versoes.aberta());
        assertInstanceOf(WilddrawEconomiaProgressaoServico.TicketV2.class,versoes.consultarOperacao(ID));
        assertInstanceOf(WilddrawEconomiaProgressaoServico.TicketV2.class,versoes.consultar(ID));
        assertInstanceOf(WilddrawEconomiaProgressaoServico.LiquidacaoV2.class,versoes.consultarRecibo(ID));
        assertEquals(4,gestor.inicios,"helper delegado deve aderir ao snapshot externo, sem iniciar outro");
        assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
        verifyNoInteractions(saves);
    }
}
