package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;

/** Apenas ambiente opt-in com migrações revisadas. Sem configuração, V2 não registra beans. */
@Configuration(proxyBeanMethods=false)
@ConditionalOnProperty(name={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada"},havingValue="true")
class WilddrawEconomiaV2Config {
    @Bean WilddrawEconomiaProgressaoDados wilddrawProgressaoDados(NamedParameterJdbcTemplate jdbc,ObjectMapper json){return new WilddrawEconomiaProgressaoDados(jdbc,json);}
    @Bean WilddrawReplayEconomiaV2Client wilddrawReplayV2(ObjectMapper json,@Value("${WILDDRAW_NODE_BIN:node}") String node,
        @Value("${WILDDRAW_ECONOMIA_V2_REPLAY_SCRIPT:scripts/wilddraw-campanha-economia-v2-replay.cjs}") String script){return new WilddrawReplayEconomiaV2Client(json,node,script);}
    @Bean WilddrawCatalogoEconomiaV2 wilddrawCatalogoV2(ObjectMapper json,@Value("${WILDDRAW_ECONOMIA_V2_CATALOGO:scripts/wilddraw-catalogo-economia-v2.json}") String caminho){return new WilddrawCatalogoEconomiaV2(json,caminho);}
    @Bean WilddrawEconomiaProgressaoServico wilddrawProgressaoServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,
        WilddrawEconomiaProgressaoDados progresso,WilddrawReplayEconomiaV2Client replay,TransactionTemplate tx,ObjectMapper json){
        return new WilddrawEconomiaProgressaoServico(auth,saves,dados,progresso,replay,tx,json,Clock.systemUTC());
    }
    @Bean @org.springframework.context.annotation.Primary WilddrawEconomiaEquipamentoServico wilddrawEquipamentoServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,
        WilddrawEconomiaProgressaoDados progresso,WilddrawCatalogoEconomiaV2 catalogo,TransactionTemplate tx){
        return new WilddrawEconomiaEquipamentoServico(auth,saves,dados,progresso,catalogo,tx);
    }
}
