package br.com.nord_tool_backend.service.impl;

import lombok.Value;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import java.time.*;
import java.util.*;

/** Escrita chamada exclusivamente sob lock save e campanha/carteira. */
class WilddrawOficinaOficialDados {
    private final NamedParameterJdbcTemplate jdbc;
    WilddrawOficinaOficialDados(NamedParameterJdbcTemplate jdbc){this.jdbc=jdbc;}
    @Value static class Materiais {int madeira;int linho;}
    @Value static class Pedido {UUID operacao;String versao;LocalDate dia;String acao;String produto;long base;}
    @Value static class Resultado {long revisao;long moedas;long diamantes;Materiais materiais;int preco;Integer restante;String item;String local;}
    @Value static class Registro {Pedido pedido;Resultado resultado;}
    Materiais materiais(long u){
        var m=new HashMap<String,Integer>();
        jdbc.query("SELECT cd_material,nr_quantidade FROM wilddraw_economia_material WHERE id_usuario=:u",Map.of("u",u),r->{m.put(r.getString(1),r.getInt(2));});
        return new Materiais(m.getOrDefault("madeira-freixo",0),m.getOrDefault("fio-linho",0));
    }
    int vendidos(long u,LocalDate dia,String produto){
        return Objects.requireNonNull(jdbc.queryForObject("SELECT count(*)::integer FROM wilddraw_economia_oficina WHERE id_usuario=:u AND dt_dia=:dia AND cd_produto=:produto AND cd_acao='COMPRAR' AND NOT bl_abandonada",Map.of("u",u,"dia",dia,"produto",produto),Integer.class));
    }
    Optional<Registro> registro(long u,UUID op){
        return jdbc.query("SELECT * FROM wilddraw_economia_oficina WHERE id_usuario=:u AND id_operacao=:op",Map.of("u",u,"op",op),(r,n)->{
            var p=new Pedido(r.getObject("id_operacao",UUID.class),r.getString("cd_versao"),r.getObject("dt_dia",LocalDate.class),r.getString("cd_acao"),r.getString("cd_produto"),r.getLong("nr_revisao_base"));
            var result=r.getBoolean("bl_abandonada")?null:new Resultado(r.getLong("nr_revisao"),r.getLong("nr_moedas"),r.getLong("nr_diamantes"),new Materiais(r.getInt("nr_madeira"),r.getInt("nr_linho")),r.getInt("nr_preco"),r.getObject("nr_restante",Integer.class),r.getString("cd_item"),r.getString("cd_local"));
            return new Registro(p,result);
        }).stream().findFirst();
    }
    void salvar(long u,Materiais m){
        for(var e:Map.of("madeira-freixo",m.madeira,"fio-linho",m.linho).entrySet())
            jdbc.update("INSERT INTO wilddraw_economia_material(id_usuario,cd_material,nr_quantidade) VALUES(:u,:m,:q) ON CONFLICT(id_usuario,cd_material) DO UPDATE SET nr_quantidade=EXCLUDED.nr_quantidade",Map.of("u",u,"m",e.getKey(),"q",e.getValue()));
    }
    void inserir(long u,Pedido p,Resultado r,Instant agora){
        var a=new HashMap<String,Object>();
        a.put("u",u);a.put("op",p.operacao);a.put("versao",p.versao);a.put("dia",p.dia);a.put("acao",p.acao);a.put("produto",p.produto);a.put("base",p.base);a.put("abandonada",r==null);a.put("agora",agora.atOffset(ZoneOffset.UTC));
        a.put("rev",r==null?null:r.revisao);a.put("moedas",r==null?null:r.moedas);a.put("diamantes",r==null?null:r.diamantes);
        a.put("madeira",r==null?null:r.materiais.madeira);a.put("linho",r==null?null:r.materiais.linho);a.put("preco",r==null?null:r.preco);a.put("restante",r==null?null:r.restante);a.put("item",r==null?null:r.item);a.put("local",r==null?null:r.local);
        if(r!=null&&r.item!=null)jdbc.update("INSERT INTO wilddraw_economia_item(id_usuario,cd_item,cd_ficha,cd_origem,cd_local,dh_criacao) VALUES(:u,:item,'arco-freixo','FORJA',:local,:agora)",a);
        jdbc.update("INSERT INTO wilddraw_economia_oficina(id_usuario,id_operacao,cd_versao,dt_dia,cd_acao,cd_produto,nr_revisao_base,bl_abandonada,nr_revisao,nr_moedas,nr_diamantes,nr_madeira,nr_linho,nr_preco,nr_restante,cd_item,cd_local,dh_operacao) VALUES(:u,:op,:versao,:dia,:acao,:produto,:base,:abandonada,:rev,:moedas,:diamantes,:madeira,:linho,:preco,:restante,:item,:local,:agora)",a);
    }
}
