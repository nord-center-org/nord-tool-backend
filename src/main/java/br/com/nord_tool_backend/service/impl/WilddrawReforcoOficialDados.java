package br.com.nord_tool_backend.service.impl;

import lombok.Value;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import java.time.*;
import java.util.*;

/** Escritas exclusivamente sob o lock comum de save/campanha/carteira. */
final class WilddrawReforcoOficialDados {
    private final NamedParameterJdbcTemplate jdbc;
    WilddrawReforcoOficialDados(NamedParameterJdbcTemplate jdbc){this.jdbc=jdbc;}
    @Value static class Pedido {UUID operacao;String versao;String item;String moeda;int nivelBase;long revisaoBase;}
    @Value static class Resultado {String ficha;int nivel;int preco;long revisao;long moedas;long diamantes;}
    @Value static class Registro {Pedido pedido;Resultado resultado;}
    @Value static class Peca {String ficha;int nivel;String encanto;List<String> gemas;}
    Optional<Registro> registro(long u,UUID op){
        return jdbc.query("SELECT * FROM wilddraw_economia_recibo_reforco WHERE id_usuario=:u AND id_operacao=:op",Map.of("u",u,"op",op),(r,n)->{
            var p=new Pedido(r.getObject("id_operacao",UUID.class),r.getString("cd_versao"),r.getString("cd_item"),r.getString("cd_moeda"),r.getInt("nr_nivel_base"),r.getLong("nr_revisao_base"));
            var x=r.getBoolean("bl_abandonada")?null:new Resultado(r.getString("cd_ficha"),r.getInt("nr_nivel"),r.getInt("nr_preco"),r.getLong("nr_revisao"),r.getLong("nr_moedas"),r.getLong("nr_diamantes"));
            return new Registro(p,x);
        }).stream().findFirst();
    }
    Map<String,Integer> niveis(long u){
        Map<String,Integer> r=new HashMap<>();jdbc.query("SELECT cd_item,nr_nivel FROM wilddraw_economia_reforco WHERE id_usuario=:u",Map.of("u",u),rs->{r.put(rs.getString(1),rs.getInt(2));});return Map.copyOf(r);
    }
    /** Somente para congelar ticket V3 sob lock de campanha. Nunca recebe atributos
     * do cliente; os encaixes ainda vazios refletem o nivel oficial. */
    Map<String,Peca> carga(long u,WilddrawCatalogoEconomiaV3 catalogo){
        Map<String,Peca> r=new LinkedHashMap<>();var aprimoramentos=new WilddrawAprimoramentosOficiaisDados(jdbc);var efeitos=aprimoramentos.disponivel()?aprimoramentos.pecas(u):Map.<String,Map<Integer,String>>of();
        jdbc.query("SELECT e.cd_slot,i.cd_ficha,COALESCE(f.nr_nivel,0),i.cd_item FROM wilddraw_economia_equipado e JOIN wilddraw_economia_item i USING(id_usuario,cd_item) LEFT JOIN wilddraw_economia_reforco f USING(id_usuario,cd_item) WHERE e.id_usuario=:u AND i.cd_local='BOLSA' ORDER BY e.cd_slot",Map.of("u",u),rs->{
            String slot=rs.getString(1),ficha=rs.getString(2);int nivel=rs.getInt(3);
            var f=catalogo.ficha(ficha).orElseThrow(()->new IllegalStateException("Ficha oficial fora do catalogo"));
            if(!f.getSlots().contains(slot)||nivel<0||nivel>5)throw new IllegalStateException("Carga oficial invalida");
            var p=efeitos.getOrDefault(rs.getString(4),Map.of());String encanto=p.get(-1);int n=f.getEncaixes().get(nivel);
            if(encanto!=null&&(nivel<1||!f.getEncantos().contains(encanto))||p.keySet().stream().anyMatch(k->k< -1||k>=n))throw new IllegalStateException("Aprimoramento oficial invalido");
            var gemas=new ArrayList<String>();for(int k=0;k<n;k++){String gema=p.get(k);if(gema!=null&&!WilddrawAprimoramentosOficiaisDados.GEMAS.contains(gema))throw new IllegalStateException("Gema oficial invalida");gemas.add(gema);}
            r.put(slot,new Peca(ficha,nivel,encanto,Collections.unmodifiableList(gemas)));
        });
        if(!r.containsKey("arco"))throw new IllegalStateException("Carga oficial sem arma");
        return Map.copyOf(r);
    }
    int nivel(long u,String id){return jdbc.query("SELECT nr_nivel FROM wilddraw_economia_reforco WHERE id_usuario=:u AND cd_item=:id",Map.of("u",u,"id",id),(r,n)->r.getInt(1)).stream().findFirst().orElse(0);}
    boolean avancar(long u,String id,int base){
        if(base<0||base>=5)return false;
        if(base==0)return jdbc.update("INSERT INTO wilddraw_economia_reforco(id_usuario,cd_item,nr_nivel) VALUES(:u,:id,1) ON CONFLICT DO NOTHING",Map.of("u",u,"id",id))==1;
        return jdbc.update("UPDATE wilddraw_economia_reforco SET nr_nivel=:n WHERE id_usuario=:u AND cd_item=:id AND nr_nivel=:base",Map.of("u",u,"id",id,"base",base,"n",base+1))==1;
    }
    void inserir(long u,Pedido p,Resultado r,Instant agora){
        var a=new HashMap<String,Object>();a.put("u",u);a.put("op",p.operacao);a.put("versao",p.versao);a.put("item",p.item);a.put("moeda",p.moeda);a.put("nivelBase",p.nivelBase);a.put("base",p.revisaoBase);a.put("abandonada",r==null);a.put("agora",agora.atOffset(ZoneOffset.UTC));
        a.put("ficha",r==null?null:r.ficha);a.put("nivel",r==null?null:r.nivel);a.put("preco",r==null?null:r.preco);a.put("rev",r==null?null:r.revisao);a.put("moedas",r==null?null:r.moedas);a.put("diamantes",r==null?null:r.diamantes);
        jdbc.update("INSERT INTO wilddraw_economia_recibo_reforco(id_usuario,id_operacao,cd_versao,cd_item,cd_moeda,nr_nivel_base,nr_revisao_base,bl_abandonada,cd_ficha,nr_nivel,nr_preco,nr_revisao,nr_moedas,nr_diamantes,dh_operacao) VALUES(:u,:op,:versao,:item,:moeda,:nivelBase,:base,:abandonada,:ficha,:nivel,:preco,:rev,:moedas,:diamantes,:agora)",a);
    }
}
