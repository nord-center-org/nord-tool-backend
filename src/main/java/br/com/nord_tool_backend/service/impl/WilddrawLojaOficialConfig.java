package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.service.AutorizacaoService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;

/** Opt-in separado: somente apos migracoes 142-145 revisadas. */
@Configuration(proxyBeanMethods=false)
@ConditionalOnProperty(name={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada","wilddraw.loja.habilitada"},havingValue="true")
class WilddrawLojaOficialConfig {
    @Bean WilddrawLojaOficialServico wilddrawLojaOficialServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,
        WilddrawEconomiaProgressaoDados progresso,WilddrawCatalogoEconomiaV2 catalogo,NamedParameterJdbcTemplate jdbc,TransactionTemplate tx,@Value("${wilddraw.mercadores.habilitada:false}") boolean regionais){
        return new WilddrawLojaOficialServico(auth,saves,dados,progresso,new WilddrawLojaOficialDados(jdbc),catalogo,tx,Clock.systemUTC(),regionais);
    }
}
