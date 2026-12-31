package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.wilddraw.WilddrawMercadorRegionalCatalogo;

import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.security.*;
import br.com.nord_tool_backend.service.AutorizacaoService;
import lombok.Value;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.*;

/** Primeira fatia: equipamentos basicos comprovados no catalogo do motor V2.
 * Preco e estoque congelados na versao. Nenhum custo real ou desconto nao verificado. */
public class WilddrawLojaOficialServico {
    static final String VERSAO="loja-base-v1";
    static final int ESTOQUE=3;
    private static final long MAX_REV=9007199254740991L;
    private static final ZoneId BRASILIA=ZoneId.of("America/Sao_Paulo");
    private static final Map<String,Integer> PRECOS=Map.of("arco-freixo",90,"capuz-linho",55,"gibao-couro",100,"luvas-costura",65,"calcas-viagem",60,"botas-vereda",65,"manto-viajante",70);
    private final AutorizacaoService auth;private final WilddrawSaveDados saves;private final WilddrawEconomiaDados dados;
    private final WilddrawEconomiaProgressaoDados progresso;private final WilddrawLojaOficialDados loja;private final TransactionTemplate tx;private final Clock clock;
    private final boolean regionaisAtivos;
    WilddrawLojaOficialServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,WilddrawEconomiaProgressaoDados progresso,WilddrawLojaOficialDados loja,WilddrawCatalogoEconomiaV2 catalogo,TransactionTemplate tx,Clock clock){this(auth,saves,dados,progresso,loja,catalogo,tx,clock,false);}
    WilddrawLojaOficialServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,WilddrawEconomiaProgressaoDados progresso,WilddrawLojaOficialDados loja,WilddrawCatalogoEconomiaV2 catalogo,TransactionTemplate tx,Clock clock,boolean regionaisAtivos){
        this.auth=auth;this.saves=saves;this.dados=dados;this.progresso=progresso;this.loja=loja;this.tx=tx;this.clock=clock;this.regionaisAtivos=regionaisAtivos;
        if(!PRECOS.keySet().stream().allMatch(catalogo::conhecida)||(regionaisAtivos&&!WilddrawMercadorRegionalCatalogo.produtos().stream().allMatch(catalogo::conhecida)))throw new IllegalStateException("Catalogo oficial divergente");
    }
    @Value public static class Oferta {String produto;int preco;int restante;}
    @Value public static class Cotacao {String versao;String dia;long revisaoCarteira;long moedas;long diamantes;boolean liberada;boolean espaco;List<Oferta> ofertas;}
    @Value public static class OfertaRegional {String produto;String bioma;int preco;int restante;int tier;boolean liberada;boolean ativa;}
    @Value public static class CotacaoRegional {String versao;String dia;long revisaoCarteira;long moedas;long diamantes;boolean liberada;boolean espaco;List<OfertaRegional> ofertas;}
    @Value public static class Recibo {UUID operacao;String versao;String dia;String produto;String item;String local;int preco;long revisaoBase;long revisaoCarteira;long moedas;long diamantes;int restante;boolean idempotente;}
    @Value public static class Abandono {UUID operacao;String versao;String dia;String produto;long revisaoBase;Recibo recibo;}
    public Cotacao cotar(){
        long u=usuario(Acao.LEITURA);
        return WilddrawLeituraTransacional.executar(tx,()->{var c=progresso.campanha(u,false);var carteira=dados.carteira(u);LocalDate dia=dia();
            var ofertas=new ArrayList<Oferta>();PRECOS.keySet().stream().sorted().forEach(p->ofertas.add(new Oferta(p,PRECOS.get(p),Math.max(0,ESTOQUE-loja.vendidos(u,dia,p)))));
            return new Cotacao(VERSAO,dia.toString(),carteira.getRevisao(),carteira.getMoedas(),carteira.getDiamantes(),c.isPresent()&&!dados.aberta(u).isPresent(),c.isPresent()&&loja.destino(u)!=null,List.copyOf(ofertas));});
    }
    public CotacaoRegional cotarRegionais(){
        long u=usuario(Acao.LEITURA);if(!regionaisAtivos)throw invalido();
        return WilddrawLeituraTransacional.executar(tx,()->{var c=progresso.campanha(u,false);var carteira=dados.carteira(u);var d=dia();
            var reputacao=progresso.capitulosConcluidosPorBioma(u);var ofertas=new ArrayList<OfertaRegional>();var vendidos=loja.vendidosDia(u,d);
            for(String p:WilddrawMercadorRegionalCatalogo.produtos()){
                String b=WilddrawMercadorRegionalCatalogo.bioma(p);int tier=WilddrawMercadorRegionalCatalogo.tier(reputacao.getOrDefault(b,0));boolean ativa=WilddrawMercadorRegionalCatalogo.ativa(p,d);
                ofertas.add(new OfertaRegional(p,b,WilddrawMercadorRegionalCatalogo.preco(tier),Math.max(0,1-vendidos.getOrDefault(p,0)),tier,tier>0,ativa));
            }
            return new CotacaoRegional(WilddrawMercadorRegionalCatalogo.VERSAO,d.toString(),carteira.getRevisao(),carteira.getMoedas(),carteira.getDiamantes(),c.isPresent()&&dados.aberta(u).isEmpty(),c.isPresent()&&loja.destino(u)!=null,List.copyOf(ofertas));
        });
    }
    public Recibo consultar(UUID op){
        long u=usuario(Acao.LEITURA);if(op==null)throw invalido();return WilddrawLeituraTransacional.executar(tx,()->loja.compra(u,op).map(c->recibo(c,true)).orElse(null));
    }
    public Recibo comprar(UUID op,String versao,LocalDate dia,String produto,long base){
        long u=usuario(Acao.ESCRITA);validar(op,versao,dia,produto,base);
        return tx.execute(st->{saves.bloquear(u);
            var anterior=loja.compra(u,op);if(anterior.isPresent()){
                var c=anterior.get();exigirMesmoPedido(versao,dia,produto,base,c.getVersao(),c.getDia(),c.getProduto(),c.getRevisaoBase());
                return recibo(c,true);
            }
            if(loja.abandono(u,op).isPresent())throw conflito("Pedido encerrado sem compra.");
            if(!VERSAO.equals(versao)&&!regionaisAtivos)throw conflito("Mercadores desabilitados para novas compras.");
            if(!dia.equals(dia()))throw conflito("As ofertas viraram. Atualize a loja.");
            if(dados.aberta(u).isPresent())throw conflito("Finalize a tentativa antes da compra.");
            progresso.campanha(u,true).orElseThrow(WilddrawLojaOficialServico::invalido);
            var carteira=dados.bloquearCarteira(u);if(carteira.getRevisao()!=base)throw conflito("Carteira alterada. Atualize a cotacao.");
            int preco,estoque;
            if(VERSAO.equals(versao)){preco=PRECOS.get(produto);estoque=ESTOQUE;}
            else{
                var reputacao=progresso.capitulosConcluidosPorBioma(u);
                int tier=WilddrawMercadorRegionalCatalogo.tier(reputacao.getOrDefault(WilddrawMercadorRegionalCatalogo.bioma(produto),0));
                if(tier==0||!WilddrawMercadorRegionalCatalogo.ativa(produto,dia))throw conflito("Mercador nao liberado ou oferta fora da rotacao.");
                preco=WilddrawMercadorRegionalCatalogo.preco(tier);estoque=WilddrawMercadorRegionalCatalogo.ESTOQUE;
            }
            int restante=estoque-loja.vendidos(u,dia,produto);if(restante<=0)throw conflito("Estoque esgotado.");
            if(carteira.getMoedas()<preco)throw conflito("Moedas insuficientes.");
            String local=loja.destino(u);if(local==null)throw conflito("Bolsa e deposito cheios.");
            var nova=new WilddrawEconomiaDados.Carteira(base+1,carteira.getMoedas()-preco,carteira.getDiamantes());
            var c=new WilddrawLojaOficialDados.Compra(op,versao,dia,produto,"compra:"+op,local,preco,base,nova.getRevisao(),nova.getMoedas(),nova.getDiamantes(),restante-1);
            if(!dados.atualizarCarteira(u,base,nova))throw conflito("Carteira alterada.");loja.inserir(u,c,clock.instant());return recibo(c,false);
        });
    }
    /** Fence no mesmo lock do debito: se a compra ganhou, devolve o recibo.
     * Se o abandono ganhou, qualquer POST atrasado fica definitivamente recusado. */
    public Abandono abandonar(UUID op,String versao,LocalDate dia,String produto,long base){
        long u=usuario(Acao.ESCRITA);validar(op,versao,dia,produto,base);
        return tx.execute(st->{saves.bloquear(u);var comprado=loja.compra(u,op);
            if(comprado.isPresent()){var c=comprado.get();exigirMesmoPedido(versao,dia,produto,base,c.getVersao(),c.getDia(),c.getProduto(),c.getRevisaoBase());return new Abandono(op,versao,dia.toString(),produto,base,recibo(c,true));}
            progresso.campanha(u,true).orElseThrow(WilddrawLojaOficialServico::invalido);
            var anterior=loja.abandono(u,op);
            if(anterior.isPresent()){var a=anterior.get();exigirMesmoPedido(versao,dia,produto,base,a.getVersao(),a.getDia(),a.getProduto(),a.getRevisaoBase());}
            else loja.abandonar(u,new WilddrawLojaOficialDados.Abandono(op,versao,dia,produto,base),clock.instant());
            return new Abandono(op,versao,dia.toString(),produto,base,null);
        });
    }
    private void validar(UUID op,String versao,LocalDate dia,String produto,long base){boolean permitido=produto!=null&&(VERSAO.equals(versao)&&PRECOS.containsKey(produto)||WilddrawMercadorRegionalCatalogo.VERSAO.equals(versao)&&WilddrawMercadorRegionalCatalogo.conhecida(produto));if(op==null||!permitido||dia==null||base<0||base>=MAX_REV)throw invalido();}
    private static void exigirMesmoPedido(String v,LocalDate d,String p,long b,String av,LocalDate ad,String ap,long ab){if(!v.equals(av)||!d.equals(ad)||!p.equals(ap)||b!=ab)throw conflito("UUID ja usado por outro pedido.");}
    private LocalDate dia(){return LocalDate.now(clock.withZone(BRASILIA));}
    private long usuario(Acao acao){return auth.exigir(Modulo.GAMES,acao).getId();}
    private static Recibo recibo(WilddrawLojaOficialDados.Compra c,boolean idem){return new Recibo(c.getOperacao(),c.getVersao(),c.getDia().toString(),c.getProduto(),c.getItem(),c.getLocal(),c.getPreco(),c.getRevisaoBase(),c.getRevisao(),c.getMoedas(),c.getDiamantes(),c.getRestante(),idem);}
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_LOJA_INVALIDA","Pedido oficial invalido.");}
    private static ConflitoException conflito(String s){return new ConflitoException("WILDDRAW_LOJA_CONFLITO",s);}
}
