package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.*;
import br.com.nord_tool_backend.security.*;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.impl.WilddrawOficinaOficialDados.*;
import lombok.Value;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.*;

/** Primeira receita oficial: duas madeiras e um fio fabricam o arco de freixo.
 * Saldo, estoque, receita, materiais e destino determinados no servidor. */
public class WilddrawOficinaOficialServico {
    static final String VERSAO="oficina-base-v1";
    private static final Set<String> MATERIAIS=Set.of("madeira-freixo","fio-linho");
    private static final int PRECO=30,ESTOQUE=8,MAX=99;
    private static final ZoneId BRASILIA=ZoneId.of("America/Sao_Paulo");
    private final AutorizacaoService auth;private final WilddrawSaveDados saves;private final WilddrawEconomiaDados dados;
    private final WilddrawEconomiaProgressaoDados progresso;private final WilddrawLojaOficialDados loja;
    private final WilddrawOficinaOficialDados oficina;private final TransactionTemplate tx;private final Clock clock;
    WilddrawOficinaOficialServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,WilddrawEconomiaProgressaoDados progresso,WilddrawLojaOficialDados loja,WilddrawOficinaOficialDados oficina,WilddrawCatalogoEconomiaV2 catalogo,TransactionTemplate tx,Clock clock){
        this.auth=auth;this.saves=saves;this.dados=dados;this.progresso=progresso;this.loja=loja;this.oficina=oficina;this.tx=tx;this.clock=clock;
        if(!catalogo.conhecida("arco-freixo"))throw new IllegalStateException("Receita de oficina divergente");
    }
    @Value public static class Oferta {String produto;int preco;int restante;int quantidade;}
    @Value public static class Cotacao {String versao;String dia;long revisaoCarteira;long moedas;long diamantes;boolean liberada;boolean espaco;List<Oferta> materiais;boolean podeForjar;}
    @Value public static class Recibo {UUID operacao;String versao;String dia;String acao;String produto;long revisaoBase;boolean abandonada;Long revisaoCarteira;Long moedas;Long diamantes;Integer madeira;Integer linho;Integer preco;Integer restante;String item;String local;boolean idempotente;}
    public Cotacao cotar(){
        long u=usuario(Acao.LEITURA);
        return WilddrawLeituraTransacional.executar(tx,()->{var c=progresso.campanha(u,false);var carteira=dados.carteira(u);var m=oficina.materiais(u);var d=dia();
            boolean liberada=c.isPresent()&&dados.aberta(u).isEmpty(),espaco=c.isPresent()&&loja.destino(u)!=null;
            return new Cotacao(VERSAO,d.toString(),carteira.getRevisao(),carteira.getMoedas(),carteira.getDiamantes(),liberada,espaco,
                List.of(new Oferta("madeira-freixo",PRECO,Math.max(0,ESTOQUE-oficina.vendidos(u,d,"madeira-freixo")),m.getMadeira()),new Oferta("fio-linho",PRECO,Math.max(0,ESTOQUE-oficina.vendidos(u,d,"fio-linho")),m.getLinho())),
                liberada&&espaco&&m.getMadeira()>=2&&m.getLinho()>=1);
        });
    }
    public Recibo consultar(UUID op){if(op==null)throw invalido();return WilddrawLeituraTransacional.executar(tx,()->oficina.registro(usuario(Acao.LEITURA),op).map(r->recibo(r,true)).orElse(null));}
    public Recibo executar(UUID op,String v,LocalDate d,String acao,String produto,long base){return operar(op,v,d,acao,produto,base,false);}
    public Recibo abandonar(UUID op,String v,LocalDate d,String acao,String produto,long base){return operar(op,v,d,acao,produto,base,true);}
    private Recibo operar(UUID op,String v,LocalDate d,String acao,String produto,long base,boolean abandono){
        long u=usuario(Acao.ESCRITA);
        if(op==null||!VERSAO.equals(v)||d==null||produto==null||base<0||base>=9007199254740991L||!("COMPRAR".equals(acao)&&MATERIAIS.contains(produto)||"FORJAR".equals(acao)&&"arco-freixo".equals(produto)))throw invalido();
        var p=new Pedido(op,v,d,acao,produto,base);
        return tx.execute(st->{saves.bloquear(u);
            var anterior=oficina.registro(u,op);
            if(anterior.isPresent()){
                var r=anterior.get();if(!p.equals(r.getPedido()))throw conflito("UUID ja usado por outro pedido.");
                if(r.getResultado()==null&&!abandono)throw conflito("Pedido encerrado sem alteracao.");
                return recibo(r,true);
            }
            progresso.campanha(u,true).orElseThrow(WilddrawOficinaOficialServico::invalido);
            if(abandono){oficina.inserir(u,p,null,clock.instant());return recibo(new Registro(p,null),false);}
            if(!d.equals(dia()))throw conflito("Atualize a cotacao da oficina.");
            if(dados.aberta(u).isPresent())throw conflito("Finalize a tentativa antes da oficina.");
            var c=dados.bloquearCarteira(u);if(c.getRevisao()!=base)throw conflito("Carteira alterada.");
            var m=oficina.materiais(u);Materiais novo;int preco;Integer restante=null;String item=null,local=null;
            if("COMPRAR".equals(acao)){
                int vendidos=oficina.vendidos(u,d,produto);if(vendidos>=ESTOQUE)throw conflito("Estoque esgotado.");
                if(c.getMoedas()<PRECO)throw conflito("Moedas insuficientes.");
                boolean madeira=produto.equals("madeira-freixo");
                if((madeira?m.getMadeira():m.getLinho())>=MAX)throw conflito("Limite de material atingido.");
                novo=new Materiais(m.getMadeira()+(madeira?1:0),m.getLinho()+(madeira?0:1));preco=PRECO;restante=ESTOQUE-vendidos-1;
            }else{
                if(m.getMadeira()<2||m.getLinho()<1)throw conflito("Materiais insuficientes.");
                local=loja.destino(u);if(local==null)throw conflito("Bolsa e deposito cheios.");
                novo=new Materiais(m.getMadeira()-2,m.getLinho()-1);preco=0;item="forja:"+op;
            }
            var nova=new WilddrawEconomiaDados.Carteira(base+1,c.getMoedas()-preco,c.getDiamantes());
            var result=new Resultado(nova.getRevisao(),nova.getMoedas(),nova.getDiamantes(),novo,preco,restante,item,local);
            if(!dados.atualizarCarteira(u,base,nova))throw conflito("Carteira alterada.");
            oficina.salvar(u,novo);oficina.inserir(u,p,result,clock.instant());
            return recibo(new Registro(p,result),false);
        });
    }
    private static Recibo recibo(Registro reg,boolean idem){var p=reg.getPedido();var r=reg.getResultado();return new Recibo(p.getOperacao(),p.getVersao(),p.getDia().toString(),p.getAcao(),p.getProduto(),p.getBase(),r==null,r==null?null:r.getRevisao(),r==null?null:r.getMoedas(),r==null?null:r.getDiamantes(),r==null?null:r.getMateriais().getMadeira(),r==null?null:r.getMateriais().getLinho(),r==null?null:r.getPreco(),r==null?null:r.getRestante(),r==null?null:r.getItem(),r==null?null:r.getLocal(),idem);}
    private LocalDate dia(){return LocalDate.now(clock.withZone(BRASILIA));}
    private long usuario(Acao a){return auth.exigir(Modulo.GAMES,a).getId();}
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_OFICINA_INVALIDA","Pedido oficial invalido.");}
    private static ConflitoException conflito(String s){return new ConflitoException("WILDDRAW_OFICINA_CONFLITO",s);}
}
