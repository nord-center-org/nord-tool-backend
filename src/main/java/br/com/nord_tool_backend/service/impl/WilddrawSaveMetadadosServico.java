package br.com.nord_tool_backend.service.impl;

import org.springframework.transaction.annotation.Transactional;

import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.FalhaInternaException;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import lombok.Value;
import lombok.ToString;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;

/** Projeção portátil e não econômica do único save autorizado. Não toca epoch/lease,
 * checkpoint oficial, saldo, inventário ou classificação. O cliente não informa conta. */
@Service
@ConditionalOnProperty(name={"wilddraw.save.habilitado","wilddraw.save-metadados.habilitado"},havingValue="true")
public class WilddrawSaveMetadadosServico {
    private final AutorizacaoService auth;
    private final NamedParameterJdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final ObjectMapper json;

    public WilddrawSaveMetadadosServico(AutorizacaoService auth,NamedParameterJdbcTemplate jdbc,TransactionTemplate tx,ObjectMapper json){
        this.auth=auth;this.jdbc=jdbc;this.tx=tx;this.json=json;
    }
    @Value @JsonInclude(JsonInclude.Include.ALWAYS) public static class Visao {
        long revisao; @ToString.Exclude JsonNode snapshot;
        @JsonFormat(shape=JsonFormat.Shape.STRING) Instant atualizado;
    }
    @Value public static class Resultado {
        String situacao; boolean idempotente; Visao atual;
    }
    @Value private static class Registro {
        Visao visao; UUID operacao; boolean mesmo;
    }
    @Transactional(readOnly = true)
    public Visao ler(){return registro(usuario(Acao.LEITURA),null,false).getVisao();}

    /** CAS sem lease: a edição de preferências nunca encerra uma partida offline.
     * Retry após resposta perdida confirma apenas o mesmo conteúdo; outra edição
     * concorrente devolve conflito e mantém ambos os clientes livres para decidir. */
    public Resultado salvar(UUID operacao,long base,JsonNode snapshot){
        long usuario=usuario(Acao.ESCRITA);
        byte[] bytes=WilddrawSaveContrato.validar(json,WilddrawSaveContrato.SCHEMA_PORTATIL,base,operacao,snapshot);
        // A partida oficial usa o replay/ticket próprio; a cópia local não pode ser importada por esta rota.
        if(!snapshot.get("checkpointLocal").isNull())throw invalido();
        String texto=new String(bytes,StandardCharsets.UTF_8);
        return tx.execute(st->{
            jdbc.update("INSERT INTO wilddraw_save(id_usuario) VALUES (:u) ON CONFLICT DO NOTHING",Map.of("u",usuario));
            Registro r=registro(usuario,texto,true);long atual=r.getVisao().getRevisao();
            if(operacao.equals(r.getOperacao())){
                if(base+1!=atual||!r.isMesmo())return new Resultado("conflito",false,r.getVisao());
                return new Resultado("salvo",true,r.getVisao());
            }
            if(atual!=base)return new Resultado("conflito",false,r.getVisao());
            if(r.isMesmo())return new Resultado("salvo",true,r.getVisao());
            int n=jdbc.update("UPDATE wilddraw_save SET nr_metadados_revisao=nr_metadados_revisao+1,"
                    +"js_metadados=CAST(:s AS jsonb),dh_metadados=clock_timestamp(),id_metadados_operacao=:o "
                    +"WHERE id_usuario=:u AND nr_metadados_revisao=:b",Map.of("s",texto,"o",operacao,"u",usuario,"b",base));
            if(n!=1)throw new IllegalStateException("CAS de metadados falhou sob lock");
            return new Resultado("salvo",false,registro(usuario,texto,false).getVisao());
        });
    }
    private Registro registro(long usuario,String texto,boolean bloquear){
        Map<String,Object> params=new HashMap<>();params.put("u",usuario);params.put("s",texto);
        return jdbc.query("SELECT nr_metadados_revisao,js_metadados,dh_metadados,id_metadados_operacao,"
                        +"COALESCE(js_metadados=CAST(:s AS jsonb),false) AS mesmo FROM wilddraw_save WHERE id_usuario=:u"
                        +(bloquear?" FOR UPDATE":""),params,(rs,n)->{
            try{
                String s=rs.getString("js_metadados");OffsetDateTime t=rs.getObject("dh_metadados",OffsetDateTime.class);
                return new Registro(new Visao(rs.getLong("nr_metadados_revisao"),s==null?null:json.readTree(s),t==null?null:t.toInstant()),
                        rs.getObject("id_metadados_operacao",UUID.class),rs.getBoolean("mesmo"));
            }catch(tools.jackson.core.JacksonException e){throw new FalhaInternaException(e);}
        }).stream().findFirst().orElseGet(()->new Registro(new Visao(0,null,null),null,false));
    }
    private long usuario(Acao acao){return auth.exigir(Modulo.GAMES,acao).getId();}
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_METADADOS_INVALIDOS","Metadados nao aceitam checkpoint de partida");}
}