package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.FalhaInternaException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import lombok.Value;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import java.util.*;

/** Dados exclusivos de ticket V3. Nao existe operacao de alterar carga congelada. */
final class WilddrawEconomiaRegraV3Dados {
    private final NamedParameterJdbcTemplate jdbc;private final ObjectMapper json;
    WilddrawEconomiaRegraV3Dados(NamedParameterJdbcTemplate jdbc,ObjectMapper json){this.jdbc=jdbc;this.json=json;}
    @Value static class Regra {int capitulo;String bioma;boolean repeticao;Map<String,WilddrawReforcoOficialDados.Peca> carga;int vagas;}
    void inserir(long u,UUID id,Regra r){
        try{
            jdbc.update("INSERT INTO wilddraw_economia_regra_v3(id_partida,id_usuario,nr_capitulo,cd_bioma,bl_repeticao,nr_vagas_loot,js_carga) VALUES(:id,:u,:n,:b,:rep,:v,CAST(:c AS jsonb))",
                Map.of("id",id,"u",u,"n",r.capitulo,"b",r.bioma,"rep",r.repeticao,"v",r.vagas,"c",json.writeValueAsString(r.carga)));
        }catch(tools.jackson.core.JacksonException e){throw new FalhaInternaException(e);}
    }
    Optional<Regra> regra(long u,UUID id){
        return jdbc.query("SELECT nr_capitulo,cd_bioma,bl_repeticao,js_carga::text,nr_vagas_loot FROM wilddraw_economia_regra_v3 WHERE id_usuario=:u AND id_partida=:id",Map.of("u",u,"id",id),(r,n)->{
            try{return new Regra(r.getInt(1),r.getString(2),r.getBoolean(3),ler(json.readTree(r.getString(4))),r.getInt(5));}
            catch(tools.jackson.core.JacksonException e){throw new FalhaInternaException(e);}
        }).stream().findFirst();
    }
    private Map<String,WilddrawReforcoOficialDados.Peca> ler(JsonNode v){
        if(v==null||!v.isObject()||v.size()<1||v.size()>11)throw new IllegalStateException("Carga V3 persistida invalida");
        Map<String,WilddrawReforcoOficialDados.Peca> r=new HashMap<>();
        v.properties().iterator().forEachRemaining(e->{var p=e.getValue();
            if(!p.isObject()||p.size()!=4||!p.path("ficha").isTextual()||!p.path("nivel").isIntegralNumber()||!p.path("nivel").canConvertToInt()||p.path("nivel").intValue()<0||p.path("nivel").intValue()>5||!(p.path("encanto").isNull()||p.path("encanto").isTextual()&&WilddrawAprimoramentosOficiaisDados.ENCANTOS.contains(p.path("encanto").textValue()))||!p.path("gemas").isArray()||p.path("gemas").size()>3)throw new IllegalStateException("Peca V3 persistida invalida");
            List<String> gemas=new ArrayList<>();for(var g:p.path("gemas")){if(!g.isNull()&&(!g.isTextual()||!WilddrawAprimoramentosOficiaisDados.GEMAS.contains(g.textValue())))throw new IllegalStateException("Gema V3 inesperada");gemas.add(g.textValue());}
            r.put(e.getKey(),new WilddrawReforcoOficialDados.Peca(p.path("ficha").textValue(),p.path("nivel").intValue(),p.path("encanto").textValue(),Collections.unmodifiableList(gemas)));
        });
        return Map.copyOf(r);
    }
}