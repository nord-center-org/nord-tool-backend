package br.com.nord_tool_backend.service.impl;

import lombok.Value;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import java.time.*;
import java.util.*;

/** Chamado sob o mesmo lock de save, campanha e carteira das outras operacoes oficiais. */
final class WilddrawDescarteOficialDados {
    private final NamedParameterJdbcTemplate jdbc;
    WilddrawDescarteOficialDados(NamedParameterJdbcTemplate jdbc){this.jdbc=jdbc;}
    @Value static class Pedido {UUID operacao;String versao;String acao;String item;long base;}
    @Value static class Resultado {String ficha;long revisao;long moedas;long diamantes;int credito;String material;Integer quantidade;}
    @Value static class Registro {Pedido pedido;Resultado resultado;}
    Optional<Registro> registro(long u,UUID op){
        return jdbc.query("SELECT * FROM wilddraw_economia_descarte WHERE id_usuario=:u AND id_operacao=:op",Map.of("u",u,"op",op),(r,n)->{
            var p=new Pedido(r.getObject("id_operacao",UUID.class),r.getString("cd_versao"),r.getString("cd_acao"),r.getString("cd_item"),r.getLong("nr_revisao_base"));
            var result=r.getBoolean("bl_abandonada")?null:new Resultado(r.getString("cd_ficha"),r.getLong("nr_revisao"),r.getLong("nr_moedas"),r.getLong("nr_diamantes"),r.getInt("nr_credito"),r.getString("cd_material"),r.getObject("nr_quantidade",Integer.class));
            return new Registro(p,result);
        }).stream().findFirst();
    }
    Set<String> favoritos(long u){return Set.copyOf(jdbc.queryForList("SELECT cd_item FROM wilddraw_economia_favorito WHERE id_usuario=:u",Map.of("u",u),String.class));}
    // DDL149 e posterior: a protecao funciona tambem com a versao anterior do banco.
    Set<String> reforcados(long u){
        if(!Boolean.TRUE.equals(jdbc.queryForObject("SELECT to_regclass('wilddraw_economia_reforco') IS NOT NULL",Map.of(),Boolean.class)))return Set.of();
        return Set.copyOf(jdbc.queryForList("SELECT cd_item FROM wilddraw_economia_reforco WHERE id_usuario=:u AND nr_nivel>0",Map.of("u",u),String.class));
    }
    void favoritar(long u,String id,boolean favorito){
        jdbc.update(favorito?"INSERT INTO wilddraw_economia_favorito(id_usuario,cd_item) VALUES(:u,:id) ON CONFLICT DO NOTHING":"DELETE FROM wilddraw_economia_favorito WHERE id_usuario=:u AND cd_item=:id",Map.of("u",u,"id",id));
    }
    Map<String,Integer> materiais(long u){
        Map<String,Integer> m=new HashMap<>();
        jdbc.query("SELECT cd_material,nr_quantidade FROM wilddraw_economia_material WHERE id_usuario=:u",Map.of("u",u),r->{m.put(r.getString(1),r.getInt(2));});
        return Map.copyOf(m);
    }
    boolean acrescentarMaterial(long u,String m,int anterior){
        if(anterior<0||anterior>=99)return false;
        return jdbc.update("INSERT INTO wilddraw_economia_material(id_usuario,cd_material,nr_quantidade) VALUES(:u,:m,1) ON CONFLICT(id_usuario,cd_material) DO UPDATE SET nr_quantidade=wilddraw_economia_material.nr_quantidade+1 WHERE wilddraw_economia_material.nr_quantidade=:n AND wilddraw_economia_material.nr_quantidade<99",Map.of("u",u,"m",m,"n",anterior))==1;
    }
    boolean remover(long u,WilddrawEconomiaProgressaoDados.Item i){
        // O lock comum da campanha impede reforco concorrente entre esta prova e o DELETE.
        if(reforcados(u).contains(i.getId()))return false;
        // Tambem protege no DELETE, nao depende apenas da listagem previa.
        return jdbc.update("DELETE FROM wilddraw_economia_item i WHERE i.id_usuario=:u AND i.cd_item=:id AND i.cd_ficha=:ficha AND i.cd_origem IN ('COMPRA','FORJA','LOOT','COMERCIO') AND i.cd_local IN ('BOLSA','DEPOSITO') AND NOT EXISTS(SELECT 1 FROM wilddraw_economia_equipado e WHERE e.id_usuario=i.id_usuario AND e.cd_item=i.cd_item) AND NOT EXISTS(SELECT 1 FROM wilddraw_economia_favorito f WHERE f.id_usuario=i.id_usuario AND f.cd_item=i.cd_item)",Map.of("u",u,"id",i.getId(),"ficha",i.getFicha()))==1;
    }
    void inserir(long u,Pedido p,Resultado r,Instant agora){
        var a=new HashMap<String,Object>();a.put("u",u);a.put("op",p.operacao);a.put("versao",p.versao);a.put("acao",p.acao);a.put("item",p.item);a.put("base",p.base);a.put("abandonada",r==null);a.put("agora",agora.atOffset(ZoneOffset.UTC));
        a.put("ficha",r==null?null:r.ficha);a.put("rev",r==null?null:r.revisao);a.put("moedas",r==null?null:r.moedas);a.put("diamantes",r==null?null:r.diamantes);
        a.put("credito",r==null?null:r.credito);a.put("material",r==null?null:r.material);a.put("quantidade",r==null?null:r.quantidade);
        jdbc.update("INSERT INTO wilddraw_economia_descarte(id_usuario,id_operacao,cd_versao,cd_acao,cd_item,nr_revisao_base,bl_abandonada,cd_ficha,nr_revisao,nr_moedas,nr_diamantes,nr_credito,cd_material,nr_quantidade,dh_operacao) VALUES(:u,:op,:versao,:acao,:item,:base,:abandonada,:ficha,:rev,:moedas,:diamantes,:credito,:material,:quantidade,:agora)",a);
    }
}
