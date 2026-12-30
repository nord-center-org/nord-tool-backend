package br.com.nord_tool_backend.service.impl;

import lombok.Value;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import java.time.*;
import java.util.*;

/** Forja regional: sempre sob lock comum da conta/campanha/carteira. */
class WilddrawForjaRegionalDados {
    private final NamedParameterJdbcTemplate jdbc;
    WilddrawForjaRegionalDados(NamedParameterJdbcTemplate jdbc){this.jdbc=jdbc;}
    @Value static class Pedido {UUID operacao;String versao;String bioma;long base;}
    @Value static class Resultado {long revisao;long moedas;long diamantes;int fragmentos;int sucata;String item;String local;}
    @Value static class Registro {Pedido pedido;Resultado resultado;}
    Map<String,Integer> materiais(long u){
        var m=new HashMap<String,Integer>();
        jdbc.query("SELECT cd_material,nr_quantidade FROM wilddraw_economia_material WHERE id_usuario=:u",Map.of("u",u),r->{m.put(r.getString(1),r.getInt(2));});
        return Map.copyOf(m);
    }
    boolean consumir(long u,String material,int quantidade,int anterior){
        if(quantidade<1||anterior<quantidade||anterior>99)return false;
        return jdbc.update("UPDATE wilddraw_economia_material SET nr_quantidade=nr_quantidade-:q WHERE id_usuario=:u AND cd_material=:m AND nr_quantidade=:n",
            Map.of("u",u,"m",material,"q",quantidade,"n",anterior))==1;
    }
    Optional<Registro> registro(long u,UUID op){
        return jdbc.query("SELECT * FROM wilddraw_economia_forja_regional WHERE id_usuario=:u AND id_operacao=:op",Map.of("u",u,"op",op),(r,n)->{
            var p=new Pedido(r.getObject("id_operacao",UUID.class),r.getString("cd_versao"),r.getString("cd_bioma"),r.getLong("nr_revisao_base"));
            var resultado=r.getBoolean("bl_abandonada")?null:new Resultado(r.getLong("nr_revisao"),r.getLong("nr_moedas"),r.getLong("nr_diamantes"),r.getInt("nr_fragmentos"),r.getInt("nr_sucata"),r.getString("cd_item"),r.getString("cd_local"));
            return new Registro(p,resultado);
        }).stream().findFirst();
    }
    void inserir(long u,Pedido p,Resultado r,Instant agora){
        var a=new HashMap<String,Object>();
        a.put("u",u);a.put("op",p.operacao);a.put("versao",p.versao);a.put("bioma",p.bioma);a.put("base",p.base);a.put("abandonada",r==null);a.put("agora",agora.atOffset(ZoneOffset.UTC));
        a.put("rev",r==null?null:r.revisao);a.put("moedas",r==null?null:r.moedas);a.put("diamantes",r==null?null:r.diamantes);a.put("fragmentos",r==null?null:r.fragmentos);a.put("sucata",r==null?null:r.sucata);a.put("item",r==null?null:r.item);a.put("local",r==null?null:r.local);
        if(r!=null)jdbc.update("INSERT INTO wilddraw_economia_item(id_usuario,cd_item,cd_ficha,cd_origem,cd_local,dh_criacao) VALUES(:u,:item,'forjado-'||:bioma,'FORJA',:local,:agora)",a);
        jdbc.update("INSERT INTO wilddraw_economia_forja_regional(id_usuario,id_operacao,cd_versao,cd_bioma,nr_revisao_base,bl_abandonada,nr_revisao,nr_moedas,nr_diamantes,nr_fragmentos,nr_sucata,cd_item,cd_local,dh_operacao) VALUES(:u,:op,:versao,:bioma,:base,:abandonada,:rev,:moedas,:diamantes,:fragmentos,:sucata,:item,:local,:agora)",a);
    }
}
