package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Guarda de isolamento, concorrência e retomada de save por conta autenticada. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawSaveServicoGuardTest {
    private static final Instant INICIO=Instant.parse("2026-12-24T02:00:00Z");
    private final ObjectMapper json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
    private final AutorizacaoService auth=mock(AutorizacaoService.class);
    private final WilddrawSaveDados dados=mock(WilddrawSaveDados.class);
    private final TransactionTemplate tx=mock(TransactionTemplate.class);
    private final Map<Long,WilddrawSaveDados.Registro> registros=new HashMap<>();
    private final Map<String,WilddrawSaveDados.Operacao> ops=new HashMap<>();
    private final Map<String,WilddrawSaveDados.OperacaoLease> leases=new HashMap<>();
    private final Relogio relogio=new Relogio();
    private WilddrawSaveServico servico;

    @Test void leituraPublicaDelimitaTransacaoSomenteLeitura() throws Exception {
        var metodo=WilddrawSaveServico.class.getMethod("ler");
        var transacao=metodo.getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertNotNull(transacao);
        assertTrue(transacao.readOnly());
    }

    @BeforeEach void preparar(){
        servico=new WilddrawSaveServico(auth,dados,tx,json,relogio);
        autenticar(7);
        when(tx.execute(any())).thenAnswer(i->i.<TransactionCallback<?>>getArgument(0)
                .doInTransaction(mock(TransactionStatus.class)));
        when(dados.ler(anyLong())).thenAnswer(i->Optional.ofNullable(registros.get(i.<Long>getArgument(0))));
        when(dados.bloquear(anyLong())).thenAnswer(i->registros.computeIfAbsent(i.getArgument(0),k->WilddrawSaveDados.Registro.vazio()));
        when(dados.operacao(anyLong(),any())).thenAnswer(i->Optional.ofNullable(ops.get(chave(i.getArgument(0),i.getArgument(1)))));
        when(dados.operacaoLease(anyLong(),any())).thenAnswer(i->Optional.ofNullable(leases.get(chave(i.getArgument(0),i.getArgument(1)))));
        when(dados.tomarLease(anyLong(),anyLong(),any(),any())).thenAnswer(i->{
            long u=i.getArgument(0),epoch=i.getArgument(1);var antigo=registros.get(u);
            if(antigo.getEpoch()!=epoch)return false;
            registros.put(u,new WilddrawSaveDados.Registro(antigo.getRevisao(),antigo.getSchema(),antigo.getSnapshot(),
                    antigo.getAtualizado(),epoch+1,i.getArgument(2),i.getArgument(3)));return true;
        });
        doAnswer(i->{leases.put(chave(i.getArgument(0),i.getArgument(1)),i.getArgument(2));return null;})
                .when(dados).registrarLease(anyLong(),any(),any(),any());
        when(dados.renovar(anyLong(),any(),anyLong(),any(),any())).thenAnswer(i->{
            long u=i.getArgument(0);var a=registros.get(u);
            if(!a.vigente(i.getArgument(1),i.getArgument(2),i.getArgument(3)))return false;
            registros.put(u,new WilddrawSaveDados.Registro(a.getRevisao(),a.getSchema(),a.getSnapshot(),a.getAtualizado(),
                    a.getEpoch(),a.getLease(),i.getArgument(4)));return true;
        });
        when(dados.salvar(anyLong(),anyLong(),anyInt(),anyString(),any(),anyLong(),any())).thenAnswer(i->{
            long u=i.getArgument(0),base=i.getArgument(1);var a=registros.get(u);
            if(a.getRevisao()!=base||!a.vigente(i.getArgument(4),i.getArgument(5),i.getArgument(6)))return false;
            registros.put(u,new WilddrawSaveDados.Registro(base+1,i.getArgument(2),i.getArgument(3),i.getArgument(6),
                    a.getEpoch(),a.getLease(),a.getExpira()));return true;
        });
        doAnswer(i->{ops.put(chave(i.getArgument(0),i.getArgument(1)),i.getArgument(2));return null;})
                .when(dados).registrarOperacao(anyLong(),any(),any(),any());
    }

    @Test void umSaveAutomaticoPorContaComCasEIdempotencia()throws Exception{
        assertEquals(0,servico.ler().getRevisao());assertNull(servico.ler().getSnapshot());
        var lease=servico.assumir(UUID.randomUUID(),0,false);
        var id=UUID.randomUUID();var s=snapshot();
        var primeiro=servico.salvar(id,0,1,lease.getIdLease(),lease.getEpoch(),s);
        assertEquals("salvo",primeiro.getSituacao());assertEquals(1,primeiro.getRevisaoAplicada());assertFalse(primeiro.isIdempotente());
        var segundo=servico.salvar(id,0,1,lease.getIdLease(),lease.getEpoch(),s);
        assertTrue(segundo.isIdempotente());assertEquals(1,segundo.getRevisaoAplicada());
        var outro=snapshot();((ObjectNode)outro.get("preferencias")).put("biotipo","atletico");
        assertThrows(ConflitoException.class,()->servico.salvar(id,0,1,lease.getIdLease(),lease.getEpoch(),outro));
        var velho=servico.salvar(UUID.randomUUID(),0,1,lease.getIdLease(),lease.getEpoch(),outro);
        assertEquals("conflito_revisao",velho.getSituacao());assertEquals(1,velho.getAtual().getRevisao());
        assertEquals("equilibrado",velho.getAtual().getSnapshot().path("preferencias").path("biotipo").asText());
        assertEquals("salvo",servico.salvar(UUID.randomUUID(),1,1,lease.getIdLease(),lease.getEpoch(),outro).getSituacao());
        assertEquals(2,servico.ler().getRevisao());assertEquals(1,registros.size());
        verify(dados,times(2)).salvar(anyLong(),anyLong(),anyInt(),anyString(),any(),anyLong(),any());
    }

    @Test void retomadaEmOutroAparelhoExigeAcaoEInvalidaTokenAnterior()throws Exception{
        var op=UUID.randomUUID();var a=servico.assumir(op,0,false);
        assertEquals(a.getIdLease(),servico.assumir(op,0,false).getIdLease());
        var b=servico.assumir(UUID.randomUUID(),0,false);
        assertEquals("ocupada",b.getSituacao());assertNull(b.getIdLease());
        var saveId=UUID.randomUUID();servico.salvar(saveId,0,1,a.getIdLease(),a.getEpoch(),snapshot());
        var atrasada=servico.assumir(UUID.randomUUID(),0,true);
        assertEquals("conflito_revisao",atrasada.getSituacao());
        var nova=servico.assumir(UUID.randomUUID(),1,true);
        assertNotEquals(a.getIdLease(),nova.getIdLease());assertTrue(nova.getEpoch()>a.getEpoch());
        assertEquals(1,nova.getAtual().getRevisao());
        assertEquals("lease_perdido",servico.renovar(a.getIdLease(),a.getEpoch()).getSituacao());
        assertEquals("lease_perdido",servico.assumir(op,0,false).getSituacao());
        assertEquals("lease_perdido",servico.salvar(UUID.randomUUID(),1,1,a.getIdLease(),a.getEpoch(),snapshot()).getSituacao());
        var reenviar=servico.salvar(saveId,0,1,a.getIdLease(),a.getEpoch(),snapshot());
        assertTrue(reenviar.isIdempotente());assertFalse(reenviar.isLeaseVigente());
        assertEquals("salvo",servico.salvar(UUID.randomUUID(),1,1,nova.getIdLease(),nova.getEpoch(),snapshot()).getSituacao());
    }

    @Test void expiraERenovaSomenteSessaoVigente(){
        var a=servico.assumir(UUID.randomUUID(),0,false);assertEquals(INICIO.plusSeconds(90),a.getExpiraEm());
        relogio.agora=INICIO.plusSeconds(50);
        assertEquals(INICIO.plusSeconds(140),servico.renovar(a.getIdLease(),a.getEpoch()).getExpiraEm());
        relogio.agora=INICIO.plusSeconds(141);
        assertEquals("lease_perdido",servico.renovar(a.getIdLease(),a.getEpoch()).getSituacao());
        var b=servico.assumir(UUID.randomUUID(),0,false);assertTrue(b.getEpoch()>a.getEpoch());
    }

    @Test void liberaSomenteLeasePropriaSemAlterarSaveEReenvio()throws Exception{
        var a=servico.assumir(UUID.randomUUID(),0,false);
        servico.salvar(UUID.randomUUID(),0,1,a.getIdLease(),a.getEpoch(),snapshot());
        relogio.agora=INICIO.plusNanos(999);
        var libera=servico.liberar(a.getIdLease(),a.getEpoch());
        assertEquals("liberada",libera.getSituacao());assertFalse(libera.getAtual().isOcupada());assertNull(libera.getIdLease());
        assertEquals(1,libera.getAtual().getRevisao());
        assertEquals("liberada",servico.liberar(a.getIdLease(),a.getEpoch()).getSituacao());
        assertEquals("lease_perdido",servico.renovar(a.getIdLease(),a.getEpoch()).getSituacao());
        var b=servico.assumir(UUID.randomUUID(),1,false);
        assertTrue(b.getEpoch()>a.getEpoch());assertEquals("lease_perdido",servico.liberar(a.getIdLease(),a.getEpoch()).getSituacao());
        assertTrue(servico.ler().isOcupada());assertEquals(1,servico.ler().getRevisao());
        autenticar(8);assertEquals("lease_perdido",servico.liberar(b.getIdLease(),b.getEpoch()).getSituacao());
        autenticar(7);assertTrue(servico.ler().isOcupada());
    }

    @Test void isoladoPelaContaAutenticadaEGetNaoRevelaToken()throws Exception{
        var a=servico.assumir(UUID.randomUUID(),0,false);
        servico.salvar(UUID.randomUUID(),0,1,a.getIdLease(),a.getEpoch(),snapshot());
        assertFalse(json.valueToTree(servico.ler()).has("idLease"));
        autenticar(8);
        assertEquals(0,servico.ler().getRevisao());
        var b=servico.assumir(UUID.randomUUID(),0,false);
        assertEquals("lease_perdido",servico.salvar(UUID.randomUUID(),0,1,a.getIdLease(),a.getEpoch(),snapshot()).getSituacao());
        assertEquals("salvo",servico.salvar(UUID.randomUUID(),0,1,b.getIdLease(),b.getEpoch(),snapshot()).getSituacao());
        assertEquals(2,registros.size());
        verify(auth,atLeastOnce()).exigir(Modulo.GAMES,Acao.LEITURA);
        verify(auth,atLeastOnce()).exigir(Modulo.GAMES,Acao.ESCRITA);
    }

    @Test void contratoRejeitaEconomiaScoreEQualquerCampoDesconhecido()throws Exception{
        for(String proibido:List.of("moedas","diamantes","itens","xp","pontuacao","ranking","inventario")){
            var s=snapshot();s.put(proibido,99);
            assertThrows(EntradaInvalidaException.class,()->WilddrawSaveContrato.validar(json,1,0,UUID.randomUUID(),s));
        }
        var aninhado=snapshot();((ObjectNode)aninhado.get("campanhaLocal")).put("moedas",9);
        assertThrows(EntradaInvalidaException.class,()->WilddrawSaveContrato.validar(json,1,0,UUID.randomUUID(),aninhado));
        assertThrows(EntradaInvalidaException.class,()->WilddrawSaveContrato.validar(json,2,0,UUID.randomUUID(),snapshot()));
    }

    @Test void checkpointPrefixoNaoPodeInjetarVidaOuResultado()throws Exception{
        var s=snapshot();
        s.set("checkpointLocal",json.readTree("{\"contrato\":\"wilddraw-campanha-checkpoint-v1\",\"versaoMotor\":\"motor-v1\","
                + "\"idPartida\":\""+UUID.randomUUID()+"\",\"modo\":\"expedicao\",\"raiz\":99,\"capitulo\":1,\"bioma\":\"jardim\","
                + "\"semente\":1,\"sementeCombate\":2,\"quadros\":[[60,0,0,0,null]]}"));
        assertDoesNotThrow(()->WilddrawSaveContrato.validar(json,1,0,UUID.randomUUID(),s));
        var cp=(ObjectNode)s.get("checkpointLocal");cp.put("hp",9999);
        assertThrows(EntradaInvalidaException.class,()->WilddrawSaveContrato.validar(json,1,0,UUID.randomUUID(),s));
        cp.remove("hp");cp.put("raiz",100);
        assertThrows(EntradaInvalidaException.class,()->WilddrawSaveContrato.validar(json,1,0,UUID.randomUUID(),s));
    }

    @Test void hashCanonicoIndependeDaOrdemDasChaves()throws Exception{
        var a=snapshot();var b=json.createObjectNode();
        List<String> keys=new ArrayList<>();a.propertyNames().iterator().forEachRemaining(keys::add);Collections.reverse(keys);
        keys.forEach(k->b.set(k,a.get(k)));
        assertArrayEquals(WilddrawSaveContrato.validar(json,1,0,UUID.randomUUID(),a),
                WilddrawSaveContrato.validar(json,1,0,UUID.randomUUID(),b));
    }

    private ObjectNode snapshot()throws Exception{
        return (ObjectNode)json.readTree("{\"preferencias\":{\"biotipo\":\"equilibrado\","
                + "\"camera\":{\"zoom\":1,\"cinematica\":true},"
                + "\"som\":{\"efeitosAtivos\":false,\"volumeEfeitos\":65,\"musicaAtiva\":false,\"volumeMusica\":50,\"vibracao\":100},"
                + "\"avisos\":{\"progresso\":false,\"conquistas\":false,\"contratos\":false}},"
                + "\"campanhaLocal\":{\"raiz\":99,\"capitulo\":1,\"bioma\":\"jardim\",\"historico\":[{\"raiz\":99,\"capitulo\":1,\"bioma\":\"jardim\"}]},"
                + "\"descobertas\":{\"biomas\":[\"jardim\"],\"mobs\":[],\"poderes\":[]},"
                + "\"diario\":{\"origem\":\"vigia\",\"arcosLidos\":[],\"pistas\":[],\"decisoes\":{}},\"checkpointLocal\":null}");
    }
    private void autenticar(long u){
        var usuario=new UsuarioAutenticado(u,null,null,null,0,INICIO);
        when(auth.exigir(Modulo.GAMES,Acao.LEITURA)).thenReturn(usuario);
        when(auth.exigir(Modulo.GAMES,Acao.ESCRITA)).thenReturn(usuario);
    }
    private static String chave(long u,UUID id){return u+":"+id;}
    private static final class Relogio extends Clock{
        Instant agora=INICIO;
        @Override public ZoneId getZone(){return ZoneOffset.UTC;}
        @Override public Clock withZone(ZoneId z){return this;}
        @Override public Instant instant(){return agora;}
    }
}
