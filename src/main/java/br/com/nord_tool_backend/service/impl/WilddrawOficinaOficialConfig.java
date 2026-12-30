package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.service.AutorizacaoService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;

/** Opt-in separado apos DDL146 revisada. */
@Configuration(proxyBeanMethods=false)
@ConditionalOnProperty(name={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada","wilddraw.loja.habilitada","wilddraw.oficina.habilitada"},havingValue="true")
class WilddrawOficinaOficialConfig {
    @Bean WilddrawOficinaOficialServico wilddrawOficinaOficialServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,WilddrawEconomiaProgressaoDados progresso,WilddrawCatalogoEconomiaV2 catalogo,NamedParameterJdbcTemplate jdbc,TransactionTemplate tx){
        return new WilddrawOficinaOficialServico(auth,saves,dados,progresso,new WilddrawLojaOficialDados(jdbc),new WilddrawOficinaOficialDados(jdbc),catalogo,tx,Clock.systemUTC());
    }
}
