package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.*;
import br.com.nord_tool_backend.security.*;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.impl.WilddrawAprimoramentosOficiaisDados.*;
import lombok.Value;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;
import java.util.*;

public class WilddrawAprimoramentosOficiaisServico {
    static final String VERSAO="aprimoramento-v1";
    private static final long MAX=9007199254740991L;
    private final AutorizacaoService auth;private final WilddrawSaveDados saves;private final WilddrawEconomiaDados dados;
    private final WilddrawEconomiaProgressaoDados progresso;private final WilddrawReforcoOficialDados reforco;private final WilddrawAprimoramentosOficiaisDados aprimoramentos;private final WilddrawCatalogoEconomiaV3 catalogo;
    private final TransactionTemplate tx;private final Clock clock;private final boolean novosPermitidos;
    WilddrawAprimoramentosOficiaisServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,WilddrawEconomiaProgressaoDados progresso,
            WilddrawReforcoOficialDados reforco,WilddrawAprimoramentosOficiaisDados aprimoramentos,WilddrawCatalogoEconomiaV3 catalogo,TransactionTemplate tx,Clock clock,boolean novosPermitidos){
        this.auth=auth;this.saves=saves;this.dados=dados;this.progresso=progresso;this.reforco=reforco;this.aprimoramentos=aprimoramentos;this.catalogo=catalogo;this.tx=tx;this.clock=clock;this.novosPermitidos=novosPermitidos;
    }
    @Value public static class Oferta {String item;String ficha;int nivel;String encanto;List<String> gemas;Set<String> encantos;int moedas;int diamantes;boolean disponivel;}
    @Value public static class Cotacao {String versao;long revisaoCarteira;long moedas;long diamantes;boolean liberada;Map<String,Integer> estoque;List<Oferta> itens;}
    @Value public static class Recibo {UUID operacao;String versao;String item;int encaixe;String efeito;String moeda;int nivelBase;long revisaoBase;boolean abandonada;String ficha;Integer preco;Long revisaoCarteira;Long moedas;Long diamantes;Integer gemas;boolean idempotente;}
    public Cotacao cotar(){
        long u=usuario(Acao.LEITURA);return WilddrawLeituraTransacional.executar(tx,()->{var camp=progresso.campanha(u,false);var c=dados.carteira(u);var niveis=reforco.niveis(u);var pecas=aprimoramentos.pecas(u);var estoque=aprimoramentos.estoque(u,false);
            boolean livre=novosPermitidos&&camp.isPresent()&&dados.aberta(u).isEmpty();var ofertas=new ArrayList<Oferta>();
            for(var i:progresso.itens(u)){var f=catalogo.ficha(i.getFicha());int nivel=niveis.getOrDefault(i.getId(),0);if(f.isEmpty()||nivel<1)continue;
                var ficha=f.get();var p=pecas.getOrDefault(i.getId(),Map.of());var gemas=new ArrayList<String>();
                for(int slot=0;slot<ficha.getEncaixes().get(nivel);slot++)gemas.add(p.get(slot));
                ofertas.add(new Oferta(i.getId(),i.getFicha(),nivel,p.get(-1),Collections.unmodifiableList(gemas),ficha.getEncantos(),ficha.getEncantoMoedas(),ficha.getEncantoDiamantes(),livre&&"BOLSA".equals(i.getLocal())));
            }
            return new Cotacao(VERSAO,c.getRevisao(),c.getMoedas(),c.getDiamantes(),livre,estoque,List.copyOf(ofertas));
        });
    }
    public Recibo consultar(UUID op){if(op==null)throw invalido();return WilddrawLeituraTransacional.executar(tx,()->aprimoramentos.registro(usuario(Acao.LEITURA),op).map(r->recibo(r,true)).orElse(null));}
    public Recibo executar(UUID op,String v,String id,int slot,String efeito,String moeda,int nivel,long base){return operar(op,v,id,slot,efeito,moeda,nivel,base,false);}
    public Recibo abandonar(UUID op,String v,String id,int slot,String efeito,String moeda,int nivel,long base){return operar(op,v,id,slot,efeito,moeda,nivel,base,true);}
    private Recibo operar(UUID op,String v,String id,int slot,String efeito,String moeda,int nivel,long base,boolean abandono){
        long u=usuario(Acao.ESCRITA);
        if(op==null||!VERSAO.equals(v)||id==null||!id.matches("[a-z0-9:-]{1,160}")||slot< -1||slot>2||efeito==null||moeda==null||nivel<1||nivel>5||base<0||base>=MAX||
           (slot==-1?!WilddrawAprimoramentosOficiaisDados.ENCANTOS.contains(efeito)||!Set.of("MOEDAS","DIAMANTES").contains(moeda):!WilddrawAprimoramentosOficiaisDados.GEMAS.contains(efeito)||!"GEMA".equals(moeda)))throw invalido();
        var p=new Pedido(op,v,id,slot,efeito,moeda,nivel,base);
        return tx.execute(st->{saves.bloquear(u);var anterior=aprimoramentos.registro(u,op);
            if(anterior.isPresent()){var r=anterior.get();if(!p.equals(r.getPedido()))throw conflito("UUID ja utilizado.");if(r.getResultado()==null&&!abandono)throw conflito("Pedido encerrado.");return recibo(r,true);}
            progresso.campanha(u,true).orElseThrow(WilddrawAprimoramentosOficiaisServico::invalido);
            if(abandono){aprimoramentos.inserir(u,p,null,clock.instant());return recibo(new Registro(p,null),false);}
            if(!novosPermitidos||dados.aberta(u).isPresent())throw conflito("Aprimoramento indisponivel durante tentativa ou suspensao.");
            var c=dados.bloquearCarteira(u);if(c.getRevisao()!=base)throw conflito("Carteira alterada.");
            var i=progresso.item(u,id).orElseThrow(WilddrawAprimoramentosOficiaisServico::invalido);
            if(!"BOLSA".equals(i.getLocal())||reforco.nivel(u,id)!=nivel)throw conflito("Posse, local ou nivel alterado.");
            var f=catalogo.ficha(i.getFicha()).orElseThrow(WilddrawAprimoramentosOficiaisServico::invalido);
            var atual=aprimoramentos.pecas(u).getOrDefault(id,Map.of());if(efeito.equals(atual.get(slot)))throw conflito("Efeito ja aplicado.");
            int preco=0;Integer gemas=null;long moedas=c.getMoedas(),diamantes=c.getDiamantes();
            var estoque=aprimoramentos.estoque(u,true);
            if(slot==-1){
                if(!f.getEncantos().contains(efeito))throw conflito("Encanto incompativel.");
                boolean d="DIAMANTES".equals(moeda);preco=d?f.getEncantoDiamantes():f.getEncantoMoedas();
                if(d?diamantes<preco:moedas<preco)throw conflito("Saldo insuficiente.");
                if(d)diamantes-=preco;else moedas-=preco;
            }else{
                if(slot>=f.getEncaixes().get(nivel))throw conflito("Encaixe ainda bloqueado.");
                int n=estoque.getOrDefault(efeito,0);if(!aprimoramentos.consumir(u,efeito,n))throw conflito("Gema insuficiente.");gemas=n-1;
            }
            // Substituir nao devolve gema ou custo, como no ledger local.
            aprimoramentos.aplicar(u,id,slot,efeito);
            var nova=new WilddrawEconomiaDados.Carteira(base+1,moedas,diamantes);
            if(!dados.atualizarCarteira(u,base,nova))throw conflito("Carteira alterada.");
            var r=new Resultado(i.getFicha(),nova.getRevisao(),preco,moedas,diamantes,gemas);
            aprimoramentos.inserir(u,p,r,clock.instant());return recibo(new Registro(p,r),false);
        });
    }
    private static Recibo recibo(Registro r,boolean idem){var p=r.getPedido();var x=r.getResultado();return new Recibo(p.getOperacao(),p.getVersao(),p.getItem(),p.getEncaixe(),p.getEfeito(),p.getMoeda(),p.getNivel(),p.getBase(),x==null,x==null?null:x.getFicha(),x==null?null:x.getPreco(),x==null?null:x.getRevisao(),x==null?null:x.getMoedas(),x==null?null:x.getDiamantes(),x==null?null:x.getGemas(),idem);}
    private long usuario(Acao a){return auth.exigir(Modulo.GAMES,a).getId();}
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_APRIMORAMENTO_INVALIDO","Pedido de aprimoramento invalido.");}
    private static ConflitoException conflito(String s){return new ConflitoException("WILDDRAW_APRIMORAMENTO_CONFLITO",s);}
}
