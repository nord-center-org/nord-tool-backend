package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;

/** Apenas opt-in em ambiente validado. Manter recuperacao disponivel se emissao for suspensa. */
@Configuration(proxyBeanMethods=false)
@ConditionalOnProperty(name={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada","wilddraw.progressao-v3.habilitada"},havingValue="true")
class WilddrawEconomiaV3Config {
    @Bean WilddrawCatalogoEconomiaV3 wilddrawCatalogoV3(ObjectMapper json,
            @Value("${WILDDRAW_ECONOMIA_V3_CATALOGO:scripts/wilddraw-catalogo-economia-v3.json}") String caminho){
        return new WilddrawCatalogoEconomiaV3(json,caminho);
    }
    @Bean WilddrawReplayEconomiaV3Client wilddrawReplayV3(ObjectMapper json,WilddrawCatalogoEconomiaV3 catalogo,
            @Value("${WILDDRAW_NODE_BIN:node}") String node,
            @Value("${WILDDRAW_ECONOMIA_V3_REPLAY_SCRIPT:scripts/wilddraw-campanha-economia-v3-replay.cjs}") String script){
        return new WilddrawReplayEconomiaV3Client(json,node,script,catalogo);
    }
    @Bean WilddrawEconomiaProgressaoV3Servico wilddrawProgressaoV3(AutorizacaoService auth,WilddrawSaveDados saves,
            WilddrawEconomiaDados dados,WilddrawEconomiaProgressaoDados progresso,WilddrawReplayEconomiaV3Client replay,
            WilddrawCatalogoEconomiaV3 catalogo,NamedParameterJdbcTemplate jdbc,TransactionTemplate tx,ObjectMapper json){
        return new WilddrawEconomiaProgressaoV3Servico(auth,saves,dados,progresso,replay,new WilddrawEconomiaRegraV3Dados(jdbc,json),
            new WilddrawReforcoOficialDados(jdbc),catalogo,tx,json,Clock.systemUTC());
    }
    @Bean WilddrawEconomiaEquipamentoServico wilddrawEquipamentoV3(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,
            WilddrawEconomiaProgressaoDados progresso,WilddrawCatalogoEconomiaV3 catalogo,TransactionTemplate tx){
        return new WilddrawEconomiaEquipamentoServico(auth,saves,dados,progresso,catalogo,tx);
    }
    @Bean WilddrawEconomiaVersoesServico wilddrawVersoesServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,
            WilddrawEconomiaProgressaoServico v2,WilddrawEconomiaProgressaoV3Servico v3,TransactionTemplate tx,
            @Value("${wilddraw.progressao-v3.emissao-habilitada:false}") boolean emitir,
            org.springframework.beans.factory.ObjectProvider<WilddrawEconomiaProgressaoV4Servico> v4,
            @Value("${wilddraw.progressao-v4.emissao-habilitada:false}") boolean emitirV4){
        return new WilddrawEconomiaVersoesServico(auth,saves,dados,v2,v3,tx,emitir,v4.getIfAvailable(),emitirV4);
    }
}
