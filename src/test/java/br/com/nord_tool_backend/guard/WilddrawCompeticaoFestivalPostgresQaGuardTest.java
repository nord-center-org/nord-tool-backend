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
import java.nio.file.*;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named="WILDDRAW_ISOLATED_QA",matches="true")
/** Guarda opt-in de fronteira transacional: autoridade, isolamento ou idempotência em PostgreSQL descartável. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawCompeticaoFestivalPostgresQaGuardTest {
    static final class Tempo extends Clock {
        Instant agora=Instant.parse("2026-06-20T12:00:00Z");
        public ZoneId getZone(){return ZoneOffset.UTC;}
        public Clock withZone(ZoneId z){return Clock.fixed(agora,z);}
        public Instant instant(){return agora;}
    }
    private static WilddrawCompeticaoV2ServiceImpl servico(long id,WilddrawCompeticaoDados dados,WilddrawEventoRepository cotas,TransactionTemplate tx,WilddrawReplayV2 replay,Tempo tempo,boolean tema){
        var auth=mock(AutorizacaoService.class);var u=new UsuarioAutenticado(id,null,null,null,0,tempo.instant());
        when(auth.exigir(Modulo.GAMES,Acao.LEITURA)).thenReturn(u);when(auth.exigir(Modulo.GAMES,Acao.ESCRITA)).thenReturn(u);
        return new WilddrawCompeticaoV2ServiceImpl(auth,dados,cotas,tx,replay,tempo,false,tema);
    }
    @Test void festivaisComMecanicasReaisVersoesFixasRankingSeparado() throws Exception {
        String db=System.getenv("WILDDRAW_FESTIVAL_QA_DB");assertEquals("wilddraw_festival_v23_qa",db);
        var ds=new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:55476/"+db,"qa_wilddraw","");
        var jdbc=new JdbcTemplate(ds);assertEquals(db,jdbc.queryForObject("SELECT current_database()",String.class));
        assertTrue(jdbc.queryForObject("SHOW data_directory",String.class).replace('\\','/').endsWith("/nord-work/wd-save-q106-db-20261228/cluster"));
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_evento_tentativa",Long.class));
        var named=new NamedParameterJdbcTemplate(ds);var dados=new WilddrawCompeticaoDados(named);var cotas=new WilddrawEventoRepository(named);
        var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));var json=new ObjectMapper();
        JsonNode fixtures;try(var in=getClass().getResourceAsStream("/wilddraw-competicao-v23-festival-fixtures.json")){assertNotNull(in);fixtures=json.readTree(in);}
        assertEquals(9,fixtures.size());var replay=new WilddrawReplayV2(json,"node",Path.of("scripts"));var tempo=new Tempo();
        int n=0;for(var f:fixtures){
            var edicao=f.path("regra").path("edicao").asText();
            tempo.agora=Instant.parse(edicao.contains("junino")?"2026-06-20T12:00:00Z":edicao.contains("aboboras")?"2026-10-29T12:00:00Z":"2026-12-29T12:00:00Z");
            long uid=7+n++%3;var novo=servico(uid,dados,cotas,tx,replay,tempo,true);var legado=servico(uid,dados,cotas,tx,replay,tempo,false);
            var v=novo.consultar(edicao);assertEquals(3,v.getParticoes().size());
            assertTrue(v.getParticoes().stream().allMatch(p->p.getTopRanking()==5&&p.getRegra().getVersaoMotor().equals(WilddrawCompeticaoV2ServiceImpl.MOTOR_FESTIVAL)));
            assertTrue(f.path("ativacoes").asInt()>0);String part=f.path("particao").asText();
            var r=novo.iniciar(edicao,part);assertEquals(part,r.getParticao());
            assertEquals(WilddrawCompeticaoV2ServiceImpl.MOTOR_FESTIVAL,legado.consultar(edicao).getParticoes().get(0).getRegra().getVersaoMotor());
            var id=r.getIdTentativa();var q=f.get("quadros");novo.guardarPrefixo(id,UUID.randomUUID(),0,false,json.createArrayNode().add(q.get(0)));
            assertEquals(id,legado.retomar(id,part).getIdTentativa());
            tempo.agora=tempo.agora.plusSeconds(10+f.path("ticks").asInt()/60);
            legado.guardarPrefixo(id,UUID.randomUUID(),1,true,q);
            int pontos=f.path("resultado").path("pontuacao").asInt();assertEquals(pontos,legado.finalizar(id,q).getPontos());
            assertEquals(pontos,legado.finalizar(id,q).getPontos());
            assertEquals(pontos,legado.consultar(edicao).getParticoes().stream().filter(p->p.getParticao().equals(part)).findFirst().orElseThrow().getRanking().get(0).getPontos());
            var outro=v.getParticoes().stream().filter(p->!p.getParticao().equals(part)).findFirst().orElseThrow();
            assertThrows(ConflitoException.class,()->novo.iniciar(edicao,outro.getParticao()));
        }
        tempo.agora=Instant.parse("2027-06-20T12:00:00Z");
        var novo=servico(7,dados,cotas,tx,replay,tempo,true);var legado=servico(8,dados,cotas,tx,replay,tempo,false);
        String edicao="festival-junino-2027";var antiga=legado.consultar(edicao).getParticoes().get(0);
        assertEquals(WilddrawCompeticaoV2ServiceImpl.MOTOR,antiga.getRegra().getVersaoMotor());
        legado.iniciar(edicao,antiga.getParticao());
        assertTrue(novo.consultar(edicao).getParticoes().stream().allMatch(p->p.getRegra().getVersaoMotor().equals(WilddrawCompeticaoV2ServiceImpl.MOTOR)));
        assertTrue(novo.consultar("mensal-2027-06").getParticoes().stream().allMatch(p->p.getRegra().getVersaoMotor().equals(WilddrawCompeticaoV2ServiceImpl.MOTOR)));
        assertEquals(1L,jdbc.queryForObject("SELECT count(DISTINCT cd_versao_motor) FROM wilddraw_competicao_regra WHERE cd_edicao=?",Long.class,edicao));
    }
}
