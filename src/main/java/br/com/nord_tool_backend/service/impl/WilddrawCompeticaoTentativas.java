package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.repository.WilddrawEventoRepository;
import tools.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.UUID;

/**
 * Internal V2 orchestration, intentionally not registered as a public service
 * until the neutral replay verifier for a pinned engine hash is implemented.
 * Caller must resolve the account using the existing GAMES authorization service.
 */
@RequiredArgsConstructor
class WilddrawCompeticaoTentativas {
    private final WilddrawCompeticaoDados dados;
    private final WilddrawEventoRepository cotas;
    private final TransactionTemplate transacao;
    private final Verificador verificador;
    private final Clock relogio;

    interface Verificador {
        // Must fail closed if the pinned neutral engine/hash is unavailable.
        void exigir(WilddrawCompeticaoRegra regra);
        int validar(WilddrawCompeticaoRegra regra,JsonNode quadros);
    }

    @Value static class Treino {
        WilddrawCompeticaoRegra regra;
        boolean ranking=false;
        boolean premio=false;
    }

    // No DB reservation; there is no ID that a training session can submit.
    Treino treinar(String particao) {
        return new Treino(regra(particao).getRegra());
    }

    WilddrawCompeticaoRegra.Reserva iniciar(String particao,long usuario) {
        var r=regra(particao);
        verificador.exigir(r.getRegra());
        return transacao.execute(status->{
            var edicao=r.getRegra().getEdicao();
            bloquearEdicao(edicao);
            Instant agora=relogio.instant();
            exigirEdicaoAtiva(edicao,agora);
            var existente=dados.ativa(edicao,usuario,agora);
            if(existente.isPresent()){
                var ativa=existente.get();
                if(ativa.retomavel(usuario,particao,agora))return ativa;
                throw conflito("WILDDRAW_OUTRA_PARTICAO","Ja existe uma tentativa ativa nesta edicao");
            }
            // Quota is unchanged across V1, V2 and every difficulty/mode.
            if(cotas.iniciouHoje(edicao,usuario,WilddrawCompeticaoRegra.diaBrasilia(agora)))
                throw usada();
            UUID id=UUID.randomUUID();
            if(!dados.reservar(r,usuario,id,agora))throw usada();
            return dados.tentativa(id,usuario).orElseThrow();
        });
    }

    WilddrawCompeticaoRegra.Reserva retomar(UUID tentativa,String particao,long usuario) {
        return transacao.execute(status->{
            var inicial=tentativa(tentativa,usuario);
            bloquearEdicao(inicial.getRegra().getEdicao());
            var atual=tentativa(tentativa,usuario);
            Instant agora=relogio.instant();
            exigirEdicaoAtiva(atual.getRegra().getEdicao(),agora);
            if(!atual.retomavel(usuario,particao,agora))
                throw conflito("WILDDRAW_RETOMADA_INVALIDA","Tentativa expirada ou particao diferente");
            verificador.exigir(atual.getRegra());
            return atual;
        });
    }

    @Value static class PrefixoVisao {UUID operacao;long revisao;int ticks;boolean terminal;JsonNode quadros;}
    private static final tools.jackson.databind.ObjectMapper JSON=new tools.jackson.databind.ObjectMapper();
    PrefixoVisao prefixo(UUID id,long u){
        tentativa(id,u);return dados.prefixo(id,u).map(WilddrawCompeticaoTentativas::visao).orElse(null);
    }
    PrefixoVisao guardarPrefixo(UUID id,long u,UUID op,long base,boolean terminal,JsonNode quadros){
        if(op==null||base<0||base>=9007199254740991L)throw conflito("WILDDRAW_PREFIXO_INVALIDO","Operacao invalida");
        int ticks=WilddrawReplayV2.validarQuadros(quadros);
        String bruto=quadros.toString();if(bruto.length()>1800000)throw new EntradaInvalidaException("WILDDRAW_REPLAY_INVALIDO","Prefixo muito grande");
        return transacao.execute(st->{
            var inicial=tentativa(id,u);bloquearEdicao(inicial.getRegra().getEdicao());var r=tentativa(id,u);
            validarTempo(r,relogio.instant(),ticks);
            var anterior=dados.prefixo(id,u).orElse(null);
            if(anterior!=null&&op.equals(anterior.getOperacao())){
                var v=visao(anterior);if(base!=v.getRevisao()-1||terminal!=v.isTerminal()||!quadros.equals(v.getQuadros()))throw conflito("WILDDRAW_PREFIXO_CONFLITO","Operacao divergente");
                return v;
            }
            if(base!=(anterior==null?0:anterior.getRevisao()))throw conflito("WILDDRAW_PREFIXO_CONFLITO","Prefixo alterado em outra aba.");
            if(anterior!=null){
                var v=visao(anterior);
                if(v.isTerminal()&&(!terminal||!quadros.equals(v.getQuadros()))||!estende(v.getQuadros(),quadros))throw conflito("WILDDRAW_PREFIXO_CONFLITO","Replay anterior nao pode ser alterado.");
            }
            var p=new WilddrawCompeticaoDados.Prefixo(op,base+1,ticks,terminal,bruto);
            if(!dados.guardarPrefixo(id,u,p,base,relogio.instant()))throw conflito("WILDDRAW_PREFIXO_CONFLITO","Prefixo alterado.");
            return visao(p);
        });
    }
    static boolean estende(JsonNode ant,JsonNode novo){
        // Compara as entradas expandidas, permitindo que a ultima run cresca
        // sem alterar nenhum controle ou escolha anteriormente confirmado.
        if(!ant.isArray()||!novo.isArray())return false;int j=0,resto=0;JsonNode b=null;
        for(var a:ant){
            int n=a.get(0).intValue();while(n>0){
                if(resto==0){if(j>=novo.size())return false;b=novo.get(j++);resto=b.get(0).intValue();}
                for(int k=1;k<5;k++)if(!a.get(k).equals(b.get(k)))return false;
                int consumido=Math.min(n,resto);if(consumido<=0)return false;n-=consumido;resto-=consumido;
            }
        }
        return true;
    }
    private static PrefixoVisao visao(WilddrawCompeticaoDados.Prefixo p){
        try{return new PrefixoVisao(p.getOperacao(),p.getRevisao(),p.getTicks(),p.isTerminal(),JSON.readTree(p.getQuadros()));}
        catch(tools.jackson.core.JacksonException e){throw new IllegalStateException("Prefixo persistido invalido",e);}
    }
    private void exigirPrefixo(UUID id,long u,JsonNode q){
        var p=dados.prefixo(id,u).map(WilddrawCompeticaoTentativas::visao).orElseThrow(()->conflito("WILDDRAW_PREFIXO_CONFLITO","Salve o replay terminal antes de finalizar."));
        if(!p.isTerminal()||!p.getQuadros().equals(q))throw conflito("WILDDRAW_PREFIXO_CONFLITO","Replay diverge do checkpoint privado.");
    }
    int finalizarComPrefixo(UUID id,long usuario,JsonNode quadros){
        return finalizar(id,usuario,quadros,true);
    }
    int finalizar(UUID id,long usuario,JsonNode quadros) {
        return finalizar(id,usuario,quadros,false);
    }
    private int finalizar(UUID id,long usuario,JsonNode quadros,boolean exigePrefixo) {
        var tentativa=tentativa(id,usuario);
        if(exigePrefixo)exigirPrefixo(id,usuario,quadros);
        if(tentativa.getPontosVerificados()!=null)return tentativa.getPontosVerificados();
        Instant agora=relogio.instant();
        validarTempo(tentativa,agora,WilddrawReplayV2.validarQuadros(quadros));
        verificador.exigir(tentativa.getRegra());
        int pontos=verificador.validar(tentativa.getRegra(),quadros);
        if(pontos<0)throw new EntradaInvalidaException("WILDDRAW_REPLAY_INVALIDO","Resultado verificado invalido");
        return transacao.execute(status->{
            bloquearEdicao(tentativa.getRegra().getEdicao());
            var atual=tentativa(id,usuario);
            if(exigePrefixo)exigirPrefixo(id,usuario,quadros);
            if(atual.getPontosVerificados()!=null)return atual.getPontosVerificados();
            Instant fim=relogio.instant();
            validarTempo(atual,fim,WilddrawReplayV2.validarQuadros(quadros));
            if(!dados.concluir(id,usuario,pontos,fim))throw conflito("WILDDRAW_FINALIZACAO_CONFLITO","Tentativa nao finalizada");
            return pontos;
        });
    }

    private void validarTempo(WilddrawCompeticaoRegra.Reserva tentativa,Instant agora,int ticks) {
        exigirEdicaoAtiva(tentativa.getRegra().getEdicao(),agora);
        if(!tentativa.retomavel(tentativa.getIdUsuario(),tentativa.getRegra().particao(),agora))
            throw conflito("WILDDRAW_TENTATIVA_EXPIRADA","Tentativa expirada");
        if(Duration.between(tentativa.getInicio(),agora).toMillis()+3000<ticks*1000L/60)
            throw new EntradaInvalidaException("WILDDRAW_REPLAY_INVALIDO","Replay mais longo que a tentativa");
    }

    private void bloquearEdicao(String edicao) {
        // Legacy and V2 acquire the same lock before reservation and completion.
        cotas.bloquearEdicao(edicao).orElseThrow(()->new NaoEncontradoException("Edicao nao encontrada"));
    }

    private WilddrawCompeticaoDados.RegraRegistrada regra(String particao) {
        var r=dados.regra(particao).orElseThrow(()->new NaoEncontradoException("Regra nao encontrada"));
        if(r.isPremiada())throw conflito("WILDDRAW_EVENTO_INDISPONIVEL","Edicao ja premiada");
        return r;
    }

    private WilddrawCompeticaoRegra.Reserva tentativa(UUID id,long usuario) {
        return dados.tentativa(id,usuario).orElseThrow(()->new NaoEncontradoException("Tentativa nao encontrada"));
    }

    private static void exigirEdicaoAtiva(String edicao,Instant agora){
        if(!WilddrawCalendario.obter(edicao).ativa(agora))
            throw conflito("WILDDRAW_EVENTO_INDISPONIVEL","Edicao fechada");
    }
    private static ConflitoException usada(){
        return conflito("WILDDRAW_TENTATIVA_DIARIA","Voce ja jogou esta edicao hoje");
    }
    private static ConflitoException conflito(String codigo,String texto){
        return new ConflitoException(codigo,texto);
    }
}
