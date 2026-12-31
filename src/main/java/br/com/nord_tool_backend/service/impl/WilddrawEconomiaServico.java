package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.FalhaInternaException;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import lombok.Value;
import java.security.SecureRandom;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Draft com rota opt-in, desabilitada por padrão. Não credita snapshot, score, saldo nem recibo local.
 * O primeiro recorte exige ticket emitido e replay terminal validado pelo motor confiável. */
@Service
@ConditionalOnProperty(name={"wilddraw.save.habilitado","wilddraw.economia.habilitada"},havingValue="true")
public class WilddrawEconomiaServico {
    private final AutorizacaoService auth;private final WilddrawSaveDados saves;private final WilddrawEconomiaDados dados;
    private final WilddrawReplayEconomiaClient replay;private final TransactionTemplate tx;private final ObjectMapper json;private final Clock clock;
    private final SecureRandom sorteio=new SecureRandom();
    @Autowired WilddrawEconomiaServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,
            WilddrawReplayEconomiaClient replay,TransactionTemplate tx,ObjectMapper json){this(auth,saves,dados,replay,tx,json,Clock.systemUTC());}
    WilddrawEconomiaServico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,
            WilddrawReplayEconomiaClient replay,TransactionTemplate tx,ObjectMapper json,Clock clock){
        this.auth=auth;this.saves=saves;this.dados=dados;this.replay=replay;this.tx=tx;this.json=json;this.clock=clock;
    }
    @org.springframework.beans.factory.annotation.Value("${wilddraw.progressao-v3.habilitada:false}")
    private boolean v3Ativa;
    @Value public static class Ticket {UUID idPartida;String versao;long raiz;long sementeCombate;String estado;long epoch;}
    @Value public static class Carteira {long revisao;long moedas;long diamantes;}
    @Value public static class Recibo {UUID partida;long revisao;int ticks;int moedas;int diamantes;int abates;boolean capituloConcluido;}
    @Value public static class Liquidacao {Recibo recibo;Carteira carteira;boolean idempotente;}
    /** Prefixo declarado, não liquidado nem validado como vitória. Nenhuma recompensa por guardar. */
    @Value public static class Prefixo {UUID partida;long revisao;UUID idOperacao;long epoch;int ticks;boolean terminalDeclarado;JsonNode quadros;}
    private Instant agora(){return clock.instant().truncatedTo(ChronoUnit.MICROS);}
    private long usuario(Acao acao){return auth.exigir(Modulo.GAMES,acao).getId();}

    @Transactional(readOnly=true)
    public Carteira carteira(){return carteiraVisao(dados.carteira(usuario(Acao.LEITURA)));}
    @Transactional(readOnly=true)
    public Ticket aberta(){return dados.aberta(usuario(Acao.LEITURA)).map(WilddrawEconomiaServico::ticket).orElse(null);}
    @Transactional(readOnly=true)
    public Ticket consultar(UUID id){if(id==null)throw invalido();return dados.partida(usuario(Acao.LEITURA),id,false).map(WilddrawEconomiaServico::ticket).orElseThrow(WilddrawEconomiaServico::invalido);}
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ,propagation=Propagation.REQUIRES_NEW)
    public Liquidacao consultarRecibo(UUID id){
        long u=usuario(Acao.LEITURA);if(id==null)throw invalido();
        var r=dados.recibo(u,id).orElseThrow(WilddrawEconomiaServico::invalido);
        return new Liquidacao(reciboVisao(r),carteiraVisao(dados.carteira(u)),true);
    }

    public Ticket emitir(UUID op,UUID lease,long epoch){
        long u=usuario(Acao.ESCRITA);
        if(op==null||lease==null||epoch<1||epoch>WilddrawSaveContrato.MAX_REVISAO)throw invalido();
        replay.exigirScript();
        return tx.execute(status->{
            var save=saves.bloquear(u);Instant t=agora();
            if(!save.vigente(lease,epoch,t))throw conflito("Lease da partida não está vigente.");
            var anterior=dados.porOperacao(u,op);
            if(anterior.isPresent()){
                var p=anterior.get();if(p.getEpoch()!=epoch||!p.getLease().equals(lease))throw conflito("Operação pertence a outra sessão.");
                return ticket(p);
            }
            if(v3Ativa||dados.exigeV3(u))throw conflito("Nova tentativa requer a regra V3.");
            if(dados.aberta(u).isPresent())throw conflito("Existe um ticket aberto; não emitir outro automaticamente.");
            var p=new WilddrawEconomiaDados.Partida(UUID.randomUUID(),u,op,epoch,lease,WilddrawReplayEconomiaClient.VERSAO,
                    Integer.toUnsignedLong(sorteio.nextInt()),Integer.toUnsignedLong(sorteio.nextInt()),"ABERTA",null);
            dados.inserir(p,t);return ticket(p);
        });
    }

    /** Transferência explícita após adquirir novo lease de save. Regras/seed/ticket permanecem.
     * O aparelho anterior perde o direito de liquidar mesmo conhecendo o id do ticket. */
    public Ticket transferir(UUID id,UUID lease,long epoch){
        long u=usuario(Acao.ESCRITA);validarIdentidade(id,lease,epoch);
        return tx.execute(status->{
            var save=saves.bloquear(u);if(!save.vigente(lease,epoch,agora()))throw conflito("Lease da partida não está vigente.");
            var p=dados.partida(u,id,true).orElseThrow(WilddrawEconomiaServico::invalido);
            if(!"ABERTA".equals(p.getEstado()))throw conflito("Ticket não está aberto.");
            if(p.getEpoch()==epoch&&p.getLease().equals(lease))return ticket(p);
            if(epoch<=p.getEpoch()||!dados.transferir(p,lease,epoch))throw conflito("Ticket não pode ser transferido.");
            return ticket(dados.partida(u,id,true).orElseThrow());
        });
    }
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ,propagation=Propagation.REQUIRES_NEW)
    public Prefixo prefixo(UUID id){
        long u=usuario(Acao.LEITURA);
        if(id==null)throw invalido();
        var p=dados.partida(u,id,false).orElseThrow(WilddrawEconomiaServico::invalido);
        if(!"ABERTA".equals(p.getEstado()))throw conflito("Ticket não está aberto.");
        return dados.prefixo(u,id).map(r->prefixoVisao(id,r)).orElseGet(()->new Prefixo(id,0,null,p.getEpoch(),0,false,json.createArrayNode()));
    }

    /** CAS do prefixo de entradas; só ticket da conta e epoch atual, sem importar estado do motor. */
    public Prefixo guardarPrefixo(UUID id,UUID lease,long epoch,UUID op,long base,boolean terminal,JsonNode quadros){
        long u=usuario(Acao.ESCRITA);validarIdentidade(id,lease,epoch);
        if(op==null||base<0||base>=WilddrawSaveContrato.MAX_REVISAO)throw invalido();
        int ticks=WilddrawReplayEconomiaClient.validarQuadros(quadros);
        final String corpo;
        try{byte[] b=json.writeValueAsBytes(quadros);if(b.length>900_000)throw invalido();corpo=new String(b,java.nio.charset.StandardCharsets.UTF_8);}
        catch(tools.jackson.core.JacksonException e){throw invalido();}
        return tx.execute(status->{
            var save=saves.bloquear(u);var p=dados.partida(u,id,true).orElseThrow(WilddrawEconomiaServico::invalido);
            exigirVinculo(p,lease,epoch);
            if(!"ABERTA".equals(p.getEstado())||save.getEpoch()!=epoch||!Objects.equals(save.getLease(),lease))throw conflito("Ticket pertence a outra sessão.");
            var atual=dados.prefixo(u,id);
            if(atual.isPresent()&&atual.get().getOperacao().equals(op)){
                var a=atual.get();if(a.getEpoch()!=epoch||a.getRevisao()!=base+1||a.isTerminalDeclarado()!=terminal||!lerPrefixo(a).equals(quadros))throw conflito("Operação de prefixo divergente.");
                return prefixoVisao(id,a);
            }
            if(atual.map(WilddrawEconomiaDados.Prefixo::getRevisao).orElse(0L)!=base)throw conflito("Revisão de prefixo mudou.");
            if(atual.isPresent()){
                var a=atual.get();var q=lerPrefixo(a);
                if(!estendePrefixo(q,quadros)||a.isTerminalDeclarado()&&(!terminal||!q.equals(quadros)))throw conflito("Prefixo não pode regredir ou mudar após terminal.");
            }
            var novo=new WilddrawEconomiaDados.Prefixo(base+1,op,epoch,ticks,terminal,corpo);
            if(!dados.guardarPrefixo(u,id,base,novo,agora()))throw conflito("Revisão de prefixo mudou.");
            return prefixoVisao(id,novo);
        });
    }

    private Prefixo prefixoVisao(UUID id,WilddrawEconomiaDados.Prefixo p){return new Prefixo(id,p.getRevisao(),p.getOperacao(),p.getEpoch(),p.getTicks(),p.isTerminalDeclarado(),lerPrefixo(p));}
    private JsonNode lerPrefixo(WilddrawEconomiaDados.Prefixo p){
        try{return json.readTree(p.getQuadros());}catch(tools.jackson.core.JacksonException e){throw new FalhaInternaException(e);}
    }
    static boolean estendePrefixo(JsonNode antigo,JsonNode novo){
        if(!antigo.isArray()||!novo.isArray()||novo.size()<antigo.size())return false;
        for(int i=0;i<antigo.size();i++){
            var a=antigo.get(i);var b=novo.get(i);
            for(int j=1;j<6;j++)if(!a.get(j).equals(b.get(j)))return false;
            int x=a.get(0).intValue(),y=b.get(0).intValue();
            if(y<x||i!=antigo.size()-1&&x!=y||(!a.get(4).isNull()||a.get(5).booleanValue())&&x!=y)return false;
        }
        return true;
    }
    private void exigirExtensaoPrefixo(long u,UUID id,JsonNode quadros){
        dados.prefixo(u,id).ifPresent(p->{var q=lerPrefixo(p);if(!estendePrefixo(q,quadros)||p.isTerminalDeclarado()&&!q.equals(quadros))throw conflito("Replay diverge do prefixo guardado.");});
    }

    /** Abandono é uma ação separada, nunca consequência de erro de rede ou replay rejeitado. */
    public Ticket cancelar(UUID id,UUID lease,long epoch){
        long u=usuario(Acao.ESCRITA);validarIdentidade(id,lease,epoch);
        return tx.execute(status->{
            var save=saves.bloquear(u);
            var p=dados.partida(u,id,true).orElseThrow(WilddrawEconomiaServico::invalido);
            exigirVinculo(p,lease,epoch);
            if("CANCELADA".equals(p.getEstado()))return ticket(p);
            if(!"ABERTA".equals(p.getEstado())||!save.vigente(lease,epoch,agora()))throw conflito("Ticket não pode ser cancelado nesta sessão.");
            if(!dados.cancelar(p,agora()))throw conflito("Ticket mudou.");
            dados.removerPrefixo(u,id);
            return ticket(dados.partida(u,id,true).orElseThrow());
        });
    }

    public Liquidacao liquidar(UUID id,UUID lease,long epoch,JsonNode quadros){
        long u=usuario(Acao.ESCRITA);validarIdentidade(id,lease,epoch);
        WilddrawReplayEconomiaClient.validarQuadros(quadros);
        final String hash;
        try{byte[] b=json.writeValueAsBytes(quadros);if(b.length>900_000)throw invalido();hash=WilddrawReplayEconomiaClient.sha256(b);}
        catch(tools.jackson.core.JacksonException e){throw invalido();}
        var inicial=dados.partida(u,id,false).orElseThrow(WilddrawEconomiaServico::invalido);
        exigirVinculo(inicial,lease,epoch);
        if("LIQUIDADA".equals(inicial.getEstado()))return repetida(u,inicial,hash);
        if(!"ABERTA".equals(inicial.getEstado())||!WilddrawReplayEconomiaClient.VERSAO.equals(inicial.getVersao()))throw conflito("Ticket não está aberto.");
        var pre=saves.ler(u).orElseThrow(WilddrawEconomiaServico::invalido);
        if(pre.getEpoch()!=inicial.getEpoch()||!Objects.equals(pre.getLease(),inicial.getLease()))throw conflito("Ticket pertence a sessão anterior; prova preservada para reconciliação.");
        exigirExtensaoPrefixo(u,id,quadros);
        // Verificação cara fora do lock. Rules exclusivamente do ticket persistido.
        var resultado=replay.verificar(new WilddrawReplayEconomiaClient.Regras(inicial.getId(),inicial.getRaiz(),inicial.getSementeCombate()),quadros);
        return tx.execute(status->{
            var save=saves.bloquear(u);
            var p=dados.partida(u,id,true).orElseThrow(WilddrawEconomiaServico::invalido);
            exigirVinculo(p,lease,epoch);
            if("LIQUIDADA".equals(p.getEstado()))return repetida(u,p,hash);
            if(!"ABERTA".equals(p.getEstado())||!mesmasRegras(inicial,p))throw conflito("O ticket mudou.");
            // Mesmo epoch pode liquidar offline após expiração. Novo aparelho/epoch não
            // recebe o ticket antigo implicitamente; transferência é uma ação separada.
            if(save.getEpoch()!=p.getEpoch()||!Objects.equals(save.getLease(),p.getLease()))throw conflito("Ticket pertence a sessão anterior; prova preservada para reconciliação.");
            exigirExtensaoPrefixo(u,id,quadros);
            var carteira=dados.bloquearCarteira(u);
            var nova=new WilddrawEconomiaDados.Carteira(somar(carteira.getRevisao(),1),somar(carteira.getMoedas(),resultado.getMoedas()),somar(carteira.getDiamantes(),resultado.getDiamantes()));
            var recibo=new WilddrawEconomiaDados.Recibo(id,nova.getRevisao(),resultado.getTicks(),resultado.getMoedas(),resultado.getDiamantes(),resultado.getAbates(),resultado.isCapituloConcluido());
            Instant t=agora();
            if(!dados.atualizarCarteira(u,carteira.getRevisao(),nova)||!dados.finalizar(u,id,hash,t))throw conflito("A revisão da economia mudou.");
            dados.inserirRecibo(u,recibo,t);
            dados.removerPrefixo(u,id);
            return new Liquidacao(reciboVisao(recibo),carteiraVisao(nova),false);
        });
    }
    private Liquidacao repetida(long u,WilddrawEconomiaDados.Partida p,String hash){
        if(!Objects.equals(p.getHash(),hash))throw conflito("Ticket já liquidado com outro replay.");
        var r=dados.recibo(u,p.getId()).orElseThrow(()->new FalhaInternaException(new IllegalStateException("Recibo verificado ausente")));
        return new Liquidacao(reciboVisao(r),carteiraVisao(dados.carteira(u)),true);
    }
    private static boolean mesmasRegras(WilddrawEconomiaDados.Partida a,WilddrawEconomiaDados.Partida b){
        return a.getId().equals(b.getId())&&a.getEpoch()==b.getEpoch()&&a.getLease().equals(b.getLease())
                &&a.getVersao().equals(b.getVersao())&&a.getRaiz()==b.getRaiz()&&a.getSementeCombate()==b.getSementeCombate();
    }
    private static Ticket ticket(WilddrawEconomiaDados.Partida p){return new Ticket(p.getId(),p.getVersao(),p.getRaiz(),p.getSementeCombate(),p.getEstado(),p.getEpoch());}
    private static Carteira carteiraVisao(WilddrawEconomiaDados.Carteira c){return new Carteira(c.getRevisao(),c.getMoedas(),c.getDiamantes());}
    private static Recibo reciboVisao(WilddrawEconomiaDados.Recibo r){return new Recibo(r.getPartida(),r.getRevisao(),r.getTicks(),r.getMoedas(),r.getDiamantes(),r.getAbates(),r.isCapituloConcluido());}
    private static void validarIdentidade(UUID id,UUID lease,long epoch){if(id==null||lease==null||epoch<1||epoch>WilddrawSaveContrato.MAX_REVISAO)throw invalido();}
    private static void exigirVinculo(WilddrawEconomiaDados.Partida p,UUID lease,long epoch){if(epoch!=p.getEpoch()||!p.getLease().equals(lease))throw conflito("Ticket vinculado a outra sessão.");}
    private static long somar(long a,long b){if(a<0||b<0||a>WilddrawSaveContrato.MAX_REVISAO-b)throw conflito("Limite da carteira atingido.");return a+b;}
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_ECONOMIA_INVALIDA","Ticket ou replay inválido.");}
    private static ConflitoException conflito(String m){return new ConflitoException("WILDDRAW_ECONOMIA_CONFLITO",m);}
}
