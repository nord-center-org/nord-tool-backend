package br.com.nord_tool_backend.service.impl;

import lombok.Value;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import java.time.*;
import java.util.*;

/** Ledger privado: chamados sob lock da conta, antes de qualquer debito/posse. */
class WilddrawLojaOficialDados {
    private final NamedParameterJdbcTemplate jdbc;
    WilddrawLojaOficialDados(NamedParameterJdbcTemplate jdbc){this.jdbc=jdbc;}
    @Value static class Compra { UUID operacao;String versao;LocalDate dia;String produto;String item;String local;int preco;long revisaoBase;long revisao;long moedas;long diamantes;int restante; }
    @Value static class Abandono {UUID operacao;String versao;LocalDate dia;String produto;long revisaoBase;}
    Optional<Abandono> abandono(long u,UUID id){
        return jdbc.query("SELECT * FROM wilddraw_economia_compra_abandono WHERE id_usuario=:u AND id_operacao=:id",Map.of("u",u,"id",id),(r,n)->new Abandono(r.getObject("id_operacao",UUID.class),r.getString("cd_versao"),r.getObject("dt_dia",LocalDate.class),r.getString("cd_produto"),r.getLong("nr_revisao_base"))).stream().findFirst();
    }
    void abandonar(long u,Abandono a,Instant agora){
        jdbc.update("INSERT INTO wilddraw_economia_compra_abandono(id_usuario,id_operacao,cd_versao,dt_dia,cd_produto,nr_revisao_base,dh_abandono) VALUES(:u,:op,:versao,:dia,:produto,:base,:agora)",Map.of("u",u,"op",a.operacao,"versao",a.versao,"dia",a.dia,"produto",a.produto,"base",a.revisaoBase,"agora",agora.atOffset(ZoneOffset.UTC)));
    }
    Optional<Compra> compra(long u,UUID id){
        return jdbc.query("SELECT * FROM wilddraw_economia_compra WHERE id_usuario=:u AND id_operacao=:id",Map.of("u",u,"id",id),(r,n)->
            new Compra(r.getObject("id_operacao",UUID.class),r.getString("cd_versao"),r.getObject("dt_dia",LocalDate.class),r.getString("cd_produto"),r.getString("cd_item"),r.getString("cd_local"),r.getInt("nr_preco"),r.getLong("nr_revisao_base"),r.getLong("nr_revisao"),r.getLong("nr_moedas"),r.getLong("nr_diamantes"),r.getInt("nr_restante"))).stream().findFirst();
    }
    int vendidos(long u,LocalDate dia,String produto){
        return Objects.requireNonNull(jdbc.queryForObject("SELECT count(*)::integer FROM wilddraw_economia_compra WHERE id_usuario=:u AND dt_dia=:dia AND cd_produto=:produto",Map.of("u",u,"dia",dia,"produto",produto),Integer.class));
    }
    Map<String,Integer> vendidosDia(long u,LocalDate dia){
        Map<String,Integer> r=new HashMap<>();
        jdbc.query("SELECT cd_produto,count(*)::integer FROM wilddraw_economia_compra WHERE id_usuario=:u AND dt_dia=:dia GROUP BY cd_produto",Map.of("u",u,"dia",dia),rs->{r.put(rs.getString(1),rs.getInt(2));});
        return Map.copyOf(r);
    }
    String destino(long u){
        var params=Map.of("u",u);int bolsa=Objects.requireNonNull(jdbc.queryForObject("SELECT count(*)::integer FROM wilddraw_economia_item WHERE id_usuario=:u AND cd_local='BOLSA'",params,Integer.class));
        if(bolsa<120)return "BOLSA";
        int deposito=Objects.requireNonNull(jdbc.queryForObject("SELECT count(*)::integer FROM wilddraw_economia_item WHERE id_usuario=:u AND cd_local='DEPOSITO'",params,Integer.class));
        return deposito<360?"DEPOSITO":null;
    }
    void inserir(long u,Compra c,Instant agora){
        var dados=new HashMap<String,Object>();dados.put("u",u);dados.put("op",c.operacao);dados.put("versao",c.versao);dados.put("dia",c.dia);dados.put("produto",c.produto);dados.put("item",c.item);dados.put("local",c.local);dados.put("preco",c.preco);dados.put("base",c.revisaoBase);dados.put("rev",c.revisao);dados.put("moedas",c.moedas);dados.put("diamantes",c.diamantes);dados.put("restante",c.restante);dados.put("agora",agora.atOffset(ZoneOffset.UTC));
        jdbc.update("INSERT INTO wilddraw_economia_item(id_usuario,cd_item,cd_ficha,cd_origem,cd_local,dh_criacao) VALUES(:u,:item,:produto,'COMPRA',:local,:agora)",dados);
        jdbc.update("INSERT INTO wilddraw_economia_compra(id_usuario,id_operacao,cd_versao,dt_dia,cd_produto,cd_item,cd_local,nr_preco,nr_revisao_base,nr_revisao,nr_moedas,nr_diamantes,nr_restante,dh_compra) VALUES(:u,:op,:versao,:dia,:produto,:item,:local,:preco,:base,:rev,:moedas,:diamantes,:restante,:agora)",dados);
    }
}
