package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.*;
import br.com.nord_tool_backend.security.*;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.impl.WilddrawReforcoOficialDados.*;
import lombok.Value;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;
import java.util.*;

/** Comandos oficiais de reforco, com emissao nova suspensivel e recibos recuperaveis. */
public class WilddrawReforcoOficialServico {
    static final String VERSAO="reforco-v1";
    private static final long MAX=9007199254740991L;
    private final AutorizacaoService auth;private final WilddrawSaveDados saves;private final WilddrawEconomiaDados dados;
    private final WilddrawEconomiaProgressaoDados progresso;private final WilddrawReforcoOficialDados reforco;private final WilddrawCatalogoEconomiaV3 catalogo;
    private final TransactionTemplate tx;private final Clock clock;private final boolean novosPermitidos;
    WilddrawReforcoOficialServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,WilddrawEconomiaProgressaoDados progresso,WilddrawReforcoOficialDados reforco,WilddrawCatalogoEconomiaV3 catalogo,TransactionTemplate tx,Clock clock){
        this(auth,saves,dados,progresso,reforco,catalogo,tx,clock,true);
    }
    WilddrawReforcoOficialServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,WilddrawEconomiaProgressaoDados progresso,WilddrawReforcoOficialDados reforco,WilddrawCatalogoEconomiaV3 catalogo,TransactionTemplate tx,Clock clock,boolean novosPermitidos){
        this.auth=auth;this.saves=saves;this.dados=dados;this.progresso=progresso;this.reforco=reforco;this.catalogo=catalogo;this.tx=tx;this.clock=clock;this.novosPermitidos=novosPermitidos;
    }
    @Value public static class Oferta {String item;String ficha;int nivel;Integer moedas;Integer diamantes;boolean disponivel;}
    @Value public static class Cotacao {String versao;long revisaoCarteira;long moedas;long diamantes;boolean liberada;List<Oferta> itens;}
    @Value public static class Recibo {UUID operacao;String versao;String item;String moeda;int nivelBase;long revisaoBase;boolean abandonada;String ficha;Integer nivel;Integer preco;Long revisaoCarteira;Long moedas;Long diamantes;boolean idempotente;}
    public Cotacao cotar(){
        long u=usuario(Acao.LEITURA);return WilddrawLeituraTransacional.executar(tx,()->{var camp=progresso.campanha(u,false);var c=dados.carteira(u);var niveis=reforco.niveis(u);var lista=new ArrayList<Oferta>();boolean livre=novosPermitidos&&camp.isPresent()&&dados.aberta(u).isEmpty();
            for(var i:progresso.itens(u)){var f=catalogo.ficha(i.getFicha());if(f.isEmpty())continue;int n=niveis.getOrDefault(i.getId(),0);boolean pode=livre&&"BOLSA".equals(i.getLocal())&&n<5;
                lista.add(new Oferta(i.getId(),i.getFicha(),n,n<5?f.get().getReforcoMoedas().get(n):null,n<5?f.get().getReforcoDiamantes().get(n):null,pode));}
            return new Cotacao(VERSAO,c.getRevisao(),c.getMoedas(),c.getDiamantes(),livre,List.copyOf(lista));});
    }
    public Recibo consultar(UUID op){if(op==null)throw invalido();return WilddrawLeituraTransacional.executar(tx,()->reforco.registro(usuario(Acao.LEITURA),op).map(r->recibo(r,true)).orElse(null));}
    public Recibo executar(UUID op,String v,String id,String moeda,int nivel,long base){return operar(op,v,id,moeda,nivel,base,false);}
    public Recibo abandonar(UUID op,String v,String id,String moeda,int nivel,long base){return operar(op,v,id,moeda,nivel,base,true);}
    private Recibo operar(UUID op,String v,String id,String moeda,int nivel,long base,boolean abandono){
        long u=usuario(Acao.ESCRITA);
        if(op==null||!VERSAO.equals(v)||id==null||!id.matches("[a-z0-9:-]{1,160}")||moeda==null||!Set.of("MOEDAS","DIAMANTES").contains(moeda)||nivel<0||nivel>=5||base<0||base>=MAX)throw invalido();
        var p=new Pedido(op,v,id,moeda,nivel,base);
        return tx.execute(st->{saves.bloquear(u);var anterior=reforco.registro(u,op);
            if(anterior.isPresent()){var r=anterior.get();if(!p.equals(r.getPedido()))throw conflito("UUID ja utilizado.");if(r.getResultado()==null&&!abandono)throw conflito("Pedido encerrado.");return recibo(r,true);}
            progresso.campanha(u,true).orElseThrow(WilddrawReforcoOficialServico::invalido);
            if(abandono){reforco.inserir(u,p,null,clock.instant());return recibo(new Registro(p,null),false);}
            if(!novosPermitidos)throw conflito("Novos reforcos temporariamente suspensos.");
            if(dados.aberta(u).isPresent())throw conflito("Finalize a tentativa antes do reforco.");
            var c=dados.bloquearCarteira(u);if(c.getRevisao()!=base)throw conflito("Carteira alterada.");
            var i=progresso.item(u,id).orElseThrow(WilddrawReforcoOficialServico::invalido);if(!"BOLSA".equals(i.getLocal()))throw conflito("Retire a peca para a mochila.");
            var f=catalogo.ficha(i.getFicha()).orElseThrow(WilddrawReforcoOficialServico::invalido);
            if(reforco.nivel(u,id)!=nivel)throw conflito("Nivel alterado.");
            boolean d="DIAMANTES".equals(moeda);int preco=d?f.getReforcoDiamantes().get(nivel):f.getReforcoMoedas().get(nivel);
            if(d?c.getDiamantes()<preco:c.getMoedas()<preco)throw conflito("Saldo insuficiente.");
            if(!reforco.avancar(u,id,nivel))throw conflito("Nivel alterado.");
            var nova=new WilddrawEconomiaDados.Carteira(base+1,c.getMoedas()-(d?0:preco),c.getDiamantes()-(d?preco:0));
            if(!dados.atualizarCarteira(u,base,nova))throw conflito("Carteira alterada.");
            var r=new Resultado(i.getFicha(),nivel+1,preco,nova.getRevisao(),nova.getMoedas(),nova.getDiamantes());
            reforco.inserir(u,p,r,clock.instant());return recibo(new Registro(p,r),false);
        });
    }
    private static Recibo recibo(Registro r,boolean idem){var p=r.getPedido();var x=r.getResultado();return new Recibo(p.getOperacao(),p.getVersao(),p.getItem(),p.getMoeda(),p.getNivelBase(),p.getRevisaoBase(),x==null,x==null?null:x.getFicha(),x==null?null:x.getNivel(),x==null?null:x.getPreco(),x==null?null:x.getRevisao(),x==null?null:x.getMoedas(),x==null?null:x.getDiamantes(),idem);}
    private long usuario(Acao a){return auth.exigir(Modulo.GAMES,a).getId();}
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_REFORCO_INVALIDO","Pedido de reforco invalido.");}
    private static ConflitoException conflito(String s){return new ConflitoException("WILDDRAW_REFORCO_CONFLITO",s);}
}
