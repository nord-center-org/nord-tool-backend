package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.wilddraw.WilddrawDescarteOficialCatalogo;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import lombok.Value;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import java.sql.*;
import java.time.*;
import java.util.*;

/** Q56/Q57: mercado de itens oficiais e permuta direta por código privado.
 * Todos os valores e a posse são conferidos novamente na aceitação. Não há saldo real. */
public class WilddrawComercioOficialServico {
    private static final long MAX=9007199254740991L;
    private static final int MAX_OFERTAS=5,MAX_DIA=5;
    private final AutorizacaoService auth;
    private final WilddrawSaveDados saves;
    private final WilddrawEconomiaDados dados;
    private final WilddrawEconomiaProgressaoDados progresso;
    private final WilddrawDescarteOficialDados descarte;
    private final NamedParameterJdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final Clock clock;
    WilddrawComercioOficialServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,WilddrawEconomiaProgressaoDados progresso,NamedParameterJdbcTemplate jdbc,TransactionTemplate tx,Clock clock){
        this.auth=auth;this.saves=saves;this.dados=dados;this.progresso=progresso;this.jdbc=jdbc;this.descarte=new WilddrawDescarteOficialDados(jdbc);this.tx=tx;this.clock=clock;
    }
    @Value private static class Linha {UUID id;long vendedor;UUID operacao;String item;String ficha;String modalidade;int preco;String desejada;String estado;Instant expira;}
    @Value public static class Oferta {UUID id;String item;String ficha;String modalidade;int preco;String desejada;String estado;String expiraEm;boolean minha;int taxaVendedor;int taxaComprador;}
    @Value public static class Disponivel {String item;String ficha;int minimo;int maximo;int taxaPermuta;}
    @Value public static class Cotacao {long revisaoCarteira;long moedas;boolean liberada;List<Disponivel> itens;List<Oferta> minhas;List<Oferta> mercado;}
    @Value private static class Transacao {UUID oferta;UUID operacao;long comprador;long vendedor;String itemA;String itemB;String novoA;String novoB;String fichaA;String fichaB;int preco;int taxaVendedor;int taxaComprador;long baseComprador;long baseVendedor;long moedasComprador;long moedasVendedor;Instant data;}
    @Value public static class Recibo {UUID oferta;UUID operacao;String papel;String itemEntregue;String fichaEntregue;String itemRecebido;String fichaRecebida;int preco;int taxa;long revisaoCarteira;long moedas;String ocorreuEm;boolean idempotente;}
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Cotacao cotar(){long u=usuario(Acao.LEITURA);return WilddrawLeituraTransacional.executar(tx,()->{
        Instant agora=clock.instant();var c=dados.carteira(u);boolean liberada=progresso.campanha(u,false).isPresent()&&!partidaAtiva(u,agora);
        var itens=progresso.itens(u);var fav=descarte.favoritos(u);var ref=descarte.reforcados(u);var eq=new HashSet<>(progresso.equipados(u).values());
        var possiveis=new ArrayList<Disponivel>();for(var i:itens)if(elegivel(i,itens,fav,ref,eq))possiveis.add(new Disponivel(i.getId(),i.getFicha(),minimo(i.getFicha()),maximo(i.getFicha()),taxaPermuta(i.getFicha())));
        var minhas=jdbc.query("SELECT * FROM wilddraw_comercio_oferta WHERE id_vendedor=:u ORDER BY dh_criacao DESC LIMIT 50",Map.of("u",u),(rs, numeroDaLinha)->linha(rs)).stream().map(o->visao(o,u,agora)).collect(java.util.stream.Collectors.toList());
        var mercado=jdbc.query("SELECT * FROM wilddraw_comercio_oferta WHERE cd_estado='ABERTA' AND cd_modalidade='MERCADO' AND dh_expiracao>:agora AND id_vendedor<>:u ORDER BY dh_criacao DESC LIMIT 50",Map.of("u",u,"agora",data(agora)),(rs, numeroDaLinha)->linha(rs)).stream().map(o->visao(o,u,agora)).collect(java.util.stream.Collectors.toList());
        return new Cotacao(c.getRevisao(),c.getMoedas(),liberada,List.copyOf(possiveis),List.copyOf(minhas),List.copyOf(mercado));
    });}
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Oferta consultar(UUID id){long u=usuario(Acao.LEITURA);return WilddrawLeituraTransacional.executar(tx,()->visao(oferta(id,false),u,clock.instant()));}
    public Oferta publicar(UUID op,String item,String modalidade,int preco,String desejada){long u=usuario(Acao.ESCRITA);validarId(item);if(op==null||modalidade==null||!Set.of("MERCADO","DIRETO").contains(modalidade)||preco<0||preco>1000000||desejada!=null&&!WilddrawDescarteOficialCatalogo.elegivel(desejada))throw invalido();
        return tx.execute(st->{saves.bloquear(u);Instant agora=clock.instant();var existente=jdbc.query("SELECT * FROM wilddraw_comercio_oferta WHERE id_vendedor=:u AND id_operacao=:o",Map.of("u",u,"o",op),(rs, numeroDaLinha)->linha(rs)).stream().findFirst();
            if(existente.isPresent()){var a=existente.get();if(!a.getItem().equals(item)||!a.getModalidade().equals(modalidade)||a.getPreco()!=preco||!Objects.equals(a.getDesejada(),desejada))throw conflito("UUID ja utilizado.");return visao(a,u,agora);}
            protegerConta(u,agora);var i=exigirElegivel(u,item);
            if(preco>0){if(desejada!=null||preco<minimo(i.getFicha())||preco>maximo(i.getFicha()))throw conflito("Preco fora da faixa do catalogo.");}
            else if(!"DIRETO".equals(modalidade)||desejada==null||desejada.equals(i.getFicha())||!equivalente(i.getFicha(),desejada))throw conflito("Permuta requer fichas diferentes de valores proximos.");
            jdbc.update("UPDATE wilddraw_comercio_oferta SET cd_estado='CANCELADA',dh_encerramento=:agora WHERE id_vendedor=:u AND cd_estado='ABERTA' AND dh_expiracao<=:agora",Map.of("u",u,"agora",data(agora)));
            long abertas=jdbc.queryForObject("SELECT count(*) FROM wilddraw_comercio_oferta WHERE id_vendedor=:u AND cd_estado='ABERTA'",Map.of("u",u),Long.class);if(abertas>=MAX_OFERTAS)throw conflito("Limite de ofertas abertas.");
            if(Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM wilddraw_comercio_oferta WHERE id_vendedor=:u AND cd_item=:i AND cd_estado='ABERTA')",Map.of("u",u,"i",item),Boolean.class)))throw conflito("Item ja anunciado.");
            UUID id=UUID.randomUUID();var params=param("id",id,"u",u,"o",op,"i",item,"f",i.getFicha(),"m",modalidade,"p",preco,"d",desejada,"a",data(agora),"e",data(agora.plus(Duration.ofHours(24))));
            jdbc.update("INSERT INTO wilddraw_comercio_oferta(id_oferta,id_vendedor,id_operacao,cd_item,cd_ficha,cd_modalidade,nr_preco,cd_ficha_desejada,dh_criacao,dh_expiracao) VALUES(:id,:u,:o,:i,:f,:m,:p,:d,:a,:e)",params);
            return visao(oferta(id,false),u,agora);
        });
    }
    public Oferta cancelar(UUID id){long u=usuario(Acao.ESCRITA);return tx.execute(st->{saves.bloquear(u);Instant agora=clock.instant();var o=oferta(id,true);if(o.getVendedor()!=u)throw invalido();if("CONCLUIDA".equals(o.getEstado()))throw conflito("Oferta ja concluida.");if("ABERTA".equals(o.getEstado()))jdbc.update("UPDATE wilddraw_comercio_oferta SET cd_estado='CANCELADA',dh_encerramento=:a WHERE id_oferta=:id",Map.of("a",data(agora),"id",id));return visao(oferta(id,false),u,agora);});}
    public Recibo aceitar(UUID op,UUID id,long base,String itemPermuta){long comprador=usuario(Acao.ESCRITA);if(op==null||id==null||base<0||base>=MAX)throw invalido();if(itemPermuta!=null)validarId(itemPermuta);
        // Identidade do vendedor só vem da oferta persistida; a client não escolhe a conta.
        var previa=oferta(id,false);long vendedor=previa.getVendedor();if(vendedor==comprador)throw conflito("Nao pode negociar consigo mesmo.");
        return tx.execute(st->{long primeiro=Math.min(vendedor,comprador),segundo=Math.max(vendedor,comprador);saves.bloquear(primeiro);saves.bloquear(segundo);
            var anterior=reciboPorOperacao(comprador,op);if(anterior.isPresent()){var r=anterior.get();if(!r.getOferta().equals(id)||r.getBaseComprador()!=base||!Objects.equals(r.getItemB(),itemPermuta))throw conflito("UUID ja utilizado.");return visaoRecibo(r,comprador,true);}
            Instant agora=clock.instant();protegerConta(primeiro,agora);protegerConta(segundo,agora);var o=oferta(id,true);
            if(o.getVendedor()!=vendedor||!"ABERTA".equals(o.getEstado())||!o.getExpira().isAfter(agora))throw conflito("Oferta indisponivel.");
            limiteDia(vendedor,agora);limiteDia(comprador,agora);
            var i=exigirElegivel(vendedor,o.getItem());if(!i.getFicha().equals(o.getFicha()))throw conflito("Item alterado.");
            WilddrawEconomiaProgressaoDados.Item outro=null;int taxaV,taxaC;
            if(o.getPreco()>0){if(itemPermuta!=null||o.getDesejada()!=null||o.getPreco()<minimo(i.getFicha())||o.getPreco()>maximo(i.getFicha())||progresso.vagas(comprador)<1)throw conflito("Compra indisponivel.");taxaV=taxa(o.getPreco());taxaC=0;}
            else{if(itemPermuta==null)throw conflito("Escolha o item da permuta.");outro=exigirElegivel(comprador,itemPermuta);if(!outro.getFicha().equals(o.getDesejada())||!equivalente(i.getFicha(),outro.getFicha()))throw conflito("Permuta alterada.");taxaV=taxaPermuta(i.getFicha());taxaC=taxaPermuta(outro.getFicha());}
            var c1=dados.bloquearCarteira(primeiro);var c2=dados.bloquearCarteira(segundo);var cv=vendedor==primeiro?c1:c2;var cc=comprador==primeiro?c1:c2;
            if(cc.getRevisao()!=base||cv.getRevisao()>=MAX||cc.getRevisao()>=MAX||cc.getMoedas()<o.getPreco()+taxaC||cv.getMoedas()+o.getPreco()<taxaV||cv.getMoedas()>MAX-(o.getPreco()-taxaV))throw conflito("Carteira alterada ou saldo insuficiente.");
            var nv=new WilddrawEconomiaDados.Carteira(cv.getRevisao()+1,cv.getMoedas()+o.getPreco()-taxaV,cv.getDiamantes());var nc=new WilddrawEconomiaDados.Carteira(cc.getRevisao()+1,cc.getMoedas()-o.getPreco()-taxaC,cc.getDiamantes());
            if(!remover(vendedor,i)||outro!=null&&!remover(comprador,outro))throw conflito("Item alterado.");
            String novoA="troca:"+id+":a",novoB=outro==null?null:"troca:"+id+":b";inserir(comprador,novoA,i.getFicha(),agora);if(outro!=null)inserir(vendedor,novoB,outro.getFicha(),agora);
            if(!dados.atualizarCarteira(vendedor,cv.getRevisao(),nv)||!dados.atualizarCarteira(comprador,cc.getRevisao(),nc))throw conflito("Carteira alterada.");
            jdbc.update("INSERT INTO wilddraw_comercio_recibo(id_oferta,id_comprador,id_vendedor,id_operacao,cd_item_vendedor,cd_item_comprador,cd_novo_comprador,cd_novo_vendedor,nr_preco,nr_taxa_vendedor,nr_taxa_comprador,nr_base_comprador,nr_base_vendedor,nr_moedas_comprador,nr_moedas_vendedor,dh_operacao) VALUES(:id,:c,:v,:op,:ia,:ib,:na,:nb,:p,:tv,:tc,:bc,:bv,:mc,:mv,:a)",param("id",id,"c",comprador,"v",vendedor,"op",op,"ia",i.getId(),"ib",itemPermuta,"na",novoA,"nb",novoB,"p",o.getPreco(),"tv",taxaV,"tc",taxaC,"bc",base,"bv",cv.getRevisao(),"mc",nc.getMoedas(),"mv",nv.getMoedas(),"a",data(agora)));
            consumir(vendedor,i.getId(),id);if(outro!=null){consumir(comprador,outro.getId(),id);jdbc.update("UPDATE wilddraw_comercio_oferta SET cd_estado='CANCELADA',dh_encerramento=:a WHERE id_vendedor=:u AND cd_item=:i AND cd_estado='ABERTA'",Map.of("a",data(agora),"u",comprador,"i",outro.getId()));}
            if(jdbc.update("UPDATE wilddraw_comercio_oferta SET cd_estado='CONCLUIDA',dh_encerramento=:a WHERE id_oferta=:id AND cd_estado='ABERTA'",Map.of("id",id,"a",data(agora)))!=1)throw conflito("Oferta alterada.");
            return visaoRecibo(reciboPorOperacao(comprador,op).orElseThrow(),comprador,false);
        });
    }
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<Recibo> historico(){long u=usuario(Acao.LEITURA);return WilddrawLeituraTransacional.executar(tx,()->jdbc.query("SELECT r.*,o.cd_ficha,o.cd_ficha_desejada FROM wilddraw_comercio_recibo r JOIN wilddraw_comercio_oferta o USING(id_oferta) WHERE r.id_comprador=:u OR r.id_vendedor=:u ORDER BY r.dh_operacao DESC LIMIT 50",Map.of("u",u),(rs, numeroDaLinha)->transacao(rs)).stream().map(r->visaoRecibo(r,u,true)).collect(java.util.stream.Collectors.toList()));}
    private void protegerConta(long u,Instant agora){progresso.campanha(u,true).orElseThrow(WilddrawComercioOficialServico::invalido);jdbc.update("INSERT INTO wilddraw_partida_mutex(id_usuario) VALUES(:u) ON CONFLICT DO NOTHING",Map.of("u",u));jdbc.queryForObject("SELECT id_usuario FROM wilddraw_partida_mutex WHERE id_usuario=:u FOR UPDATE",Map.of("u",u),Long.class);if(partidaAtiva(u,agora))throw conflito("Finalize a partida oficial antes da troca.");}
    private boolean partidaAtiva(long u,Instant agora){return dados.aberta(u).isPresent()||Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM wilddraw_sala_reserva s WHERE s.id_usuario=:u AND s.dh_expira>:a) OR EXISTS(SELECT 1 FROM wilddraw_evento_tentativa t JOIN wilddraw_evento e USING(cd_edicao) WHERE t.id_usuario=:u AND t.nr_pontuacao IS NULL AND e.dh_fim>:a AND COALESCE(t.dh_expiracao,t.dh_inicio+INTERVAL '2 hours')>:a)",Map.of("u",u,"a",data(agora)),Boolean.class));}
    private void limiteDia(long u,Instant agora){long n=jdbc.queryForObject("SELECT count(*) FROM wilddraw_comercio_recibo WHERE (id_comprador=:u OR id_vendedor=:u) AND dh_operacao>:a",Map.of("u",u,"a",data(agora.minus(Duration.ofHours(24)))),Long.class);if(n>=MAX_DIA)throw conflito("Limite de trocas nas ultimas 24h.");}
    private WilddrawEconomiaProgressaoDados.Item exigirElegivel(long u,String id){var i=progresso.item(u,id).orElseThrow(WilddrawComercioOficialServico::invalido);if(!elegivel(i,progresso.itens(u),descarte.favoritos(u),descarte.reforcados(u),new HashSet<>(progresso.equipados(u).values())))throw conflito("Somente equipamento repetido, desprotegido e sem aprimoramentos.");return i;}
    private static boolean elegivel(WilddrawEconomiaProgressaoDados.Item i,List<WilddrawEconomiaProgressaoDados.Item> itens,Set<String> fav,Set<String> ref,Set<String> eq){return Set.of("LOOT","COMERCIO","COMPRA","FORJA").contains(i.getOrigem())&&Set.of("BOLSA","DEPOSITO").contains(i.getLocal())&&WilddrawDescarteOficialCatalogo.elegivel(i.getFicha())&&!fav.contains(i.getId())&&!ref.contains(i.getId())&&!eq.contains(i.getId())&&itens.stream().anyMatch(x->!x.getId().equals(i.getId())&&x.getFicha().equals(i.getFicha())&&Set.of("BOLSA","DEPOSITO").contains(x.getLocal()));}
    private boolean remover(long u,WilddrawEconomiaProgressaoDados.Item i){return jdbc.update("DELETE FROM wilddraw_economia_item i WHERE i.id_usuario=:u AND i.cd_item=:i AND i.cd_ficha=:f AND i.cd_origem IN ('LOOT','COMERCIO','COMPRA','FORJA') AND i.cd_local IN ('BOLSA','DEPOSITO') AND NOT EXISTS(SELECT 1 FROM wilddraw_economia_equipado e WHERE e.id_usuario=i.id_usuario AND e.cd_item=i.cd_item) AND NOT EXISTS(SELECT 1 FROM wilddraw_economia_favorito f WHERE f.id_usuario=i.id_usuario AND f.cd_item=i.cd_item) AND NOT EXISTS(SELECT 1 FROM wilddraw_economia_reforco r WHERE r.id_usuario=i.id_usuario AND r.cd_item=i.cd_item AND r.nr_nivel>0)",Map.of("u",u,"i",i.getId(),"f",i.getFicha()))==1;}
    private void inserir(long u,String id,String ficha,Instant agora){if(progresso.vagas(u)<1)throw conflito("Inventario cheio.");int bolsa=jdbc.queryForObject("SELECT count(*)::integer FROM wilddraw_economia_item WHERE id_usuario=:u AND cd_local='BOLSA'",Map.of("u",u),Integer.class);jdbc.update("INSERT INTO wilddraw_economia_item(id_usuario,cd_item,cd_ficha,cd_origem,cd_local,dh_criacao) VALUES(:u,:id,:f,'COMERCIO',:l,:a)",Map.of("u",u,"id",id,"f",ficha,"l",bolsa<120?"BOLSA":"DEPOSITO","a",data(agora)));}
    private void consumir(long u,String id,UUID oferta){jdbc.update("INSERT INTO wilddraw_comercio_consumido(id_usuario,cd_item,id_oferta) VALUES(:u,:i,:o)",Map.of("u",u,"i",id,"o",oferta));}
    private Linha oferta(UUID id,boolean lock){if(id==null)throw invalido();return jdbc.query("SELECT * FROM wilddraw_comercio_oferta WHERE id_oferta=:id"+(lock?" FOR UPDATE":""),Map.of("id",id),(rs, numeroDaLinha)->linha(rs)).stream().findFirst().orElseThrow(WilddrawComercioOficialServico::invalido);}
    private Linha linha(ResultSet r)throws SQLException{return new Linha(r.getObject("id_oferta",UUID.class),r.getLong("id_vendedor"),r.getObject("id_operacao",UUID.class),r.getString("cd_item"),r.getString("cd_ficha"),r.getString("cd_modalidade"),r.getInt("nr_preco"),r.getString("cd_ficha_desejada"),r.getString("cd_estado"),r.getObject("dh_expiracao",OffsetDateTime.class).toInstant());}
    private Optional<Transacao> reciboPorOperacao(long u,UUID op){return jdbc.query("SELECT r.*,o.cd_ficha,o.cd_ficha_desejada FROM wilddraw_comercio_recibo r JOIN wilddraw_comercio_oferta o USING(id_oferta) WHERE r.id_comprador=:u AND r.id_operacao=:op",Map.of("u",u,"op",op),(rs, numeroDaLinha)->transacao(rs)).stream().findFirst();}
    private Transacao transacao(ResultSet r)throws SQLException{return new Transacao(r.getObject("id_oferta",UUID.class),r.getObject("id_operacao",UUID.class),r.getLong("id_comprador"),r.getLong("id_vendedor"),r.getString("cd_item_vendedor"),r.getString("cd_item_comprador"),r.getString("cd_novo_comprador"),r.getString("cd_novo_vendedor"),r.getString("cd_ficha"),r.getString("cd_ficha_desejada"),r.getInt("nr_preco"),r.getInt("nr_taxa_vendedor"),r.getInt("nr_taxa_comprador"),r.getLong("nr_base_comprador"),r.getLong("nr_base_vendedor"),r.getLong("nr_moedas_comprador"),r.getLong("nr_moedas_vendedor"),r.getObject("dh_operacao",OffsetDateTime.class).toInstant());}
    private static Oferta visao(Linha o,long u,Instant agora){boolean minha=o.getVendedor()==u;String estado="ABERTA".equals(o.getEstado())&&!o.getExpira().isAfter(agora)?"EXPIRADA":o.getEstado();return new Oferta(o.getId(),minha?o.getItem():null,o.getFicha(),o.getModalidade(),o.getPreco(),o.getDesejada(),estado,o.getExpira().toString(),minha,o.getPreco()>0?taxa(o.getPreco()):taxaPermuta(o.getFicha()),o.getPreco()>0?0:taxaPermuta(o.getDesejada()));}
    private static Recibo visaoRecibo(Transacao r,long u,boolean idem){boolean v=u==r.getVendedor();return new Recibo(r.getOferta(),v?null:r.getOperacao(),v?"VENDEDOR":"COMPRADOR",v?r.getItemA():r.getItemB(),v?r.getFichaA():r.getFichaB(),v?r.getNovoB():r.getNovoA(),v?r.getFichaB():r.getFichaA(),r.getPreco(),v?r.getTaxaVendedor():r.getTaxaComprador(),(v?r.getBaseVendedor():r.getBaseComprador())+1,v?r.getMoedasVendedor():r.getMoedasComprador(),r.getData().toString(),idem);}
    static int minimo(String f){return (WilddrawDescarteOficialCatalogo.credito(f)*5+3)/4;}
    static int maximo(String f){return WilddrawDescarteOficialCatalogo.credito(f)*15/8;}
    static int taxa(int p){return Math.max(1,(p*3+99)/100);}
    static int taxaPermuta(String f){return taxa(WilddrawDescarteOficialCatalogo.credito(f));}
    static boolean equivalente(String a,String b){int x=WilddrawDescarteOficialCatalogo.credito(a),y=WilddrawDescarteOficialCatalogo.credito(b);return x>0&&y>0&&x<=2*y&&y<=2*x;}
    private static Map<String,Object> param(Object... pares){var m=new HashMap<String,Object>();for(int i=0;i<pares.length;i+=2)m.put((String)pares[i],pares[i+1]);return m;}
    private long usuario(Acao a){return auth.exigir(Modulo.GAMES,a).getId();}
    private static OffsetDateTime data(Instant a){return a.atOffset(ZoneOffset.UTC);}
    private static void validarId(String id){if(id==null||!id.matches("[a-z0-9:-]{1,160}"))throw invalido();}
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_COMERCIO_INVALIDO","Oferta ou parametro invalido.");}
    private static ConflitoException conflito(String m){return new ConflitoException("WILDDRAW_COMERCIO_CONFLITO",m);}
}