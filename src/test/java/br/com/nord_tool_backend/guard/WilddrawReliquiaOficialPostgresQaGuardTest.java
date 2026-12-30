package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.*;
import br.com.nord_tool_backend.repository.WilddrawEventoRepository;
import br.com.nord_tool_backend.security.*;
import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named="WILDDRAW_ISOLATED_QA",matches="true")
/** Guarda opt-in de fronteira transacional: autoridade, isolamento ou idempotência em PostgreSQL descartável. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawReliquiaOficialPostgresQaGuardTest {
    static final class Tempo extends Clock {
        Instant agora=Instant.parse("2026-12-29T10:00:00Z");
        public ZoneId getZone(){return ZoneOffset.UTC;}
        public Clock withZone(ZoneId z){return Clock.fixed(agora,z);}
        public Instant instant(){return agora;}
        void avancar(long segundos){agora=agora.plusSeconds(segundos);}
    }
    private static AutorizacaoService auth(long id,Clock c){
        var a=mock(AutorizacaoService.class);var u=new UsuarioAutenticado(id,null,null,null,0,c.instant());
        when(a.exigir(Modulo.GAMES,Acao.LEITURA)).thenReturn(u);when(a.exigir(Modulo.GAMES,Acao.ESCRITA)).thenReturn(u);return a;
    }
    @Test void seisContasDoisEventosPremiosReaisEquipadosEReplayV4()throws Exception{
        String db=System.getenv().getOrDefault("WILDDRAW_RELIQUIA_QA_DB","wilddraw_reliquia_v4_qa3");
        assertTrue(Set.of("wilddraw_reliquia_v4_qa3","wilddraw_reliquia_cqrs_qa").contains(db));
        var ds=new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:55476/"+db,"qa_wilddraw","");
        var jdbc=new JdbcTemplate(ds);
        assertEquals(db,jdbc.queryForObject("SELECT current_database()",String.class));
        assertTrue(jdbc.queryForObject("SHOW data_directory",String.class).replace('\\','/').endsWith("/nord-work/wd-save-q106-db-20261228/cluster"));
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_competicao_premio",Long.class));
        var named=new NamedParameterJdbcTemplate(ds);var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
        var json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();var tempo=new Tempo();
        var dados=new WilddrawCompeticaoDados(named);var cotas=new WilddrawEventoRepository(named);
        var motor=new WilddrawReplayV2(json,"node",Path.of("scripts"));
        JsonNode fixtures;try(var in=getClass().getResourceAsStream("/wilddraw-competicao-v2-calendario-fixtures.json")){assertNotNull(in);fixtures=json.readTree(in);}
        for(int i:new int[]{0,3}){
            var f=fixtures.get(i);var edicao=f.get("regra").get("edicao").asText();var part=f.get("particao").asText();
            for(long u=7;u<=12;u++){
                var s=new WilddrawCompeticaoV2ServiceImpl(auth(u,tempo),dados,cotas,tx,motor,tempo);
                var t=s.iniciar(edicao,part);tempo.avancar(120);
                s.guardarPrefixo(t.getIdTentativa(),UUID.randomUUID(),0,true,f.get("quadros"));
                assertEquals(f.get("resultado").get("pontuacao").intValue(),s.finalizar(t.getIdTentativa(),f.get("quadros")).getPontos());
            }
        }
        tempo.agora=Instant.parse("2027-01-07T03:01:00Z");
        var saves=new WilddrawSaveDados(named);var economia=new WilddrawEconomiaDados(named);
        var reliquias=new WilddrawReliquiaOficialDados(named);var auth7=auth(7,tempo);var auth8=auth(8,tempo);
        var selecao=new WilddrawReliquiaOficialServico(auth7,saves,economia,reliquias,tx,tempo);
        var outro=new WilddrawReliquiaOficialServico(auth8,saves,economia,reliquias,tx,tempo);
        assertTrue(selecao.consultar().getPremios().isEmpty());
        var apuracao = new WilddrawCompeticaoPremiacao(dados,cotas,tx,tempo);
        for(String particao:dados.pendentes(tempo.instant())) apuracao.fechar(particao);
        var p=selecao.consultar().getPremios();assertEquals(3,p.size());
        assertEquals(3L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_competicao_premio p JOIN wilddraw_competicao_regra r USING(id_regra) WHERE p.cd_tipo='ranking' AND r.cd_edicao='mensal-2026-12'",Long.class));
        assertEquals(5L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_competicao_premio p JOIN wilddraw_competicao_regra r USING(id_regra) WHERE p.cd_tipo='ranking' AND r.cd_edicao='festival-lanternas-2026'",Long.class));
        assertEquals(6L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_competicao_premio WHERE cd_tipo='participacao'",Long.class));
        assertEquals(14L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_competicao_premio",Long.class));
        var premio=p.stream().filter(v->v.getEdicao().equals("mensal-2026-12")&&v.getTipo().equals("ranking")).findFirst().orElseThrow();
        assertEquals("lendaria",premio.getRaridade());assertEquals(1,premio.getPosicao());assertThrows(EntradaInvalidaException.class,()->outro.selecionar(premio.getId()));
        assertEquals(premio.getId(),selecao.selecionar(premio.getId()).getEquipada());
        assertEquals(premio.getId(),selecao.selecionar(premio.getId()).getEquipada());
        assertEquals(14L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_competicao_premio",Long.class));
        var pro=new WilddrawEconomiaProgressaoDados(named,json);var cat=new WilddrawCatalogoEconomiaV3(json,"scripts/wilddraw-catalogo-economia-v3.json");
        var regra=new WilddrawEconomiaRegraV3Dados(named,json);var ref=new WilddrawReforcoOficialDados(named);
        var replay4=new WilddrawReplayEconomiaV4Client(json,"node","scripts/wilddraw-campanha-economia-v4-replay.cjs",cat);
        var v4=new WilddrawEconomiaProgressaoV4Servico(auth7,saves,economia,pro,replay4,regra,ref,cat,reliquias,tx,json,tempo);
        var v2=new WilddrawEconomiaProgressaoServico(auth7,saves,economia,pro,new WilddrawReplayEconomiaV2Client(json,"node","scripts/wilddraw-campanha-economia-v2-replay.cjs"),tx,json,tempo);
        var v3=new WilddrawEconomiaProgressaoV3Servico(auth7,saves,economia,pro,new WilddrawReplayEconomiaV3Client(json,"node","scripts/wilddraw-campanha-economia-v3-replay.cjs",cat),regra,ref,cat,tx,json,tempo);
        var versoes=new WilddrawEconomiaVersoesServico(auth7,saves,economia,v2,v3,tx,true,v4,true);
        var recuperacao=new WilddrawEconomiaVersoesServico(auth7,saves,economia,v2,v3,tx,true,v4,false);
        var save=new WilddrawSaveServico(auth7,saves,tx,json,tempo);var lease=save.assumir(UUID.randomUUID(),0,false);
        var rnd=new java.security.SecureRandom(){private int n;@Override public int nextInt(){return n++%2==0?99:102;}};
        ReflectionTestUtils.setField(v4,"sorteio",rnd);
        var op=UUID.randomUUID();
        assertThrows(ConflitoException.class,()->recuperacao.emitir(op,lease.getIdLease(),lease.getEpoch(),1));
        var t=(WilddrawEconomiaProgressaoV4Servico.TicketV4)versoes.emitir(op,lease.getIdLease(),lease.getEpoch(),1);
        assertEquals(99,t.getRaiz());assertEquals(102,t.getSementeCombate());assertEquals(premio.getId(),t.getReliquia().getId());
        assertEquals(t,recuperacao.emitir(op,lease.getIdLease(),lease.getEpoch(),1));assertEquals(t,recuperacao.aberta());
        assertThrows(ConflitoException.class,()->selecao.selecionar(null));
        var regraReal=json.valueToTree(t);((tools.jackson.databind.node.ObjectNode)regraReal).remove(List.of("estado","epoch"));
        ((tools.jackson.databind.node.ObjectNode)regraReal).put("idPartida",t.getIdPartida().toString().replace("-",""));
        Path entrada=Files.createTempFile("wilddraw-q95-qa-",".json"),saida=Files.createTempFile("wilddraw-q95-qa-replay-",".json"),script=Files.createTempFile("wilddraw-q95-qa-record-",".cjs");
        JsonNode f;
        try{
            json.writeValue(entrada.toFile(),regraReal);
            try(var in=getClass().getResourceAsStream("/wilddraw-campanha-economia-v4-qa-record.cjs")){assertNotNull(in);Files.copy(in,script,StandardCopyOption.REPLACE_EXISTING);}
            var gerador=new ProcessBuilder("node","--max-old-space-size=128",script.toString())
                .redirectInput(entrada.toFile()).redirectOutput(saida.toFile()).redirectError(ProcessBuilder.Redirect.INHERIT).start();
            if(!gerador.waitFor(120,java.util.concurrent.TimeUnit.SECONDS)){gerador.destroyForcibly();fail("QA recorder timeout");}
            assertEquals(0,gerador.exitValue());f=json.readTree(saida.toFile());
        }finally{Files.deleteIfExists(entrada);Files.deleteIfExists(saida);Files.deleteIfExists(script);}
        var q=f.get("quadros");
        var base=new WilddrawEconomiaServico(auth7,saves,economia,new WilddrawReplayEconomiaClient(json,"node","scripts/wilddraw-campanha-economia-replay.cjs"),tx,json,tempo);
        base.guardarPrefixo(t.getIdPartida(),lease.getIdLease(),lease.getEpoch(),UUID.randomUUID(),0,true,q);
        var pago=(WilddrawEconomiaProgressaoV4Servico.LiquidacaoV2)recuperacao.liquidar(t.getIdPartida(),lease.getIdLease(),lease.getEpoch(),q);
        assertEquals(f.get("resultado").get("ticks").intValue(),pago.getResultado().get("ticks").intValue());
        assertEquals(f.get("resultado").get("moedas").intValue(),pago.getResultado().get("moedas").intValue());
        assertEquals(f.get("resultado").get("loot").size(),pago.getResultado().get("loot").size());
        assertTrue(v4.liquidar(t.getIdPartida(),lease.getIdLease(),lease.getEpoch(),q).isIdempotente());
        assertNull(selecao.selecionar(null).getEquipada());
        assertTrue(versoes.emitir(UUID.randomUUID(),lease.getIdLease(),lease.getEpoch(),1) instanceof WilddrawEconomiaProgressaoV3Servico.TicketV3);
    }
}
