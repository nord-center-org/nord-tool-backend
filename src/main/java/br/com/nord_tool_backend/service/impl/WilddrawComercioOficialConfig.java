package br.com.nord_tool_backend.service.impl;
import br.com.nord_tool_backend.service.AutorizacaoService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;
@Configuration(proxyBeanMethods=false)
@ConditionalOnProperty(name={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada","wilddraw.comercio.habilitado","wilddraw.sala-reserva.habilitada"},havingValue="true")
class WilddrawComercioOficialConfig {
 @Bean WilddrawComercioOficialServico wilddrawComercioOficialServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,WilddrawEconomiaProgressaoDados progresso,NamedParameterJdbcTemplate jdbc,TransactionTemplate tx){return new WilddrawComercioOficialServico(auth,saves,dados,progresso,jdbc,tx,Clock.systemUTC());}
}