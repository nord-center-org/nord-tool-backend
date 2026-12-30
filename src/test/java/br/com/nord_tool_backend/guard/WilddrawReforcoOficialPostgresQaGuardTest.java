package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.*;
import br.com.nord_tool_backend.security.*;
import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named="WILDDRAW_REFORCO_QA",matches="true")
/** Guarda opt-in de fronteira transacional: autoridade, isolamento ou idempotência em PostgreSQL descartável. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawReforcoOficialPostgresQaGuardTest {
    @Test void reforcoTemPosseCustoNivelReciboEIsolamento()throws Exception{
        var ds=new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:55476/wilddraw_reforco_qa","qa_wilddraw","");var jdbc=new JdbcTemplate(ds);
        assertEquals("wilddraw_reforco_qa",jdbc.queryForObject("SELECT current_database()",String.class));
        assertTrue(jdbc.queryForObject("SHOW data_directory",String.class).replace('\\','/').endsWith("/nord-work/wd-save-q106-db-20261228/cluster"));
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_campanha",Long.class));
        var named=new NamedParameterJdbcTemplate(ds);var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));var json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
        var saves=new WilddrawSaveDados(named);var dados=new WilddrawEconomiaDados(named);var progresso=new WilddrawEconomiaProgressaoDados(named,json);
        var catalogo=new WilddrawCatalogoEconomiaV3(json,"scripts/wilddraw-catalogo-economia-v3.json");var reforco=new WilddrawReforcoOficialDados(named);
        var clock=Clock.fixed(Instant.parse("2026-12-28T15:00:00Z"),ZoneOffset.UTC);
        var s=new WilddrawReforcoOficialServico(auth(7),saves,dados,progresso,reforco,catalogo,tx,clock);
        var outro=new WilddrawReforcoOficialServico(auth(8),saves,dados,progresso,reforco,catalogo,tx,clock);
        var v=WilddrawReforcoOficialServico.VERSAO;var id="inicio:arco-freixo";
        tx.execute(st->{saves.bloquear(7);progresso.iniciar(7,99,clock.instant());dados.bloquearCarteira(7);assertTrue(dados.atualizarCarteira(7,0,new WilddrawEconomiaDados.Carteira(0,1500,20)));return null;});
        assertEquals(7,s.cotar().getItens().size());assertEquals(0,reforco.nivel(7,id));
        assertThrows(EntradaInvalidaException.class,()->outro.executar(UUID.randomUUID(),v,id,"MOEDAS",0,0));
        assertThrows(EntradaInvalidaException.class,()->s.executar(UUID.randomUUID(),v,"inexistente","MOEDAS",0,0));
        assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,id,"MOEDAS",1,0));
        UUID op=UUID.randomUUID();var pool=Executors.newFixedThreadPool(2);try{
            var start=new CountDownLatch(1);Callable<WilddrawReforcoOficialServico.Recibo>w=()->{start.await();return s.executar(op,v,id,"MOEDAS",0,0);};
            var a=pool.submit(w);var b=pool.submit(w);start.countDown();var r=a.get(20,TimeUnit.SECONDS);var rr=b.get(20,TimeUnit.SECONDS);
            assertEquals(1420,r.getMoedas());assertEquals(80,r.getPreco());assertEquals(1,r.getNivel());assertNotEquals(r.isIdempotente(),rr.isIdempotente());
        }finally{pool.shutdownNow();}
        assertEquals(1420,s.consultar(op).getMoedas());assertNull(outro.consultar(op));
        assertThrows(ConflitoException.class,()->s.executar(op,v,id,"DIAMANTES",0,0));
        var r2=s.executar(UUID.randomUUID(),v,id,"DIAMANTES",1,1);assertEquals(16,r2.getDiamantes());assertEquals(1420,r2.getMoedas());assertEquals(2,r2.getNivel());
        UUID abandonado=UUID.randomUUID();assertTrue(s.abandonar(abandonado,v,id,"MOEDAS",2,2).isAbandonada());assertThrows(ConflitoException.class,()->s.executar(abandonado,v,id,"MOEDAS",2,2));
        var r3=s.executar(UUID.randomUUID(),v,id,"MOEDAS",2,2);assertEquals(1190,r3.getMoedas());
        var r4=s.executar(UUID.randomUUID(),v,id,"MOEDAS",3,3);assertEquals(830,r4.getMoedas());
        var r5=s.executar(UUID.randomUUID(),v,id,"DIAMANTES",4,4);assertEquals(9,r5.getDiamantes());assertEquals(830,r5.getMoedas());assertEquals(5,reforco.nivel(7,id));
        // Carga congelada pela posse real: nenhum bonus numerico vindo do jogador.
        var carga=tx.execute(st->{saves.bloquear(7);progresso.campanha(7,true).orElseThrow();return reforco.carga(7,catalogo);});
        assertEquals(5,carga.get("arco").getNivel());assertEquals("arco-freixo",carga.get("arco").getFicha());assertEquals(Collections.singletonList(null),carga.get("arco").getGemas());
        assertEquals(0,carga.get("manto").getNivel());assertEquals(List.of(),carga.get("manto").getGemas());
        assertThrows(EntradaInvalidaException.class,()->s.executar(UUID.randomUUID(),v,id,"MOEDAS",5,5));assertEquals(5,s.cotar().getRevisaoCarteira());
        // Uma peca comprada (nao inicial) reforcada nao pode ser destruida por endpoints legados.
        var catV2=new WilddrawCatalogoEconomiaV2(json,"scripts/wilddraw-catalogo-economia-v2.json");
        var loja=new WilddrawLojaOficialServico(auth(7),saves,dados,progresso,new WilddrawLojaOficialDados(named),catV2,tx,clock,true);
        var compra=loja.comprar(UUID.randomUUID(),"loja-base-v1",LocalDate.parse("2026-12-28"),"manto-viajante",5);
        var idComprado=compra.getItem();
        var descDados=new WilddrawDescarteOficialDados(named);
        var desc=new WilddrawDescarteOficialServico(auth(7),saves,dados,progresso,descDados,catV2,tx,clock);
        assertFalse(desc.cotar().getItens().stream().filter(i->i.getItem().equals(idComprado)).findFirst().orElseThrow().isProtegida());
        var reforcado=s.executar(UUID.randomUUID(),v,idComprado,"MOEDAS",0,6);
        assertEquals(7,reforcado.getRevisaoCarteira());
        assertTrue(desc.cotar().getItens().stream().filter(i->i.getItem().equals(idComprado)).findFirst().orElseThrow().isProtegida());
        assertThrows(ConflitoException.class,()->desc.executar(UUID.randomUUID(),"descarte-v1","VENDER",idComprado,7));
        assertThrows(ConflitoException.class,()->desc.executar(UUID.randomUUID(),"descarte-v1","DESMONTAR",idComprado,7));
        assertEquals(7,desc.cotar().getRevisaoCarteira());assertTrue(progresso.item(7,idComprado).isPresent());assertEquals(1,reforco.nivel(7,idComprado));
        var suspenso=new WilddrawReforcoOficialServico(auth(7),saves,dados,progresso,reforco,catalogo,tx,clock,false);
        assertFalse(suspenso.cotar().isLiberada());
        assertThrows(ConflitoException.class,()->suspenso.executar(UUID.randomUUID(),v,"inicio:manto-viajante","MOEDAS",0,7));
        assertTrue(suspenso.executar(reforcado.getOperacao(),v,idComprado,"MOEDAS",0,6).isIdempotente());
        assertEquals(reforcado.getNivel(),suspenso.consultar(reforcado.getOperacao()).getNivel());
        assertTrue(suspenso.abandonar(UUID.randomUUID(),v,"inicio:manto-viajante","MOEDAS",0,7).isAbandonada());
        assertEquals(7,dados.carteira(7).getRevisao());
        var ticket=UUID.randomUUID();tx.execute(st->{saves.bloquear(7);progresso.campanha(7,true).orElseThrow();dados.inserir(new WilddrawEconomiaDados.Partida(ticket,7,UUID.randomUUID(),1,UUID.randomUUID(),"campanha-loot-v2",99,102,"ABERTA",null),clock.instant());return null;});
        assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,"inicio:manto-viajante","MOEDAS",0,7));
        var regras=new WilddrawEconomiaRegraV3Dados(named,json);UUID idV3=UUID.randomUUID();
        // A tentativa V2 continua com seu proprio ticket; V3 tem tabela separada.
        tx.execute(st->{saves.bloquear(7);progresso.campanha(7,true).orElseThrow();assertTrue(dados.finalizar(7,ticket,"a".repeat(64),clock.instant()));
            dados.inserir(new WilddrawEconomiaDados.Partida(idV3,7,UUID.randomUUID(),1,UUID.randomUUID(),"campanha-aprimorada-v3",99,102,"ABERTA",null),clock.instant());
            regras.inserir(7,idV3,new WilddrawEconomiaRegraV3Dados.Regra(1,"jardim",false,carga,progresso.vagas(7)));return null;});
        assertEquals(carga,regras.regra(7,idV3).orElseThrow().getCarga());assertTrue(regras.regra(8,idV3).isEmpty());assertTrue(regras.regra(7,ticket).isEmpty());
        assertEquals(0,reforco.nivel(7,"inicio:manto-viajante"));assertEquals(0,outro.cotar().getMoedas());
    }
    private static AutorizacaoService auth(long id){var a=mock(AutorizacaoService.class);var u=new UsuarioAutenticado(id,null,null,null,0,Instant.now());when(a.exigir(Modulo.GAMES,Acao.LEITURA)).thenReturn(u);when(a.exigir(Modulo.GAMES,Acao.ESCRITA)).thenReturn(u);return a;}
}
