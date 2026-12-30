package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.wilddraw.WilddrawDescarteOficialCatalogo;

import br.com.nord_tool_backend.exception.*;
import br.com.nord_tool_backend.security.*;
import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named="WILDDRAW_COMERCIO_QA",matches="true")
/** Guarda opt-in de fronteira transacional: autoridade, isolamento ou idempotência em PostgreSQL descartável. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawComercioOficialPostgresQaGuardTest {
    @Test void mercadoPermutaConcorrenciaTaxasEIdentidadeConsumida() throws Exception {
        boolean release="true".equals(System.getenv("WILDDRAW_RELEASE_QA"));
        String banco=release?"wd_release_comercio":"wilddraw_comercio_qa2";
        var ds=new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:"+(release?"55479/"+banco+"?currentSchema=nord_tool":"55476/"+banco),"qa_wilddraw","");
        var jdbc=new JdbcTemplate(ds);
        assertEquals(banco,jdbc.queryForObject("SELECT current_database()",String.class));
        assertTrue(jdbc.queryForObject("SHOW data_directory",String.class).replace('\\','/').endsWith(release?"/nord-work/wilddraw-release-db-20261230/cluster":"/nord-work/wd-save-q106-db-20261228/cluster"));
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_campanha",Long.class));
        var named=new NamedParameterJdbcTemplate(ds);var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));var json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
        var saves=new WilddrawSaveDados(named);var dados=new WilddrawEconomiaDados(named);var progresso=new WilddrawEconomiaProgressaoDados(named,json);
        var cat=new WilddrawCatalogoEconomiaV2(json,"scripts/wilddraw-catalogo-economia-v2.json");
        var clock=Clock.fixed(Instant.parse("2026-12-29T15:00:00Z"),ZoneOffset.UTC);var dia=LocalDate.parse("2026-12-29");
        var lojas=new HashMap<Long,WilddrawLojaOficialServico>();var mercado=new HashMap<Long,WilddrawComercioOficialServico>();
        tools.jackson.databind.JsonNode replays;
        try(var in=getClass().getResourceAsStream("/wilddraw-comercio-replays.json")){assertNotNull(in);replays=json.readTree(in);}
        // Somente uma prova terminal de gameplay validada pelo motor autoriza o saldo dos tres jogadores QA.
        for(long u:List.of(7L,8L,9L)){
            var a=auth(u,clock);var lease=new WilddrawSaveServico(a,saves,tx,json,clock).assumir(UUID.randomUUID(),0,false);
            var replay=new WilddrawReplayEconomiaV2Client(json,"node","scripts/wilddraw-campanha-economia-v2-replay.cjs");
            var base=new WilddrawEconomiaServico(a,saves,dados,new WilddrawReplayEconomiaClient(json,"node","scripts/wilddraw-campanha-economia-replay.cjs"),tx,json,clock);
            var v2=new WilddrawEconomiaProgressaoServico(a,saves,dados,progresso,replay,tx,json,clock);
            UUID id=UUID.fromString("12345678-90ab-cdef-1234-567890ab000"+u);
            var quadros=replays.get((int)u-7).get("quadros");
            tx.execute(st->{saves.bloquear(u);progresso.iniciar(u,99,clock.instant());
                dados.inserir(new WilddrawEconomiaDados.Partida(id,u,UUID.randomUUID(),lease.getEpoch(),lease.getIdLease(),WilddrawReplayEconomiaV2Client.VERSAO,99,102,"ABERTA",null),clock.instant());
                progresso.inserirRegra(u,id,new WilddrawEconomiaProgressaoDados.Regra(1,"jardim",false,progresso.carga(u),progresso.vagas(u)));return null;});
            base.guardarPrefixo(id,lease.getIdLease(),lease.getEpoch(),UUID.randomUUID(),0,true,quadros);
            assertEquals(1,v2.liquidar(id,lease.getIdLease(),lease.getEpoch(),quadros).getRevisaoCarteira());
            assertTrue(dados.carteira(u).getMoedas()>400);
            lojas.put(u,new WilddrawLojaOficialServico(a,saves,dados,progresso,new WilddrawLojaOficialDados(named),cat,tx,clock));
            mercado.put(u,new WilddrawComercioOficialServico(a,saves,dados,progresso,named,tx,clock));
        }
        var v=mercado.get(7L);var b=mercado.get(8L);var c=mercado.get(9L);
        var arco=lojas.get(7L).comprar(UUID.randomUUID(),WilddrawLojaOficialServico.VERSAO,dia,"arco-freixo",dados.carteira(7).getRevisao()).getItem();
        var capuz=lojas.get(7L).comprar(UUID.randomUUID(),WilddrawLojaOficialServico.VERSAO,dia,"capuz-linho",dados.carteira(7).getRevisao()).getItem();
        var bota=lojas.get(8L).comprar(UUID.randomUUID(),WilddrawLojaOficialServico.VERSAO,dia,"botas-vereda",dados.carteira(8).getRevisao()).getItem();
        assertThrows(ConflitoException.class,()->v.publicar(UUID.randomUUID(),"inicio:arco-freixo","MERCADO",50,null));
        assertThrows(ConflitoException.class,()->v.publicar(UUID.randomUUID(),arco,"MERCADO",1,null));
        // Favorite and equipped duplicates are never eligible, even if a buyer knows their IDs.
        var descarte=new WilddrawDescarteOficialDados(named);
        tx.execute(st->{saves.bloquear(7);descarte.favoritar(7,arco,true);return null;});
        assertThrows(ConflitoException.class,()->v.publicar(UUID.randomUUID(),arco,"MERCADO",50,null));
        tx.execute(st->{saves.bloquear(7);descarte.favoritar(7,arco,false);return null;});
        assertTrue(v.cotar().getItens().stream().anyMatch(i->i.getItem().equals(arco)));
        var op=UUID.randomUUID();var oferta=v.publicar(op,arco,"MERCADO",50,null);
        assertEquals(oferta.getId(),v.publicar(op,arco,"MERCADO",50,null).getId());
        assertThrows(ConflitoException.class,()->v.publicar(op,arco,"MERCADO",51,null));
        assertNull(b.consultar(oferta.getId()).getItem());
        assertEquals(1,b.cotar().getMercado().size());
        assertThrows(EntradaInvalidaException.class,()->b.cancelar(oferta.getId()));
        assertThrows(ConflitoException.class,()->v.aceitar(UUID.randomUUID(),oferta.getId(),dados.carteira(7).getRevisao(),null));
        var reserva=new WilddrawSalaReserva(named,tx);UUID sala=UUID.randomUUID();reserva.reservar(7,sala,clock.instant());
        assertFalse(v.cotar().isLiberada());
        var saldoTrava=dados.carteira(8);
        assertThrows(ConflitoException.class,()->b.aceitar(UUID.randomUUID(),oferta.getId(),saldoTrava.getRevisao(),null));
        assertEquals(saldoTrava,dados.carteira(8));reserva.liberar(7,sala);
        var antesV=dados.carteira(7);var antesB=dados.carteira(8);var antesC=dados.carteira(9);
        UUID compraB=UUID.randomUUID(),compraC=UUID.randomUUID();
        var pool=Executors.newFixedThreadPool(2);WilddrawComercioOficialServico.Recibo rb,rc;
        try{
            var start=new CountDownLatch(1);
            var f=pool.submit(()->{start.await();try{return b.aceitar(compraB,oferta.getId(),antesB.getRevisao(),null);}catch(ConflitoException e){return null;}});
            var g=pool.submit(()->{start.await();try{return c.aceitar(compraC,oferta.getId(),antesC.getRevisao(),null);}catch(ConflitoException e){return null;}});
            start.countDown();rb=f.get(30,TimeUnit.SECONDS);rc=g.get(30,TimeUnit.SECONDS);
        }finally{pool.shutdownNow();}
        assertNotEquals(rb!=null,rc!=null);long ganhador=rb!=null?8:9;var r=rb!=null?rb:rc;var antes=rb!=null?antesB:antesC;
        assertEquals(antesV.getMoedas()+48,dados.carteira(7).getMoedas());
        assertEquals(antes.getMoedas()-50,dados.carteira(ganhador).getMoedas());
        assertEquals(antesV.getRevisao()+1,dados.carteira(7).getRevisao());
        assertEquals(antes.getRevisao()+1,dados.carteira(ganhador).getRevisao());
        assertEquals("COMERCIO",progresso.item(ganhador,r.getItemRecebido()).orElseThrow().getOrigem());
        assertTrue(progresso.item(7,arco).isEmpty());
        assertTrue(mercado.get(ganhador).aceitar(rb!=null?compraB:compraC,oferta.getId(),antes.getRevisao(),null).isIdempotente());
        assertEquals(1,mercado.get(ganhador).historico().size());assertEquals(0,mercado.get(ganhador==8?9L:8L).historico().size());
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("INSERT INTO wilddraw_economia_item(id_usuario,cd_item,cd_ficha,cd_origem,cd_local,dh_criacao) VALUES(7,?,'arco-freixo','COMPRA','BOLSA',now())",arco));
        // Q56: a unidade recebida por comércio também pode ser vendida ao NPC oficial.
        var npcG=new WilddrawDescarteOficialServico(auth(ganhador,clock),saves,dados,progresso,new WilddrawDescarteOficialDados(named),cat,tx,clock);
        var saldoG=dados.carteira(ganhador);
        var venda=npcG.executar(UUID.randomUUID(),WilddrawDescarteOficialServico.VERSAO,"VENDER",r.getItemRecebido(),saldoG.getRevisao());
        assertEquals(saldoG.getMoedas()+WilddrawDescarteOficialCatalogo.credito("arco-freixo"),venda.getMoedas());
        assertTrue(progresso.item(ganhador,r.getItemRecebido()).isEmpty());
        var direta=v.publicar(UUID.randomUUID(),capuz,"DIRETO",0,"botas-vereda");
        assertTrue(b.cotar().getMercado().stream().noneMatch(x->x.getId().equals(direta.getId())));
        assertNull(b.consultar(direta.getId()).getItem());
        var refV=dados.carteira(7);var refB=dados.carteira(8);
        var troca=b.aceitar(UUID.randomUUID(),direta.getId(),refB.getRevisao(),bota);
        assertEquals("capuz-linho",progresso.item(8,troca.getItemRecebido()).orElseThrow().getFicha());
        assertEquals("botas-vereda",progresso.item(7,"troca:"+direta.getId()+":b").orElseThrow().getFicha());
        assertEquals(refV.getMoedas()-WilddrawComercioOficialServico.taxaPermuta("capuz-linho"),dados.carteira(7).getMoedas());
        assertEquals(refB.getMoedas()-WilddrawComercioOficialServico.taxaPermuta("botas-vereda"),dados.carteira(8).getMoedas());
        assertTrue(progresso.item(8,bota).isEmpty());
        assertEquals(2L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_comercio_recibo",Long.class));
        assertEquals(3L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_comercio_consumido",Long.class));
        assertEquals(2,v.historico().size());
        // E também desmontada, com material real e sem recriar a identidade transferida.
        var npcV=new WilddrawDescarteOficialServico(auth(7,clock),saves,dados,progresso,new WilddrawDescarteOficialDados(named),cat,tx,clock);
        var idB="troca:"+direta.getId()+":b";
        var reciclagem=npcV.executar(UUID.randomUUID(),WilddrawDescarteOficialServico.VERSAO,"DESMONTAR",idB,dados.carteira(7).getRevisao());
        assertEquals("sucata-comum",reciclagem.getMaterial());assertTrue(progresso.item(7,idB).isEmpty());
    }
    private static AutorizacaoService auth(long id,Clock c){var a=mock(AutorizacaoService.class);var u=new UsuarioAutenticado(id,null,null,null,0,c.instant());when(a.exigir(Modulo.GAMES,Acao.LEITURA)).thenReturn(u);when(a.exigir(Modulo.GAMES,Acao.ESCRITA)).thenReturn(u);return a;}
}
