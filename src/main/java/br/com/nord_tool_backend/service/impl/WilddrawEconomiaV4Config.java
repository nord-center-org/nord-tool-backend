package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.repository.WilddrawEventoRepository;
import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;

@Configuration(proxyBeanMethods=false)
@ConditionalOnProperty(name={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada","wilddraw.progressao-v3.habilitada","wilddraw.competicao-v2.habilitada","wilddraw.progressao-v4.habilitada"},havingValue="true")
class WilddrawEconomiaV4Config {
    @Bean WilddrawReliquiaOficialDados wilddrawReliquiaOficialDados(NamedParameterJdbcTemplate jdbc){return new WilddrawReliquiaOficialDados(jdbc);}
    @Bean WilddrawReliquiaOficialServico wilddrawReliquiaOficialServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados economia,WilddrawReliquiaOficialDados dados,WilddrawCompeticaoDados competicao,WilddrawEventoRepository cotas,TransactionTemplate tx){
        return new WilddrawReliquiaOficialServico(auth,saves,economia,dados,competicao,cotas,tx,Clock.systemUTC());
    }
    @Bean WilddrawReplayEconomiaV4Client wilddrawReplayV4(ObjectMapper json,WilddrawCatalogoEconomiaV3 catalogo,
            @Value("${WILDDRAW_NODE_BIN:node}") String node,
            @Value("${WILDDRAW_ECONOMIA_V4_REPLAY_SCRIPT:scripts/wilddraw-campanha-economia-v4-replay.cjs}") String script){
        return new WilddrawReplayEconomiaV4Client(json,node,script,catalogo);
    }
    @Bean WilddrawEconomiaProgressaoV4Servico wilddrawProgressaoV4(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,WilddrawEconomiaProgressaoDados progresso,WilddrawReplayEconomiaV4Client replay,WilddrawCatalogoEconomiaV3 catalogo,WilddrawReliquiaOficialDados reliquias,NamedParameterJdbcTemplate jdbc,TransactionTemplate tx,ObjectMapper json){
        return new WilddrawEconomiaProgressaoV4Servico(auth,saves,dados,progresso,replay,new WilddrawEconomiaRegraV3Dados(jdbc,json),new WilddrawReforcoOficialDados(jdbc),catalogo,reliquias,tx,json,Clock.systemUTC());
    }
}
