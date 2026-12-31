package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.JsonNode;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.UUID;

/** Despacha pela versao persistida (nunca pela versao solicitada pelo cliente).
 * Emissao nova V3 separada de recuperacao; preservar a rota durante rollback. */
public class WilddrawEconomiaVersoesServico {
    private final AutorizacaoService auth;
    private final WilddrawSaveDados saves;
    private final WilddrawEconomiaDados dados;
    private final WilddrawEconomiaProgressaoServico v2;
    private final WilddrawEconomiaProgressaoV3Servico v3;
    private final TransactionTemplate tx;
    private final boolean emitirV3;private final WilddrawEconomiaProgressaoV4Servico v4;private final boolean emitirV4;

    WilddrawEconomiaVersoesServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,
            WilddrawEconomiaProgressaoServico v2,WilddrawEconomiaProgressaoV3Servico v3,TransactionTemplate tx,boolean emitirV3){
        this(auth,saves,dados,v2,v3,tx,emitirV3,null,false);
    }
    WilddrawEconomiaVersoesServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,
            WilddrawEconomiaProgressaoServico v2,WilddrawEconomiaProgressaoV3Servico v3,TransactionTemplate tx,boolean emitirV3,WilddrawEconomiaProgressaoV4Servico v4,boolean emitirV4){
        this.auth=auth;this.saves=saves;this.dados=dados;this.v2=v2;this.v3=v3;this.tx=tx;this.emitirV3=emitirV3;this.v4=v4;this.emitirV4=emitirV4;
    }
    public WilddrawEconomiaProgressaoServico.PerfilV2 perfil(){return v2.perfil();}
    public Object aberta(){
        long u=usuario(Acao.LEITURA);
        return WilddrawLeituraTransacional.executar(tx,()->dados.aberta(u).map(this::ticket).orElse(null));
    }
    public Object consultarOperacao(UUID op){
        long u=usuario(Acao.LEITURA);if(op==null)throw invalido();
        return WilddrawLeituraTransacional.executar(tx,()->dados.porOperacao(u,op).map(this::ticket).orElse(null));
    }
    public Object consultar(UUID id){return WilddrawLeituraTransacional.executar(tx,()->ticket(partida(Acao.LEITURA,id)));}
    public Object consultarRecibo(UUID id){
        return WilddrawLeituraTransacional.executar(tx,()->{
            var p=partida(Acao.LEITURA,id);
            return versaoV4(p)?v4().consultarRecibo(id):versaoV3(p)?v3.consultarRecibo(id):v2.consultarRecibo(id);
        });
    }
    public Object liquidar(UUID id,UUID lease,long epoch,JsonNode quadros){
        var p=partida(Acao.ESCRITA,id);
        return versaoV4(p)?v4().liquidar(id,lease,epoch,quadros):versaoV3(p)?v3.liquidar(id,lease,epoch,quadros):v2.liquidar(id,lease,epoch,quadros);
    }
    public Object emitir(UUID op,UUID lease,long epoch,int capitulo){
        long u=usuario(Acao.ESCRITA);
        if(op==null||lease==null||epoch<1||epoch>WilddrawSaveContrato.MAX_REVISAO||capitulo<1||capitulo>1_000_000)throw invalido();
        return tx.execute(st->{
            saves.bloquear(u);
            var anterior=dados.porOperacao(u,op);
            if(anterior.isPresent())return versaoV4(anterior.get())?v4().emitir(op,lease,epoch,capitulo):versaoV3(anterior.get())?v3.emitir(op,lease,epoch,capitulo):v2.emitir(op,lease,epoch,capitulo);
            if(!emitirV3)throw conflito("Emissao temporariamente suspensa. Tentativas anteriores continuam recuperaveis.");
            if(dados.exigeV4(u)){if(!emitirV4)throw conflito("Emissao V4 suspensa; receba ou desequipe a reliquia pelo fluxo oficial.");return v4().emitir(op,lease,epoch,capitulo);}
            return v3.emitir(op,lease,epoch,capitulo);
        });
    }
    private Object ticket(WilddrawEconomiaDados.Partida p){return versaoV4(p)?v4().consultar(p.getId()):versaoV3(p)?v3.consultar(p.getId()):v2.consultar(p.getId());}
    private WilddrawEconomiaDados.Partida partida(Acao a,UUID id){
        long u=usuario(a);if(id==null)throw invalido();
        return dados.partida(u,id,false).orElseThrow(WilddrawEconomiaVersoesServico::invalido);
    }
    private WilddrawEconomiaProgressaoV4Servico v4(){if(v4==null)throw conflito("Regra V4 indisponivel; preserve o ticket.");return v4;}
    private static boolean versaoV4(WilddrawEconomiaDados.Partida p){return WilddrawReplayEconomiaV4Client.VERSAO.equals(p.getVersao());}
    private static boolean versaoV3(WilddrawEconomiaDados.Partida p){
        if(WilddrawReplayEconomiaV3Client.VERSAO.equals(p.getVersao()))return true;
        if(WilddrawReplayEconomiaV2Client.VERSAO.equals(p.getVersao()))return false;
        throw conflito("Versao de tentativa incompativel; preserve o ticket original.");
    }
    private long usuario(Acao a){return auth.exigir(Modulo.GAMES,a).getId();}
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_ECONOMIA_INVALIDA","Ticket invalido.");}
    private static ConflitoException conflito(String s){return new ConflitoException("WILDDRAW_ECONOMIA_CONFLITO",s);}
}
