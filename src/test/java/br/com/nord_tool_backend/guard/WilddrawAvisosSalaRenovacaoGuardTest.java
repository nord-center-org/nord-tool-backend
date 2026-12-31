package br.com.nord_tool_backend.service.impl;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.security.SecureRandom;
import static org.junit.jupiter.api.Assertions.*;

/** Renovacao e conclusao sem perder resposta nem ressuscitar aviso dispensado. */
class WilddrawAvisosSalaRenovacaoGuardTest {
    private static final Instant AGORA=Instant.parse("2026-12-31T15:00:00Z");
    private final GameSalaAvisosWilddraw avisos=new GameSalaAvisosWilddraw();
    private final SecureRandom aleatorio=new SecureRandom();
    private final Object sala=new Object();

    @Test void atualizaAutorizacaoRevogadaSemDuplicarOuMudarId(){
        var p=avisos.preferencia(7L,true,AGORA,aleatorio);
        avisos.convidar(9L,p.codigo,"ABCD","host","token-antigo",sala,AGORA.plusSeconds(300),AGORA,aleatorio);
        var primeiro=p.avisos.get(0);
        avisos.convidar(9L,p.codigo,"ABCD","host","token-renovado",sala,AGORA.plusSeconds(330),AGORA.plusSeconds(30),aleatorio);
        assertEquals(1,p.avisos.size());var renovado=avisos.encontrar(7L,primeiro.id,AGORA.plusSeconds(30));
        assertNotNull(renovado);assertEquals("token-renovado",renovado.token);assertEquals(AGORA.plusSeconds(330),renovado.vence);
        assertNull(avisos.encontrar(8L,primeiro.id,AGORA.plusSeconds(30)));
        // Mudanca de privacidade publicamente reinvited: mesmo aviso, nova autorizacao.
        avisos.convidar(9L,p.codigo,"ABCD","host",null,sala,AGORA.plusSeconds(340),AGORA.plusSeconds(40),aleatorio);
        assertNull(avisos.encontrar(7L,primeiro.id,AGORA.plusSeconds(40)).token);
    }

    @Test void reenvioNaoRessuscitaDispensadoEConsultaSoConsomeNaAdmissao(){
        var p=avisos.preferencia(7L,true,AGORA,aleatorio);
        avisos.convidar(9L,p.codigo,"ABCD","host","t1",sala,AGORA.plusSeconds(300),AGORA,aleatorio);
        var a=p.avisos.get(0);
        assertSame(a,avisos.encontrar(7L,a.id,AGORA.plusSeconds(1)));
        assertSame(a,avisos.encontrar(7L,a.id,AGORA.plusSeconds(2)));
        avisos.encerrarNaSala(8L,sala,AGORA.plusSeconds(3));
        avisos.encerrarNaSala(7L,new Object(),AGORA.plusSeconds(3));
        assertSame(a,avisos.encontrar(7L,a.id,AGORA.plusSeconds(4)));
        avisos.encerrarNaSala(7L,sala,AGORA.plusSeconds(5));
        assertNull(avisos.encontrar(7L,a.id,AGORA.plusSeconds(6)));
        avisos.convidar(9L,p.codigo,"ABCD","host","t2",sala,AGORA.plusSeconds(330),AGORA.plusSeconds(30),aleatorio);
        assertEquals(1,p.avisos.size());assertTrue(p.avisos.get(0).encerrado);
    }
}
