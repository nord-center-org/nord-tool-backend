package br.com.nord_tool_backend.service.impl;

import lombok.Value;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import java.time.*;
import java.util.*;

/** Somente recibos de replay validados podem gerar gemas. Cotacao calcula
 * sem escrita; comandos e liquidacao consolidam sob o lock comum. */
final class WilddrawAprimoramentosOficiaisDados {
    static final List<String> GEMAS=List.of("rubi","safira","esmeralda","ambar","ametista","onix");
    static final Set<String> ENCANTOS=Set.of("predador","bastiao","vitalidade","passo");
    private final NamedParameterJdbcTemplate jdbc;
    WilddrawAprimoramentosOficiaisDados(NamedParameterJdbcTemplate jdbc){this.jdbc=jdbc;}
    boolean disponivel(){return Boolean.TRUE.equals(jdbc.queryForObject("SELECT to_regclass('wilddraw_economia_aprimoramento') IS NOT NULL",Map.of(),Boolean.class));}
    @Value static class Saque {UUID partida;String loot;int capitulo;long evento;String bioma;String fonte;}
    @Value static class Pedido {UUID operacao;String versao;String item;int encaixe;String efeito;String moeda;int nivel;long base;}
    @Value static class Resultado {String ficha;long revisao;int preco;long moedas;long diamantes;Integer gemas;}
    @Value static class Registro {Pedido pedido;Resultado resultado;}
    static String gemaDoSaque(Saque s){
        String chave="gema:"+s.partida.toString().replace("-","")+":0:"+s.capitulo+":"+s.evento+":"+s.bioma+":"+s.fonte;
        int h=0x811c9dc5;for(int i=0;i<chave.length();i++)h=(h^chave.charAt(i))*16777619;
        long v=Integer.toUnsignedLong(h);
        if("elite".equals(s.fonte)&&v%100>=35)return null;
        return GEMAS.get((int)((v/100)%GEMAS.size()));
    }
    Map<String,Integer> estoque(long u,boolean gravar){
        var estoque=new LinkedHashMap<String,Integer>();GEMAS.forEach(g->estoque.put(g,0));
        jdbc.query("SELECT cd_gema,nr_quantidade FROM wilddraw_economia_gema_estoque WHERE id_usuario=:u",Map.of("u",u),r->{estoque.put(r.getString(1),r.getInt(2));});
        // Cursor por revisao do recibo, inclusive partidas sem loot. Nenhum
        // replay antigo precisa ser relido a cada liquidacao de campanha.
        long cursor=jdbc.query("SELECT nr_revisao FROM wilddraw_economia_gema_cursor WHERE id_usuario=:u",Map.of("u",u),(r,n)->r.getLong(1)).stream().findFirst().orElse(0L),inicial=cursor;
        var alteradas=new HashSet<String>();
        while(true){
            long[] maior={cursor};
            jdbc.query("WITH lote AS (SELECT r.id_partida,b.nr_revisao,r.js_resultado FROM wilddraw_economia_recibo b JOIN wilddraw_economia_recibo_v2 r USING(id_partida,id_usuario) WHERE b.id_usuario=:u AND b.nr_revisao>:cursor ORDER BY b.nr_revisao LIMIT 16) SELECT l.nr_revisao,l.id_partida,g.x->>'id',(g.x->>'capitulo')::integer,(g.x->>'evento')::bigint,g.x->>'bioma',g.x->>'fonte' FROM lote l LEFT JOIN LATERAL jsonb_array_elements(l.js_resultado->'loot') WITH ORDINALITY g(x,n) ON true ORDER BY l.nr_revisao,g.n",
                Map.of("u",u,"cursor",cursor),r->{
                maior[0]=Math.max(maior[0],r.getLong(1));if(r.getString(3)==null)return;
                var saque=new Saque(r.getObject(2,UUID.class),r.getString(3),r.getInt(4),r.getLong(5),r.getString(6),r.getString(7));
                if(!Set.of("elite","chefe").contains(saque.fonte)||!WilddrawEconomiaProgressaoDados.BIOMAS.contains(saque.bioma)||!saque.loot.equals("loot:"+saque.partida.toString().replace("-","")+":0:"+saque.capitulo+":"+saque.evento))throw new IllegalStateException("Saque oficial invalido");
                String g=gemaDoSaque(saque);int q=g!=null&&estoque.get(g)<99?1:0;
                if(q>0){estoque.put(g,estoque.get(g)+1);alteradas.add(g);}
                if(gravar){var a=new HashMap<String,Object>();a.put("u",u);a.put("p",saque.partida);a.put("loot",saque.loot);a.put("gema",g);a.put("q",q);
                    jdbc.update("INSERT INTO wilddraw_economia_gema_saque(id_usuario,id_partida,cd_loot,cd_gema,nr_quantidade) VALUES(:u,:p,:loot,:gema,:q)",a);}
            });
            if(maior[0]==cursor)break;cursor=maior[0];
        }
        if(gravar){
            for(String g:alteradas)jdbc.update("INSERT INTO wilddraw_economia_gema_estoque(id_usuario,cd_gema,nr_quantidade) VALUES(:u,:g,:q) ON CONFLICT(id_usuario,cd_gema) DO UPDATE SET nr_quantidade=EXCLUDED.nr_quantidade",Map.of("u",u,"g",g,"q",estoque.get(g)));
            if(cursor>inicial)jdbc.update("INSERT INTO wilddraw_economia_gema_cursor(id_usuario,nr_revisao) VALUES(:u,:r) ON CONFLICT(id_usuario) DO UPDATE SET nr_revisao=EXCLUDED.nr_revisao",Map.of("u",u,"r",cursor));
        }
        return Map.copyOf(estoque);
    }
    boolean consumir(long u,String gema,int anterior){
        return anterior>0&&jdbc.update("UPDATE wilddraw_economia_gema_estoque SET nr_quantidade=nr_quantidade-1 WHERE id_usuario=:u AND cd_gema=:g AND nr_quantidade=:q",Map.of("u",u,"g",gema,"q",anterior))==1;
    }
    Map<String,Map<Integer,String>> pecas(long u){
        var p=new HashMap<String,Map<Integer,String>>();
        jdbc.query("SELECT cd_item,nr_encaixe,cd_efeito FROM wilddraw_economia_aprimoramento WHERE id_usuario=:u",Map.of("u",u),r->{p.computeIfAbsent(r.getString(1),k->new HashMap<>()).put(r.getInt(2),r.getString(3));});
        return p;
    }
    void aplicar(long u,String item,int encaixe,String efeito){
        jdbc.update("INSERT INTO wilddraw_economia_aprimoramento(id_usuario,cd_item,nr_encaixe,cd_efeito) VALUES(:u,:i,:e,:f) ON CONFLICT(id_usuario,cd_item,nr_encaixe) DO UPDATE SET cd_efeito=EXCLUDED.cd_efeito",Map.of("u",u,"i",item,"e",encaixe,"f",efeito));
    }
    Optional<Registro> registro(long u,UUID op){
        return jdbc.query("SELECT * FROM wilddraw_economia_recibo_aprimoramento WHERE id_usuario=:u AND id_operacao=:op",Map.of("u",u,"op",op),(r,n)->{
            var p=new Pedido(r.getObject("id_operacao",UUID.class),r.getString("cd_versao"),r.getString("cd_item"),r.getInt("nr_encaixe"),r.getString("cd_efeito"),r.getString("cd_moeda"),r.getInt("nr_nivel_base"),r.getLong("nr_revisao_base"));
            var x=r.getBoolean("bl_abandonada")?null:new Resultado(r.getString("cd_ficha"),r.getLong("nr_revisao"),r.getInt("nr_preco"),r.getLong("nr_moedas"),r.getLong("nr_diamantes"),r.getObject("nr_gemas",Integer.class));
            return new Registro(p,x);
        }).stream().findFirst();
    }
    void inserir(long u,Pedido p,Resultado r,Instant agora){
        var a=new HashMap<String,Object>();a.put("u",u);a.put("op",p.operacao);a.put("v",p.versao);a.put("i",p.item);a.put("e",p.encaixe);a.put("f",p.efeito);a.put("m",p.moeda);a.put("n",p.nivel);a.put("base",p.base);a.put("ab",r==null);a.put("agora",agora.atOffset(ZoneOffset.UTC));
        a.put("ficha",r==null?null:r.ficha);a.put("rev",r==null?null:r.revisao);a.put("preco",r==null?null:r.preco);a.put("moedas",r==null?null:r.moedas);a.put("diamantes",r==null?null:r.diamantes);a.put("gemas",r==null?null:r.gemas);
        jdbc.update("INSERT INTO wilddraw_economia_recibo_aprimoramento(id_usuario,id_operacao,cd_versao,cd_item,nr_encaixe,cd_efeito,cd_moeda,nr_nivel_base,nr_revisao_base,bl_abandonada,cd_ficha,nr_revisao,nr_preco,nr_moedas,nr_diamantes,nr_gemas,dh_operacao) VALUES(:u,:op,:v,:i,:e,:f,:m,:n,:base,:ab,:ficha,:rev,:preco,:moedas,:diamantes,:gemas,:agora)",a);
    }
}
