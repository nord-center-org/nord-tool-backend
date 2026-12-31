package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.*;
import br.com.nord_tool_backend.security.*;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.impl.WilddrawForjaRegionalDados.*;
import lombok.Value;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;
import java.util.*;

/** Receita oficial por bioma concluido. Sem materiais/importacao do cliente. */
public class WilddrawForjaRegionalServico {
    static final String VERSAO="forja-regional-v1";
    private static final long MAX=9007199254740991L;
    private final AutorizacaoService auth;private final WilddrawSaveDados saves;private final WilddrawEconomiaDados dados;
    private final WilddrawEconomiaProgressaoDados progresso;private final WilddrawForjaRegionalDados forja;private final WilddrawLojaOficialDados loja;private final WilddrawCatalogoEconomiaV3 catalogo;
    private final TransactionTemplate tx;private final Clock clock;private final boolean novosPermitidos;
    WilddrawForjaRegionalServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,WilddrawEconomiaProgressaoDados progresso,
            WilddrawForjaRegionalDados forja,WilddrawLojaOficialDados loja,WilddrawCatalogoEconomiaV3 catalogo,TransactionTemplate tx,Clock clock,boolean novosPermitidos){
        this.auth=auth;this.saves=saves;this.dados=dados;this.progresso=progresso;this.forja=forja;this.loja=loja;this.catalogo=catalogo;this.tx=tx;this.clock=clock;this.novosPermitidos=novosPermitidos;
    }
    @Value public static class Oferta {String bioma;String ficha;boolean descoberta;int fragmentos;int sucata;boolean disponivel;}
    @Value public static class Cotacao {String versao;long revisaoCarteira;long moedas;long diamantes;boolean liberada;List<Oferta> receitas;}
    @Value public static class Recibo {UUID operacao;String versao;String bioma;long revisaoBase;boolean abandonada;String ficha;String item;String local;Integer fragmentos;Integer sucata;Long revisaoCarteira;Long moedas;Long diamantes;boolean idempotente;}
    public Cotacao cotar(){
        long u=usuario(Acao.LEITURA);return WilddrawLeituraTransacional.executar(tx,()->{var camp=progresso.campanha(u,false);var c=dados.carteira(u);
            var biomas=progresso.capitulosConcluidosPorBioma(u);var m=forja.materiais(u);int sucata=m.getOrDefault("sucata-comum",0);
            boolean livre=novosPermitidos&&camp.isPresent()&&dados.aberta(u).isEmpty()&&loja.destino(u)!=null;
            var ofertas=new ArrayList<Oferta>();for(var r:catalogo.receitas()){
                int fragmentos=m.getOrDefault("fragmento:"+r.getBioma(),0);boolean descoberta=biomas.containsKey(r.getBioma());
                ofertas.add(new Oferta(r.getBioma(),r.getFicha(),descoberta,fragmentos,sucata,livre&&descoberta&&fragmentos>=2&&sucata>=1));
            }
            return new Cotacao(VERSAO,c.getRevisao(),c.getMoedas(),c.getDiamantes(),livre,List.copyOf(ofertas));
        });
    }
    public Recibo consultar(UUID op){if(op==null)throw invalido();return WilddrawLeituraTransacional.executar(tx,()->forja.registro(usuario(Acao.LEITURA),op).map(r->recibo(r,true)).orElse(null));}
    public Recibo executar(UUID op,String v,String bioma,long base){return operar(op,v,bioma,base,false);}
    public Recibo abandonar(UUID op,String v,String bioma,long base){return operar(op,v,bioma,base,true);}
    private Recibo operar(UUID op,String v,String bioma,long base,boolean abandono){
        long u=usuario(Acao.ESCRITA);
        if(op==null||!VERSAO.equals(v)||bioma==null||base<0||base>=MAX)throw invalido();
        var receita=catalogo.receita("regional-v1:"+bioma).orElseThrow(WilddrawForjaRegionalServico::invalido);var p=new Pedido(op,v,bioma,base);
        return tx.execute(st->{saves.bloquear(u);var anterior=forja.registro(u,op);
            if(anterior.isPresent()){var r=anterior.get();if(!p.equals(r.getPedido()))throw conflito("UUID ja utilizado.");if(r.getResultado()==null&&!abandono)throw conflito("Pedido encerrado.");return recibo(r,true);}
            progresso.campanha(u,true).orElseThrow(WilddrawForjaRegionalServico::invalido);
            if(abandono){forja.inserir(u,p,null,clock.instant());return recibo(new Registro(p,null),false);}
            if(!novosPermitidos||dados.aberta(u).isPresent())throw conflito("Forja indisponivel durante tentativa ou suspensao.");
            var c=dados.bloquearCarteira(u);if(c.getRevisao()!=base)throw conflito("Carteira alterada.");
            if(!progresso.capitulosConcluidosPorBioma(u).containsKey(bioma))throw conflito("Conclua um capitulo deste bioma.");
            var destino=loja.destino(u);if(destino==null)throw conflito("Inventario cheio.");
            var materiais=forja.materiais(u);
            for(var e:receita.getMateriais().entrySet())if(!forja.consumir(u,e.getKey(),e.getValue(),materiais.getOrDefault(e.getKey(),0)))throw conflito("Materiais insuficientes ou alterados.");
            var nova=new WilddrawEconomiaDados.Carteira(base+1,c.getMoedas(),c.getDiamantes());
            if(!dados.atualizarCarteira(u,base,nova))throw conflito("Carteira alterada.");
            var r=new Resultado(nova.getRevisao(),nova.getMoedas(),nova.getDiamantes(),materiais.get("fragmento:"+bioma)-2,materiais.get("sucata-comum")-1,"forja-regional:"+op,destino);
            forja.inserir(u,p,r,clock.instant());return recibo(new Registro(p,r),false);
        });
    }
    private static Recibo recibo(Registro r,boolean idem){var p=r.getPedido();var x=r.getResultado();return new Recibo(p.getOperacao(),p.getVersao(),p.getBioma(),p.getBase(),x==null,x==null?null:"forjado-"+p.getBioma(),x==null?null:x.getItem(),x==null?null:x.getLocal(),x==null?null:x.getFragmentos(),x==null?null:x.getSucata(),x==null?null:x.getRevisao(),x==null?null:x.getMoedas(),x==null?null:x.getDiamantes(),idem);}
    private long usuario(Acao a){return auth.exigir(Modulo.GAMES,a).getId();}
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_FORJA_REGIONAL_INVALIDA","Receita ou pedido invalido.");}
    private static ConflitoException conflito(String s){return new ConflitoException("WILDDRAW_FORJA_REGIONAL_CONFLITO",s);}
}
