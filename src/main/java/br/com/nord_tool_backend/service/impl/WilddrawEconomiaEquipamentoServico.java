package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;

/** Draft sem rota: altera apenas posse oficial já concedida pelo replay. Nenhum
 * atributo, ficha, moeda, nível ou item novo é recebido como autoridade do cliente. */
public class WilddrawEconomiaEquipamentoServico {
    private static final Set<String> SLOTS=Set.of("arco","armaReserva","cabeca","torso","maos","pernas","pes","manto","amuleto","anel1","anel2");
    private final AutorizacaoService auth;private final WilddrawSaveDados saves;private final WilddrawEconomiaDados dados;
    private final WilddrawEconomiaProgressaoDados progresso;private final java.util.function.BiPredicate<String,String> encaixa;private final java.util.function.Predicate<String> conhecida;private final TransactionTemplate tx;
    WilddrawEconomiaEquipamentoServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,WilddrawEconomiaProgressaoDados progresso,WilddrawCatalogoEconomiaV2 catalogo,TransactionTemplate tx){
        this(auth,saves,dados,progresso,catalogo::encaixa,catalogo::conhecida,tx);
    }
    WilddrawEconomiaEquipamentoServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,WilddrawEconomiaProgressaoDados progresso,WilddrawCatalogoEconomiaV3 catalogo,TransactionTemplate tx){
        this(auth,saves,dados,progresso,(f,s)->catalogo.ficha(f).map(x->x.getSlots().contains(s)).orElse(false),f->catalogo.ficha(f).isPresent(),tx);
    }
    private WilddrawEconomiaEquipamentoServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,WilddrawEconomiaProgressaoDados progresso,java.util.function.BiPredicate<String,String> encaixa,java.util.function.Predicate<String> conhecida,TransactionTemplate tx){
        this.auth=auth;this.saves=saves;this.dados=dados;this.progresso=progresso;this.encaixa=encaixa;this.conhecida=conhecida;this.tx=tx;
    }
    public Map<String,String> equipar(String slot,String id){
        long u=usuario();validarSlot(slot);validarItem(id);
        return tx.execute(st->{
            proteger(u);
            var item=progresso.item(u,id).orElseThrow(WilddrawEconomiaEquipamentoServico::invalido);
            if(!"BOLSA".equals(item.getLocal())||!encaixa.test(item.getFicha(),slot))throw conflito("Item não pode ocupar esse slot.");
            var outro=progresso.slotDoItem(u,id);
            if(outro.isPresent()&&!outro.get().equals(slot))throw conflito("Item já equipado em outro slot.");
            progresso.equipar(u,slot,id);return progresso.carga(u);
        });
    }
    public Map<String,String> desequipar(String slot){
        long u=usuario();validarSlot(slot);
        if("arco".equals(slot))throw conflito("Mantenha uma arma principal equipada.");
        return tx.execute(st->{proteger(u);progresso.desequipar(u,slot);return progresso.carga(u);});
    }
    public WilddrawEconomiaProgressaoServico.ItemVisao mover(String id,String destino){
        long u=usuario();validarItem(id);if(destino==null||!Set.of("BOLSA","DEPOSITO").contains(destino))throw invalido();
        return tx.execute(st->{
            proteger(u);var item=progresso.item(u,id).orElseThrow(WilddrawEconomiaEquipamentoServico::invalido);
            if(!conhecida.test(item.getFicha()))throw invalido();
            if(!destino.equals(item.getLocal())&&progresso.slotDoItem(u,id).isPresent())throw conflito("Desequipe o item antes de guardar.");
            if(!progresso.mover(u,item,destino))throw conflito("Destino cheio ou inventário mudou.");
            var movido=progresso.item(u,id).orElseThrow(WilddrawEconomiaEquipamentoServico::invalido);return new WilddrawEconomiaProgressaoServico.ItemVisao(movido.getId(),movido.getFicha(),movido.getOrigem(),movido.getLocal());
        });
    }
    private void proteger(long u){
        saves.bloquear(u);
        if(dados.aberta(u).isPresent())throw conflito("Finalize ou abandone a tentativa antes de alterar equipamentos.");
        progresso.campanha(u,true).orElseThrow(WilddrawEconomiaEquipamentoServico::invalido);
    }
    private long usuario(){return auth.exigir(Modulo.GAMES,Acao.ESCRITA).getId();}
    private static void validarSlot(String s){if(s==null||!SLOTS.contains(s))throw invalido();}
    private static void validarItem(String s){if(s==null||!s.matches("[a-z0-9:-]{1,160}"))throw invalido();}
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_INVENTARIO_INVALIDO","Item ou slot inválido.");}
    private static ConflitoException conflito(String s){return new ConflitoException("WILDDRAW_ECONOMIA_CONFLITO",s);}
}
