package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.service.AutorizacaoService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;

/** Opt-in apos todas as migracoes 142-148 revisadas. */
@Configuration(proxyBeanMethods=false)
@ConditionalOnProperty(name={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada","wilddraw.loja.habilitada","wilddraw.oficina.habilitada","wilddraw.mercadores.habilitada","wilddraw.descarte.habilitada"},havingValue="true")
class WilddrawDescarteOficialConfig {
    @Bean WilddrawDescarteOficialServico wilddrawDescarteOficialServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,WilddrawEconomiaProgressaoDados progresso,WilddrawCatalogoEconomiaV2 catalogo,NamedParameterJdbcTemplate jdbc,TransactionTemplate tx){
        return new WilddrawDescarteOficialServico(auth,saves,dados,progresso,new WilddrawDescarteOficialDados(jdbc),catalogo,tx,Clock.systemUTC());
    }
}
