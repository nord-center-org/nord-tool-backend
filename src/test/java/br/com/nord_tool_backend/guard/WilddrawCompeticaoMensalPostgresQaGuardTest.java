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
class WilddrawCompeticaoMensalPostgresQaGuardTest {
    static final class Tempo extends Clock {
        Instant agora=Instant.parse("2027-01-15T12:00:00Z");
        public ZoneId getZone(){return ZoneOffset.UTC;}
        public Clock withZone(ZoneId z){return Clock.fixed(agora,z);}
        public Instant instant(){return agora;}
    }
    private static WilddrawCompeticaoV2ServiceImpl servico(long id,WilddrawCompeticaoDados dados,WilddrawEventoRepository cotas,TransactionTemplate tx,WilddrawReplayV2 replay,Tempo tempo,boolean tema){
        var auth=mock(AutorizacaoService.class);var u=new UsuarioAutenticado(id,null,null,null,0,tempo.instant());
        when(auth.exigir(Modulo.GAMES,Acao.LEITURA)).thenReturn(u);
        when(auth.exigir(Modulo.GAMES,Acao.ESCRITA)).thenReturn(u);
        return new WilddrawCompeticaoV2ServiceImpl(auth,dados,cotas,tx,replay,tempo,tema);
    }
    @Test void regraMensalFixaPorEdicaoReplaysReaisCotaRanking() throws Exception {
        String db=System.getenv("WILDDRAW_MENSAL_QA_DB");assertEquals("wilddraw_mensal_v22_qa2",db);
        var ds=new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:55476/"+db,"qa_wilddraw","");
        var jdbc=new JdbcTemplate(ds);
        assertEquals(db,jdbc.queryForObject("SELECT current_database()",String.class));
        assertTrue(jdbc.queryForObject("SHOW data_directory",String.class).replace('\\','/').endsWith("/nord-work/wd-save-q106-db-20261228/cluster"));
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_evento_tentativa",Long.class));
        var named=new NamedParameterJdbcTemplate(ds);var dados=new WilddrawCompeticaoDados(named);var cotas=new WilddrawEventoRepository(named);
        var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));var json=new ObjectMapper();
        JsonNode fixtures;try(var in=getClass().getResourceAsStream("/wilddraw-competicao-v22-calendario-fixtures.json")){assertNotNull(in);fixtures=json.readTree(in);}
        var replay=new WilddrawReplayV2(json,"node",Path.of("scripts"));var tempo=new Tempo();
        var tema=servico(7,dados,cotas,tx,replay,tempo,true);var legado=servico(8,dados,cotas,tx,replay,tempo,false);
        String janeiro="mensal-2027-01";
        var velho=legado.consultar(janeiro);assertEquals(3,velho.getParticoes().size());
        assertTrue(velho.getParticoes().stream().allMatch(p->p.getRegra().getVersaoMotor().equals(WilddrawCompeticaoV2ServiceImpl.MOTOR)));
        var novo=tema.consultar(janeiro);assertTrue(novo.getParticoes().stream().allMatch(p->p.getRegra().getVersaoMotor().equals(WilddrawCompeticaoV2ServiceImpl.MOTOR_MENSAL)));
        var f=fixtures.get(0);String part=f.get("particao").asText();
        var r=tema.iniciar(janeiro,part);assertEquals(part,r.getParticao());
        assertThrows(EntradaInvalidaException.class,()->legado.iniciar(janeiro,velho.getParticoes().get(0).getParticao()));
        var congelada=legado.consultar(janeiro);assertEquals(3,congelada.getParticoes().size());
        assertTrue(congelada.getParticoes().stream().allMatch(p->p.getRegra().getVersaoMotor().equals(WilddrawCompeticaoV2ServiceImpl.MOTOR_MENSAL)));
        var q=f.get("quadros");var id=r.getIdTentativa();var prefix=json.createArrayNode().add(q.get(0));tema.guardarPrefixo(id,UUID.randomUUID(),0,false,prefix);
        assertThrows(NaoEncontradoException.class,()->legado.prefixo(id));
        assertEquals(id,tema.iniciar(janeiro,part).getIdTentativa());
        var retomado=servico(7,dados,cotas,tx,replay,tempo,false);
        assertEquals(id,retomado.retomar(id,part).getIdTentativa());
        tempo.agora=tempo.agora.plusSeconds(35);retomado.guardarPrefixo(id,UUID.randomUUID(),1,true,q);
        int pontos=f.get("resultado").get("pontuacao").intValue();
        assertEquals(pontos,retomado.finalizar(id,q).getPontos());
        assertEquals(pontos,retomado.finalizar(id,q).getPontos());
        assertEquals(pontos,legado.consultar(janeiro).getParticoes().stream().filter(p->p.getParticao().equals(part)).findFirst().orElseThrow().getRanking().get(0).getPontos());
        // Other difficulty shares V2.2, account quota is still one per day.
        var outra=congelada.getParticoes().stream().filter(p->!p.getParticao().equals(part)).findFirst().orElseThrow();
        assertEquals(WilddrawCompeticaoV2ServiceImpl.MOTOR_MENSAL,legado.iniciar(janeiro,outra.getParticao()).getRegra().getVersaoMotor());
        assertThrows(ConflitoException.class,()->legado.iniciar(janeiro,part));
        // A new edition first provisioned by a V2.1 server stays V2.1 after rollout.
        tempo.agora=Instant.parse("2027-02-15T12:00:00Z");String fevereiro="mensal-2027-02";
        var proposta=legado.consultar(fevereiro).getParticoes().get(0);
        legado.iniciar(fevereiro,proposta.getParticao());
        assertTrue(tema.consultar(fevereiro).getParticoes().stream().allMatch(p->p.getRegra().getVersaoMotor().equals(WilddrawCompeticaoV2ServiceImpl.MOTOR)));
        assertEquals(1L,jdbc.queryForObject("SELECT count(DISTINCT cd_versao_motor) FROM wilddraw_competicao_regra WHERE cd_edicao=?",Long.class,fevereiro));
        assertEquals(1L,jdbc.queryForObject("SELECT count(DISTINCT cd_versao_motor) FROM wilddraw_competicao_regra WHERE cd_edicao=?",Long.class,janeiro));
        tempo.agora=Instant.parse("2027-06-20T12:00:00Z");
        assertTrue(tema.consultar("festival-junino-2027").getParticoes().stream().allMatch(p->p.getRegra().getVersaoMotor().equals(WilddrawCompeticaoV2ServiceImpl.MOTOR)));
    }
}
