package br.com.nord_tool_backend.service.impl;

import org.springframework.transaction.annotation.Transactional;

import br.com.nord_tool_backend.exception.*;
import br.com.nord_tool_backend.repository.WilddrawEventoRepository;
import br.com.nord_tool_backend.security.*;
import br.com.nord_tool_backend.service.AutorizacaoService;
import lombok.Value;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.*;

/** Canonical competition rewards: only the account's confirmed entitlement can be selected. */
public class WilddrawReliquiaOficialServico {
    private final AutorizacaoService auth;private final WilddrawSaveDados saves;
    private final WilddrawEconomiaDados economia;private final WilddrawReliquiaOficialDados dados;
    private final WilddrawCompeticaoDados competicao;private final WilddrawCompeticaoPremiacao premiacao;
    private final TransactionTemplate tx;private final Clock clock;
    WilddrawReliquiaOficialServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados economia,
            WilddrawReliquiaOficialDados dados,WilddrawCompeticaoDados competicao,WilddrawEventoRepository cotas,
            TransactionTemplate tx,Clock clock){
        this.auth=auth;this.saves=saves;this.economia=economia;this.dados=dados;this.competicao=competicao;this.tx=tx;this.clock=clock;
        premiacao=new WilddrawCompeticaoPremiacao(competicao,cotas,tx,clock);
    }
    @Value public static class PremioVisao {String id;String nome;String raridade;String edicao;String tipo;Integer posicao;}
    @Value public static class Visao {List<PremioVisao> premios;String equipada;boolean partidaAberta;}
    @Transactional(readOnly = true)
    public Visao consultar(){
        long u=usuario(Acao.LEITURA);
        return visao(u);
    }
    public Visao selecionar(String id){
        long u=usuario(Acao.ESCRITA);
        if(id!=null&&!id.matches("wilddraw-v2-[1-9][0-9]{0,18}-(?:[1-5]|participacao)"))throw invalido();
        return tx.execute(st->{
            saves.bloquear(u);
            if(economia.aberta(u).isPresent())throw new ConflitoException("WILDDRAW_ECONOMIA_CONFLITO","Finalize ou abandone a campanha antes de alterar a reliquia.");
            if(id==null)dados.desequipar(u);
            else if(!dados.equipar(u,id,clock.instant()))throw invalido();
            return visao(u);
        });
    }
    private Visao visao(long u){
        var ps=new ArrayList<PremioVisao>();
        for(var p:dados.premios(u))ps.add(new PremioVisao(p.getId(),p.getNome(),p.getRaridade(),p.getEdicao(),p.getTipo(),p.getPosicao()));
        return new Visao(List.copyOf(ps),dados.equipada(u).map(WilddrawReliquiaOficialDados.Premio::getId).orElse(null),economia.aberta(u).isPresent());
    }
    private long usuario(Acao a){return auth.exigir(Modulo.GAMES,a).getId();}
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_RELIQUIA_INVALIDA","Reliquia oficial inexistente nesta conta.");}
}
