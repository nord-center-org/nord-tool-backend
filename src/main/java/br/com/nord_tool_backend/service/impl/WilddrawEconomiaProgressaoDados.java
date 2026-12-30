package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.FalhaInternaException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import lombok.Value;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import java.time.*;
import java.util.*;

/** Draft V2: todas as escritas são chamadas com lock save -> ticket -> campanha/carteira.
 * Não importa inventário, XP ou progresso declarado pelo cliente. */
class WilddrawEconomiaProgressaoDados {
    static final List<String> BIOMAS=List.of("jardim","geada","eclipse","brejo-sinos","costa-afundada","mina-ambar","desfiladeiro-sal","forja-submersa","picos-vidro","deserto-cinza","falesias-cobre","biblioteca-viva","campo-esporos","bosque-invertido","bastilha-trovao","recife-madreperola","salao-espelhos","pomar-celeste","vale-ossadas","cratera-rubra");
    static final Map<String,String> CARGA_INICIAL=Map.of("arco","arco-freixo","cabeca","capuz-linho","torso","gibao-couro","maos","luvas-costura","pernas","calcas-viagem","pes","botas-vereda","manto","manto-viajante");
    private final NamedParameterJdbcTemplate jdbc;private final ObjectMapper json;
    WilddrawEconomiaProgressaoDados(NamedParameterJdbcTemplate jdbc,ObjectMapper json){this.jdbc=jdbc;this.json=json;}
    @Value static class Campanha {long raiz;int liberado;long xp;}
    @Value static class Capitulo {int numero;String bioma;boolean concluido;}
    @Value static class Regra {int capitulo;String bioma;boolean repeticao;Map<String,String> carga;int vagas;}
    @Value static class Item {String id;String ficha;String origem;String local;}
    Optional<Campanha> campanha(long u,boolean lock){
        return jdbc.query("SELECT nr_raiz,nr_capitulo_liberado,nr_xp_jornada FROM wilddraw_economia_campanha WHERE id_usuario=:u"+(lock?" FOR UPDATE":""),
            Map.of("u",u),(rs,n)->new Campanha(rs.getLong(1),rs.getInt(2),rs.getLong(3))).stream().findFirst();
    }
    Campanha iniciar(long u,long raiz,Instant agora){
        if(jdbc.update("INSERT INTO wilddraw_economia_campanha(id_usuario,nr_raiz) VALUES(:u,:raiz) ON CONFLICT DO NOTHING",Map.of("u",u,"raiz",raiz))==1){
            inserirCapitulo(u,1,"jardim");
            for(var e:CARGA_INICIAL.entrySet()){
                String id="inicio:"+e.getValue();
                jdbc.update("INSERT INTO wilddraw_economia_item(id_usuario,cd_item,cd_ficha,cd_origem,cd_local,dh_criacao) VALUES(:u,:id,:ficha,'INICIO','BOLSA',:agora)",Map.of("u",u,"id",id,"ficha",e.getValue(),"agora",data(agora)));
                jdbc.update("INSERT INTO wilddraw_economia_equipado(id_usuario,cd_slot,cd_item) VALUES(:u,:slot,:id)",Map.of("u",u,"slot",e.getKey(),"id",id));
            }
        }
        return campanha(u,true).orElseThrow();
    }
    private void inserirCapitulo(long u,int n,String b){
        jdbc.update("INSERT INTO wilddraw_economia_capitulo(id_usuario,nr_capitulo,cd_bioma) VALUES(:u,:n,:b)",Map.of("u",u,"n",n,"b",b));
    }
    Optional<Capitulo> capitulo(long u,int n){
        return jdbc.query("SELECT nr_capitulo,cd_bioma,id_partida_conclusao IS NOT NULL FROM wilddraw_economia_capitulo WHERE id_usuario=:u AND nr_capitulo=:n",Map.of("u",u,"n",n),
            (rs,i)->new Capitulo(rs.getInt(1),rs.getString(2),rs.getBoolean(3))).stream().findFirst();
    }
    List<Capitulo> capitulos(long u){
        return jdbc.query("SELECT nr_capitulo,cd_bioma,id_partida_conclusao IS NOT NULL FROM wilddraw_economia_capitulo WHERE id_usuario=:u ORDER BY nr_capitulo",Map.of("u",u),
            (rs,i)->new Capitulo(rs.getInt(1),rs.getString(2),rs.getBoolean(3)));
    }
    Map<String,Integer> capitulosConcluidosPorBioma(long u){
        Map<String,Integer> r=new HashMap<>();
        jdbc.query("SELECT cd_bioma,LEAST(count(*),3)::integer FROM wilddraw_economia_capitulo WHERE id_usuario=:u AND id_partida_conclusao IS NOT NULL GROUP BY cd_bioma",Map.of("u",u),rs->{r.put(rs.getString(1),rs.getInt(2));});
        return Map.copyOf(r);
    }
    Map<String,String> carga(long u){
        // Somente itens possuídos, na bolsa. Um item não pode ocupar dois slots (FK/UNIQUE).
        Map<String,String> carga=new LinkedHashMap<>();
        jdbc.query("SELECT e.cd_slot,i.cd_ficha FROM wilddraw_economia_equipado e JOIN wilddraw_economia_item i USING(id_usuario,cd_item) WHERE e.id_usuario=:u AND i.cd_local='BOLSA' ORDER BY e.cd_slot",Map.of("u",u),
            rs->{carga.put(rs.getString(1),rs.getString(2));});
        return Map.copyOf(carga);
    }
    Map<String,String> equipados(long u){
        Map<String,String> resultado=new LinkedHashMap<>();
        jdbc.query("SELECT cd_slot,cd_item FROM wilddraw_economia_equipado WHERE id_usuario=:u ORDER BY cd_slot",Map.of("u",u),rs->{resultado.put(rs.getString(1),rs.getString(2));});
        return Map.copyOf(resultado);
    }
    List<Item> itens(long u){
        return jdbc.query("SELECT cd_item,cd_ficha,cd_origem,cd_local FROM wilddraw_economia_item WHERE id_usuario=:u ORDER BY cd_item",Map.of("u",u),
            (rs,n)->new Item(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4)));
    }
    Optional<Item> item(long u,String id){
        return jdbc.query("SELECT cd_item,cd_ficha,cd_origem,cd_local FROM wilddraw_economia_item WHERE id_usuario=:u AND cd_item=:id",Map.of("u",u,"id",id),
            (rs,n)->new Item(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4))).stream().findFirst();
    }
    Optional<String> slotDoItem(long u,String id){
        return jdbc.query("SELECT cd_slot FROM wilddraw_economia_equipado WHERE id_usuario=:u AND cd_item=:id",Map.of("u",u,"id",id),(rs,n)->rs.getString(1)).stream().findFirst();
    }
    void equipar(long u,String slot,String id){
        jdbc.update("INSERT INTO wilddraw_economia_equipado(id_usuario,cd_slot,cd_item) VALUES(:u,:slot,:id) ON CONFLICT(id_usuario,cd_slot) DO UPDATE SET cd_item=EXCLUDED.cd_item",Map.of("u",u,"slot",slot,"id",id));
    }
    void desequipar(long u,String slot){
        jdbc.update("DELETE FROM wilddraw_economia_equipado WHERE id_usuario=:u AND cd_slot=:slot",Map.of("u",u,"slot",slot));
    }
    boolean mover(long u,Item item,String local){
        if(item.local.equals(local))return true;
        if(contar(u,local)>=("BOLSA".equals(local)?120:360))return false;
        return jdbc.update("UPDATE wilddraw_economia_item SET cd_local=:destino WHERE id_usuario=:u AND cd_item=:id AND cd_local=:origem",
            Map.of("u",u,"id",item.id,"origem",item.local,"destino",local))==1;
    }
    private int contar(long u,String local){
        return Objects.requireNonNull(jdbc.queryForObject("SELECT count(*)::integer FROM wilddraw_economia_item WHERE id_usuario=:u AND cd_local=:local",Map.of("u",u,"local",local),Integer.class));
    }
    int vagas(long u){return Math.max(0,120-contar(u,"BOLSA"))+Math.max(0,360-contar(u,"DEPOSITO"));}
    void inserirItem(long u,UUID tentativa,String id,String ficha,String origem,Instant agora){
        String local=contar(u,"BOLSA")<120?"BOLSA":contar(u,"DEPOSITO")<360?"DEPOSITO":"PENDENTE";
        jdbc.update("INSERT INTO wilddraw_economia_item(id_usuario,cd_item,cd_ficha,cd_origem,cd_local,id_partida,dh_criacao) VALUES(:u,:id,:ficha,:origem,:local,:p,:agora)",
            Map.of("u",u,"id",id,"ficha",ficha,"origem",origem,"local",local,"p",tentativa,"agora",data(agora)));
    }
    void inserirRegra(long u,UUID id,Regra r){
        jdbc.update("INSERT INTO wilddraw_economia_regra_v2(id_partida,id_usuario,nr_capitulo,cd_bioma,bl_repeticao,nr_vagas_loot,js_carga) VALUES(:id,:u,:n,:b,:rep,:vagas,CAST(:carga AS jsonb))",
            Map.of("id",id,"u",u,"n",r.capitulo,"b",r.bioma,"rep",r.repeticao,"vagas",r.vagas,"carga",serializar(r.carga)));
    }
    Optional<Regra> regra(long u,UUID id){
        return jdbc.query("SELECT nr_capitulo,cd_bioma,bl_repeticao,js_carga::text,nr_vagas_loot FROM wilddraw_economia_regra_v2 WHERE id_usuario=:u AND id_partida=:id",
            Map.of("u",u,"id",id),(rs,n)->new Regra(rs.getInt(1),rs.getString(2),rs.getBoolean(3),lerCarga(rs.getString(4)),rs.getInt(5))).stream().findFirst();
    }
    boolean concluir(long u,UUID id,Campanha c,Capitulo atual,int xp,Instant agora){
        if(atual.concluido||atual.numero!=c.liberado||xp<0||c.xp>9007199254740991L-xp)return false;
        if(jdbc.update("UPDATE wilddraw_economia_capitulo SET id_partida_conclusao=:id,dh_conclusao=:agora WHERE id_usuario=:u AND nr_capitulo=:n AND id_partida_conclusao IS NULL",
            Map.of("id",id,"agora",data(agora),"u",u,"n",atual.numero))!=1)return false;
        int proximo=Math.min(1_000_000,atual.numero+1);
        if(jdbc.update("UPDATE wilddraw_economia_campanha SET nr_capitulo_liberado=:prox,nr_xp_jornada=:xp WHERE id_usuario=:u AND nr_capitulo_liberado=:n AND nr_xp_jornada=:base",
            Map.of("prox",proximo,"xp",c.xp+xp,"u",u,"n",atual.numero,"base",c.xp))!=1)return false;
        if(proximo>atual.numero)inserirCapitulo(u,proximo,proximoBioma(c.raiz,proximo,atual.bioma));
        return true;
    }
    /** Java reproduz Math.imul/>>>0 do gerador já aprovado; catálogo e ordem congelados. */
    static String proximoBioma(long raiz,int capitulo,String anterior){
        if(raiz<0||raiz>0xffffffffL||capitulo<2||!BIOMAS.contains(anterior))throw new IllegalArgumentException("rota inválida");
        int s=((int)raiz+(capitulo-1)*0x9e3779b9)^0x1f02ab7c;
        int estado=s+0x6D2B79F5,t=(estado^(estado>>>15))*(1|estado);
        t=(t+(t^(t>>>7))*(61|t))^t;
        long u=Integer.toUnsignedLong(t^(t>>>14));int i=(int)(u*(BIOMAS.size()-1)/4294967296L);
        var opcoes=new ArrayList<>(BIOMAS);opcoes.remove(anterior);return opcoes.get(i);
    }
    void inserirRecibo(long u,UUID id,int xp,int moedas,WilddrawReplayEconomiaV2Client.Resultado resultado){
        jdbc.update("INSERT INTO wilddraw_economia_recibo_v2(id_partida,id_usuario,nr_xp,nr_moedas_conclusao,js_resultado) VALUES(:id,:u,:xp,:m,CAST(:r AS jsonb))",
            Map.of("id",id,"u",u,"xp",xp,"m",moedas,"r",serializar(resultado)));
        // DDL152 opcional: conceder apenas gemas derivadas do recibo terminal, na mesma transacao.
        var aprimoramentos=new WilddrawAprimoramentosOficiaisDados(jdbc);if(aprimoramentos.disponivel())aprimoramentos.estoque(u,true);
    }
    Optional<JsonNode> resultado(long u,UUID id){
        return jdbc.query("SELECT js_resultado::text FROM wilddraw_economia_recibo_v2 WHERE id_usuario=:u AND id_partida=:id",Map.of("u",u,"id",id),(rs,n)->lerJson(rs.getString(1))).stream().findFirst();
    }
    private String serializar(Object v){try{return json.writeValueAsString(v);}catch(tools.jackson.core.JacksonException e){throw new FalhaInternaException(e);}}
    private JsonNode lerJson(String v){try{return json.readTree(v);}catch(tools.jackson.core.JacksonException e){throw new FalhaInternaException(e);}}
    private Map<String,String> lerCarga(String v){try{return Map.copyOf(json.readValue(v,new TypeReference<Map<String,String>>(){}));}catch(tools.jackson.core.JacksonException e){throw new FalhaInternaException(e);}}
    private static OffsetDateTime data(Instant v){return v.atOffset(ZoneOffset.UTC);}
}
