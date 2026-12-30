package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.service.AutorizacaoService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;

/** V3 deve permanecer recuperavel durante a suspensao da emissao nova. */
@Configuration(proxyBeanMethods=false)
@ConditionalOnProperty(name={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada","wilddraw.progressao-v3.habilitada","wilddraw.aprimoramentos.habilitada"},havingValue="true")
class WilddrawAprimoramentosOficiaisConfig {
    @Bean WilddrawAprimoramentosOficiaisServico wilddrawAprimoramentosOficiaisServico(AutorizacaoService auth,WilddrawSaveDados saves,
            WilddrawEconomiaDados dados,WilddrawEconomiaProgressaoDados progresso,WilddrawCatalogoEconomiaV3 catalogo,
            NamedParameterJdbcTemplate jdbc,TransactionTemplate tx,
            @Value("${wilddraw.progressao-v3.emissao-habilitada:false}") boolean emitir){
        return new WilddrawAprimoramentosOficiaisServico(auth,saves,dados,progresso,new WilddrawReforcoOficialDados(jdbc),new WilddrawAprimoramentosOficiaisDados(jdbc),catalogo,tx,Clock.systemUTC(),emitir);
    }
}
