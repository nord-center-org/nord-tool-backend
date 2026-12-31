package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.wilddraw.WilddrawMercadorRegionalCatalogo;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class WilddrawLojaRollbackGuardTest {
    private static final long USUARIO=7L;
    private static final String VERSAO=WilddrawMercadorRegionalCatalogo.VERSAO;
    private static final String PRODUTO="manto-espinheiro";
    private static final LocalDate DIA=LocalDate.of(2026,12,29);
    private static final UUID OP=UUID.fromString("00000000-0000-4000-8000-000000000001");
    private final AutorizacaoService auth=mock(AutorizacaoService.class);
    private final WilddrawSaveDados saves=mock(WilddrawSaveDados.class);
    private final WilddrawEconomiaDados dados=mock(WilddrawEconomiaDados.class);
    private final WilddrawEconomiaProgressaoDados progresso=mock(WilddrawEconomiaProgressaoDados.class);
    private final WilddrawLojaOficialDados loja=mock(WilddrawLojaOficialDados.class);
    private WilddrawLojaOficialServico svc;

    @BeforeEach void preparar(){
        var catalogo=mock(WilddrawCatalogoEconomiaV2.class);
        when(catalogo.conhecida(anyString())).thenReturn(true);
        when(auth.exigir(Modulo.GAMES,Acao.ESCRITA)).thenReturn(new UsuarioAutenticado(USUARIO,"qa@example.invalid","USUARIO",Collections.emptyMap(),0,Instant.EPOCH));
        var tx=mock(TransactionTemplate.class);
        when(tx.execute(any())).thenAnswer(inv->inv.<TransactionCallback<?>>getArgument(0).doInTransaction(mock(TransactionStatus.class)));
        svc=new WilddrawLojaOficialServico(auth,saves,dados,progresso,loja,catalogo,tx,Clock.fixed(Instant.parse("2026-12-31T15:00:00Z"),ZoneOffset.UTC),false);
    }

    @Test void recuperaCompraRegionalConfirmadaAposDesligarFlag(){
        when(loja.compra(USUARIO,OP)).thenReturn(Optional.of(new WilddrawLojaOficialDados.Compra(OP,VERSAO,DIA,PRODUTO,"compra:"+OP,"BOLSA",185,2,3,315,0,0)));
        var recibo=svc.comprar(OP,VERSAO,DIA,PRODUTO,2);
        assertTrue(recibo.isIdempotente());
        assertEquals(315,recibo.getMoedas());
        assertEquals(recibo,svc.abandonar(OP,VERSAO,DIA,PRODUTO,2).getRecibo());
        assertThrows(ConflitoException.class,()->svc.comprar(OP,VERSAO,DIA,PRODUTO,3));
        verifyNoInteractions(dados,progresso);
        verify(loja,never()).inserir(anyLong(),any(),any());
    }

    @Test void recusaNovaCompraRegionalComFlagOffAntesDoDebito(){
        assertThrows(EntradaInvalidaException.class,()->svc.comprar(OP,VERSAO,DIA,PRODUTO,2));
        verify(saves).bloquear(USUARIO);
        verifyNoInteractions(dados,progresso);
        verify(loja,never()).inserir(anyLong(),any(),any());
    }

    @Test void permiteEncerrarPedidoRegionalPendenteSemDebito(){
        when(progresso.campanha(USUARIO,true)).thenReturn(Optional.of(new WilddrawEconomiaProgressaoDados.Campanha(1,1,0)));
        assertNull(svc.abandonar(OP,VERSAO,DIA,PRODUTO,2).getRecibo());
        verify(loja).abandonar(eq(USUARIO),eq(new WilddrawLojaOficialDados.Abandono(OP,VERSAO,DIA,PRODUTO,2)),any());
        when(loja.abandono(USUARIO,OP)).thenReturn(Optional.of(new WilddrawLojaOficialDados.Abandono(OP,VERSAO,DIA,PRODUTO,2)));
        assertNull(svc.abandonar(OP,VERSAO,DIA,PRODUTO,2).getRecibo());
        assertThrows(ConflitoException.class,()->svc.comprar(OP,VERSAO,DIA,PRODUTO,2));
        verify(loja,times(1)).abandonar(anyLong(),any(),any());
        verifyNoInteractions(dados);
    }
}
