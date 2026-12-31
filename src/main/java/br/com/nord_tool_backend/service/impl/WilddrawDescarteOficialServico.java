package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.wilddraw.WilddrawDescarteOficialCatalogo;

import br.com.nord_tool_backend.exception.*;
import br.com.nord_tool_backend.security.*;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.impl.WilddrawDescarteOficialDados.*;
import lombok.Value;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;
import java.util.*;

public class WilddrawDescarteOficialServico {
    static final String VERSAO="descarte-v1";
    private static final long MAX=9007199254740991L;
    private static final Set<String> ACAO=Set.of("VENDER","DESMONTAR");
    private final AutorizacaoService auth;private final WilddrawSaveDados saves;private final WilddrawEconomiaDados dados;
    private final WilddrawEconomiaProgressaoDados progresso;private final WilddrawDescarteOficialDados descarte;
    private final TransactionTemplate tx;private final Clock clock;
    WilddrawDescarteOficialServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,WilddrawEconomiaProgressaoDados progresso,WilddrawDescarteOficialDados descarte,WilddrawCatalogoEconomiaV2 catalogo,TransactionTemplate tx,Clock clock){
        this.auth=auth;this.saves=saves;this.dados=dados;this.progresso=progresso;this.descarte=descarte;this.tx=tx;this.clock=clock;
        if(!WilddrawDescarteOficialCatalogo.fichas().stream().allMatch(catalogo::conhecida))throw new IllegalStateException("Catalogo de descarte divergente");
    }
    @Value public static class Oferta {String item;String ficha;String local;boolean favorito;boolean protegida;int credito;String material;int quantidade;}
    @Value public static class Cotacao {String versao;long revisaoCarteira;long moedas;long diamantes;boolean liberada;List<Oferta> itens;Map<String,Integer> materiais;}
    @Value public static class Recibo {UUID operacao;String versao;String acao;String item;long revisaoBase;boolean abandonada;String ficha;Long revisaoCarteira;Long moedas;Long diamantes;Integer credito;String material;Integer quantidade;boolean idempotente;}
    @Value public static class Favorito {String item;boolean favorito;}
    public Cotacao cotar(){
        long u=usuario(Acao.LEITURA);
        return WilddrawLeituraTransacional.executar(tx,()->{var camp=progresso.campanha(u,false);var c=dados.carteira(u);var favoritos=descarte.favoritos(u);var reforcados=descarte.reforcados(u);var equipados=new HashSet<>(progresso.equipados(u).values());var m=descarte.materiais(u);
            var lista=new ArrayList<Oferta>();boolean liberada=camp.isPresent()&&dados.aberta(u).isEmpty();
            for(var i:progresso.itens(u)){boolean fav=favoritos.contains(i.getId()),p=reforcados.contains(i.getId())||protegida(i,fav,equipados.contains(i.getId()));
                String material=p?null:WilddrawDescarteOficialCatalogo.material(i.getFicha());
                lista.add(new Oferta(i.getId(),i.getFicha(),i.getLocal(),fav,p,p?0:WilddrawDescarteOficialCatalogo.credito(i.getFicha()),material,material==null?0:m.getOrDefault(material,0)));
            }
            return new Cotacao(VERSAO,c.getRevisao(),c.getMoedas(),c.getDiamantes(),liberada,List.copyOf(lista),m);
        });
    }
    public Favorito favoritar(String id,boolean favorito){
        long u=usuario(Acao.ESCRITA);validarItem(id);
        return tx.execute(st->{protegerConta(u);var i=progresso.item(u,id).orElseThrow(WilddrawDescarteOficialServico::invalido);
            if("PENDENTE".equals(i.getLocal()))throw conflito("Receba o equipamento antes de marcar favorito.");
            descarte.favoritar(u,id,favorito);return new Favorito(id,favorito);
        });
    }
    public Recibo consultar(UUID op){if(op==null)throw invalido();return WilddrawLeituraTransacional.executar(tx,()->descarte.registro(usuario(Acao.LEITURA),op).map(r->recibo(r,true)).orElse(null));}
    public Recibo executar(UUID op,String v,String acao,String id,long base){return operar(op,v,acao,id,base,false);}
    public Recibo abandonar(UUID op,String v,String acao,String id,long base){return operar(op,v,acao,id,base,true);}
    private Recibo operar(UUID op,String v,String acao,String id,long base,boolean abandono){
        long u=usuario(Acao.ESCRITA);validarItem(id);
        if(op==null||!VERSAO.equals(v)||acao==null||!ACAO.contains(acao)||base<0||base>=MAX)throw invalido();
        var p=new Pedido(op,v,acao,id,base);
        return tx.execute(st->{saves.bloquear(u);var anterior=descarte.registro(u,op);
            if(anterior.isPresent()){var r=anterior.get();if(!p.equals(r.getPedido()))throw conflito("UUID ja utilizado.");
                if(r.getResultado()==null&&!abandono)throw conflito("Pedido encerrado sem alteracao.");return recibo(r,true);}
            progresso.campanha(u,true).orElseThrow(WilddrawDescarteOficialServico::invalido);
            if(abandono){descarte.inserir(u,p,null,clock.instant());return recibo(new Registro(p,null),false);}
            if(dados.aberta(u).isPresent())throw conflito("Finalize a tentativa antes de alterar o inventario.");
            var c=dados.bloquearCarteira(u);if(c.getRevisao()!=base)throw conflito("Carteira alterada.");
            var i=progresso.item(u,id).orElseThrow(WilddrawDescarteOficialServico::invalido);
            if(descarte.reforcados(u).contains(id)||protegida(i,descarte.favoritos(u).contains(id),progresso.slotDoItem(u,id).isPresent()))throw conflito("Equipamento protegido.");
            int credito="VENDER".equals(acao)?WilddrawDescarteOficialCatalogo.credito(i.getFicha()):0;
            String material="DESMONTAR".equals(acao)?WilddrawDescarteOficialCatalogo.material(i.getFicha()):null;Integer quantidade=null;
            if(c.getMoedas()>MAX-credito)throw conflito("Limite da carteira.");
            if(material!=null){int atual=descarte.materiais(u).getOrDefault(material,0);if(!descarte.acrescentarMaterial(u,material,atual))throw conflito("Limite do material.");quantidade=atual+1;}
            if(!descarte.remover(u,i))throw conflito("Inventario alterado.");
            var nova=new WilddrawEconomiaDados.Carteira(base+1,c.getMoedas()+credito,c.getDiamantes());if(!dados.atualizarCarteira(u,base,nova))throw conflito("Carteira alterada.");
            var r=new Resultado(i.getFicha(),nova.getRevisao(),nova.getMoedas(),nova.getDiamantes(),credito,material,quantidade);
            descarte.inserir(u,p,r,clock.instant());return recibo(new Registro(p,r),false);
        });
    }
    private void protegerConta(long u){saves.bloquear(u);progresso.campanha(u,true).orElseThrow(WilddrawDescarteOficialServico::invalido);if(dados.aberta(u).isPresent())throw conflito("Finalize a tentativa antes de alterar o inventario.");}
    private static boolean protegida(WilddrawEconomiaProgressaoDados.Item i,boolean fav,boolean equipado){return fav||equipado||!Set.of("COMPRA","FORJA","LOOT","COMERCIO").contains(i.getOrigem())||!Set.of("BOLSA","DEPOSITO").contains(i.getLocal())||!WilddrawDescarteOficialCatalogo.elegivel(i.getFicha());}
    private static Recibo recibo(Registro r,boolean idem){var p=r.getPedido();var v=r.getResultado();return new Recibo(p.getOperacao(),p.getVersao(),p.getAcao(),p.getItem(),p.getBase(),v==null,v==null?null:v.getFicha(),v==null?null:v.getRevisao(),v==null?null:v.getMoedas(),v==null?null:v.getDiamantes(),v==null?null:v.getCredito(),v==null?null:v.getMaterial(),v==null?null:v.getQuantidade(),idem);}
    private long usuario(Acao a){return auth.exigir(Modulo.GAMES,a).getId();}
    private static void validarItem(String id){if(id==null||!id.matches("[a-z0-9:-]{1,160}"))throw invalido();}
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_DESCARTE_INVALIDO","Pedido de descarte invalido.");}
    private static ConflitoException conflito(String s){return new ConflitoException("WILDDRAW_DESCARTE_CONFLITO",s);}
}
