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
class WilddrawCompeticaoV2PostgresQaGuardTest {
    static final class Tempo extends Clock {
        Instant agora=Instant.parse("2026-12-29T02:55:00Z");
        public ZoneId getZone(){return ZoneOffset.UTC;}
        public Clock withZone(ZoneId z){return Clock.fixed(agora,z);}
        public Instant instant(){return agora;}
        void avancar(long segundos){agora=agora.plusSeconds(segundos);}
    }
    private static WilddrawCompeticaoV2ServiceImpl servico(long id,WilddrawCompeticaoDados dados,WilddrawEventoRepository cotas,TransactionTemplate tx,WilddrawReplayV2 replay,Tempo tempo){
        var auth=mock(AutorizacaoService.class);
        var u=new UsuarioAutenticado(id,null,null,null,0,tempo.instant());
        when(auth.exigir(Modulo.GAMES,Acao.LEITURA)).thenReturn(u);
        when(auth.exigir(Modulo.GAMES,Acao.ESCRITA)).thenReturn(u);
        return new WilddrawCompeticaoV2ServiceImpl(auth,dados,cotas,tx,replay,tempo);
    }
    @Test void replayRealPrefixoPrivadoCotaRankingPremio() throws Exception {
        String db=System.getenv().getOrDefault("WILDDRAW_COMPETICAO_QA_DB","wilddraw_competicao_v2_qa2");
        assertTrue(Set.of("wilddraw_competicao_v2_qa2","wilddraw_competicao_integrada_qa","wilddraw_competicao_integrada_qa2","wilddraw_competicao_cqrs_qa").contains(db));
        var ds=new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:55476/"+db,"qa_wilddraw","");
        var jdbc=new JdbcTemplate(ds);
        assertEquals(db,jdbc.queryForObject("SELECT current_database()",String.class));
        assertTrue(jdbc.queryForObject("SHOW data_directory",String.class).replace('\\','/').endsWith("/nord-work/wd-save-q106-db-20261228/cluster"));
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_evento_tentativa",Long.class));
        var named=new NamedParameterJdbcTemplate(ds);
        var dados=new WilddrawCompeticaoDados(named);var cotas=new WilddrawEventoRepository(named);
        var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
        var json=new ObjectMapper();
        JsonNode fixtures;try(var in=getClass().getResourceAsStream("/wilddraw-competicao-v2-calendario-fixtures.json")){assertNotNull(in);fixtures=json.readTree(in);}
        var replay=new WilddrawReplayV2(json,"node",Path.of("scripts"));
        var tempo=new Tempo();
        var a=servico(7,dados,cotas,tx,replay,tempo);
        var b=servico(8,dados,cotas,tx,replay,tempo);
        String edicao="mensal-2026-12";
        assertEquals(3,a.consultar(edicao).getParticoes().size());
        assertFalse(a.consultar(edicao).isUsouHoje());
        var f=fixtures.get(0);String part=f.get("particao").asText(),medio=fixtures.get(1).get("particao").asText();
        var r=a.iniciar(edicao,part);var id=r.getIdTentativa();assertEquals(part,r.getParticao());
        assertTrue(a.consultar(edicao).isUsouHoje());assertThrows(ConflitoException.class,()->a.iniciar(edicao,medio));
        assertThrows(NaoEncontradoException.class,()->b.prefixo(id));
        assertThrows(ConflitoException.class,()->a.retomar(id,medio));
        assertFalse(cotas.iniciar(edicao,7,WilddrawCompeticaoRegra.diaBrasilia(tempo.instant()),UUID.randomUUID(),tempo.instant()));
        var q=f.get("quadros");var prefix=json.createArrayNode().add(q.get(0));var op=UUID.randomUUID();
        assertNull(a.prefixo(id));
        var v=(WilddrawCompeticaoTentativas.PrefixoVisao)a.guardarPrefixo(id,op,0,false,prefix);
        assertEquals(1,v.getRevisao());assertEquals(v,a.guardarPrefixo(id,op,0,false,prefix));
        assertThrows(ConflitoException.class,()->a.guardarPrefixo(id,UUID.randomUUID(),0,false,prefix));
        assertThrows(ConflitoException.class,()->a.finalizar(id,q));
        tempo.avancar(360); // atravessa meia-noite de Brasilia; tentativa ainda em voo
        assertEquals(id,a.retomar(id,part).getIdTentativa());assertEquals(id,a.consultar(edicao).getReserva().getIdTentativa());
        assertThrows(ConflitoException.class,()->a.iniciar(edicao,medio));
        var terminal=(WilddrawCompeticaoTentativas.PrefixoVisao)a.guardarPrefixo(id,UUID.randomUUID(),1,true,q);
        assertEquals(f.get("ticks").intValue(),terminal.getTicks());
        assertThrows(ConflitoException.class,()->a.finalizar(id,prefix));
        int pontos=f.get("resultado").get("pontuacao").intValue();
        assertEquals(pontos,a.finalizar(id,q).getPontos());assertEquals(pontos,a.finalizar(id,q).getPontos());
        assertTrue(cotas.tentativa(id,7).isEmpty());assertTrue(cotas.ranking(edicao,100).isEmpty());
        var f2=fixtures.get(1);var rb=b.iniciar(edicao,medio);tempo.avancar(120);
        b.guardarPrefixo(rb.getIdTentativa(),UUID.randomUUID(),0,true,f2.get("quadros"));
        assertEquals(f2.get("resultado").get("pontuacao").intValue(),b.finalizar(rb.getIdTentativa(),f2.get("quadros")).getPontos());
        assertEquals(1,a.consultar(edicao).getParticoes().stream().filter(p->p.getParticao().equals(part)).findFirst().orElseThrow().getRanking().size());
        assertEquals(1,a.consultar(edicao).getParticoes().stream().filter(p->p.getParticao().equals(medio)).findFirst().orElseThrow().getRanking().size());
        assertEquals(2L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_competicao_prefixo",Long.class));
        tempo.agora=Instant.parse("2027-01-01T03:01:00Z");
        assertFalse(a.consultar(edicao).isEdicaoAtiva());
        assertTrue(a.consultar(edicao).getMeusPremios().isEmpty());
        a.apurarPendentes();
        a.apurarPendentes(); // fechamento idempotente sob o mesmo bloqueio
        assertEquals(2,a.consultar(edicao).getMeusPremios().size()); // first + verified participation
        assertEquals(1,b.consultar(edicao).getMeusPremios().size()); // first; below minimum
        assertEquals(3L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_competicao_premio",Long.class));
    }
}
