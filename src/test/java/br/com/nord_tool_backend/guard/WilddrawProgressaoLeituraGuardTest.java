package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.FalhaInternaException;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Guardas de snapshot nas consultas de progressao e de emissao fail-closed. */
class WilddrawProgressaoLeituraGuardTest {
    private static final long U=7L;
    private static final UUID ID=UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final Instant AGORA=Instant.parse("2026-12-31T15:00:00Z");
    private final AutorizacaoService auth=mock(AutorizacaoService.class);
    private final WilddrawSaveDados saves=mock(WilddrawSaveDados.class);
    private final WilddrawEconomiaDados dados=mock(WilddrawEconomiaDados.class);
    private final WilddrawEconomiaProgressaoDados progresso=mock(WilddrawEconomiaProgressaoDados.class);
    private final WilddrawReplayEconomiaV2Client replay=mock(WilddrawReplayEconomiaV2Client.class);
    private final PlatformTransactionManager manager=mock(PlatformTransactionManager.class);
    private final TransactionTemplate tx=new TransactionTemplate(manager);
    private final JsonMapper json=JsonMapper.builder().findAndAddModules().build();
    private final Clock clock=Clock.fixed(AGORA,ZoneOffset.UTC);
    private WilddrawEconomiaProgressaoServico v2;
    private WilddrawEconomiaProgressaoV3Servico v3;
    private WilddrawEconomiaProgressaoV4Servico v4;

    @BeforeEach void preparar(){
        var usuario=new UsuarioAutenticado(U,"qa@example.invalid","USUARIO",Collections.emptyMap(),0,AGORA);
        when(auth.exigir(eq(Modulo.GAMES),any(Acao.class))).thenReturn(usuario);
        when(dados.carteira(U)).thenReturn(new WilddrawEconomiaDados.Carteira(0,0,0));
        when(manager.getTransaction(any())).thenAnswer(inv->new SimpleTransactionStatus());
        v2=new WilddrawEconomiaProgressaoServico(auth,saves,dados,progresso,replay,tx,json,clock);
        v3=new WilddrawEconomiaProgressaoV3Servico(auth,saves,dados,progresso,mock(WilddrawReplayEconomiaV3Client.class),mock(WilddrawEconomiaRegraV3Dados.class),mock(WilddrawReforcoOficialDados.class),mock(WilddrawCatalogoEconomiaV3.class),tx,json,clock);
        v4=new WilddrawEconomiaProgressaoV4Servico(auth,saves,dados,progresso,mock(WilddrawReplayEconomiaV4Client.class),mock(WilddrawEconomiaRegraV3Dados.class),mock(WilddrawReforcoOficialDados.class),mock(WilddrawCatalogoEconomiaV3.class),mock(WilddrawReliquiaOficialDados.class),tx,json,clock);
    }

    @Test void consultasV2V3V4AbremSnapshotsIndependentesERecusamLockDeEscrita(){
        when(manager.getTransaction(any())).thenAnswer(inv->{
            TransactionDefinition d=inv.getArgument(0);
            assertTrue(d.isReadOnly());
            assertEquals(TransactionDefinition.ISOLATION_REPEATABLE_READ,d.getIsolationLevel());
            assertEquals(TransactionDefinition.PROPAGATION_REQUIRES_NEW,d.getPropagationBehavior());
            return new SimpleTransactionStatus();
        });
        assertFalse(v2.perfil().isIniciada());assertFalse(v3.perfil().isIniciada());
        assertNull(v2.aberta());assertNull(v3.aberta());assertNull(v4.aberta());
        assertNull(v2.consultarOperacao(ID));assertNull(v3.consultarOperacao(ID));assertNull(v4.consultarOperacao(ID));
        assertThrows(EntradaInvalidaException.class,()->v2.consultar(ID));
        assertThrows(EntradaInvalidaException.class,()->v3.consultar(ID));
        assertThrows(EntradaInvalidaException.class,()->v4.consultar(ID));
        assertThrows(EntradaInvalidaException.class,()->v2.consultarRecibo(ID));
        assertThrows(EntradaInvalidaException.class,()->v3.consultarRecibo(ID));
        assertThrows(EntradaInvalidaException.class,()->v4.consultarRecibo(ID));
        verify(manager,times(14)).getTransaction(any());
        verify(progresso,times(2)).campanha(U,false);
        verify(progresso,never()).campanha(U,true);
        verifyNoInteractions(saves);
    }

    @Test void naoIniciaCampanhaQuandoBundleV2NaoPodeSerVerificado(){
        var lease=UUID.fromString("00000000-0000-4000-8000-000000000002");
        var registro=mock(WilddrawSaveDados.Registro.class);
        when(saves.bloquear(U)).thenReturn(registro);
        when(registro.vigente(lease,1,AGORA)).thenReturn(true);
        doThrow(new FalhaInternaException(new java.io.IOException("bundle synthetic unavailable"))).when(replay).exigirScript();
        assertThrows(FalhaInternaException.class,()->v2.emitir(ID,lease,1,1));
        verify(replay).exigirScript();
        verifyNoInteractions(progresso);
        verify(dados,never()).inserir(any(),any());
    }
}
