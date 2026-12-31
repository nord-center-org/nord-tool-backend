package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.FalhaInternaException;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import lombok.Value;
import lombok.ToString;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.Objects;

/** Save de campanha sem autoridade economica. A rota fica desabilitada por padrao. */
@Service
@ConditionalOnProperty(name="wilddraw.save.habilitado",havingValue="true")
public class WilddrawSaveServico {
    private static final Duration DURACAO_LEASE=Duration.ofSeconds(90);
    private final AutorizacaoService auth;
    private final WilddrawSaveDados dados;
    private final TransactionTemplate tx;
    private final ObjectMapper json;
    private final Clock relogio;

    @Autowired
    WilddrawSaveServico(AutorizacaoService auth,WilddrawSaveDados dados,TransactionTemplate tx,ObjectMapper json) {
        this(auth,dados,tx,json,Clock.systemUTC());
    }

    WilddrawSaveServico(AutorizacaoService auth,WilddrawSaveDados dados,TransactionTemplate tx,ObjectMapper json,Clock relogio) {
        this.auth=auth;this.dados=dados;this.tx=tx;this.json=json;this.relogio=relogio;
    }

    @Value @JsonInclude(JsonInclude.Include.ALWAYS) public static class Visao {
        long revisao;int schema;@ToString.Exclude JsonNode snapshot;@JsonFormat(shape=JsonFormat.Shape.STRING) Instant atualizado;boolean ocupada;
    }
    @Value @JsonInclude(JsonInclude.Include.ALWAYS) public static class Lease {
        String situacao;@ToString.Exclude UUID idLease;Long epoch;@JsonFormat(shape=JsonFormat.Shape.STRING) Instant expiraEm;Visao atual;
    }
    @Value @JsonInclude(JsonInclude.Include.ALWAYS) public static class Resultado {
        String situacao;Long revisaoAplicada;boolean idempotente;boolean leaseVigente;Visao atual;
    }

    /** PostgreSQL TIMESTAMPTZ persiste microssegundos. Normaliza antes da
     * comparação para que release imediato não pareça ocupado por arredondamento. */
    private Instant agora(){return relogio.instant().truncatedTo(ChronoUnit.MICROS);}

    @Transactional(readOnly=true)
    public Visao ler(){
        long usuario=usuario(Acao.LEITURA);
        return visao(dados.ler(usuario).orElseGet(WilddrawSaveDados.Registro::vazio),agora());
    }

    /** transferir=true requires an explicit confirmed action at the authenticated adapter. */
    public Lease assumir(UUID idOperacao,long base,boolean transferir){
        long usuario=usuario(Acao.ESCRITA);
        if(idOperacao==null||base<0||base>WilddrawSaveContrato.MAX_REVISAO)throw invalido();
        return tx.execute(status->{
            var atual=dados.bloquear(usuario);Instant agora=agora();
            var anterior=dados.operacaoLease(usuario,idOperacao);
            if(anterior.isPresent()){
                var op=anterior.get();
                if(op.getBase()!=base||op.isTransferir()!=transferir)throw idempotencia();
                return atual.vigente(op.getLease(),op.getEpoch(),agora)
                        ? concedida(atual,agora):semLease("lease_perdido",atual,agora);
            }
            if(atual.getRevisao()!=base)return semLease("conflito_revisao",atual,agora);
            if(atual.ativa(agora)&&!transferir)return semLease("ocupada",atual,agora);
            if(atual.getEpoch()>=WilddrawSaveContrato.MAX_REVISAO)throw invalido();
            UUID token=UUID.randomUUID();long epoch=atual.getEpoch()+1;Instant expira=agora.plus(DURACAO_LEASE);
            if(!dados.tomarLease(usuario,atual.getEpoch(),token,expira))throw idempotencia();
            dados.registrarLease(usuario,idOperacao,new WilddrawSaveDados.OperacaoLease(base,transferir,epoch,token),agora);
            return concedida(dados.ler(usuario).orElseThrow(),agora);
        });
    }

    public Lease renovar(UUID lease,long epoch){
        long usuario=usuario(Acao.ESCRITA);validarLease(lease,epoch);
        return tx.execute(status->{
            var atual=dados.bloquear(usuario);Instant agora=agora();
            if(!atual.vigente(lease,epoch,agora))return semLease("lease_perdido",atual,agora);
            if(!dados.renovar(usuario,lease,epoch,agora,agora.plus(DURACAO_LEASE)))throw idempotencia();
            return concedida(dados.ler(usuario).orElseThrow(),agora);
        });
    }

    /** Fim explícito da sessão. Expira somente o próprio lease; preserva revisão, dados e epoch.
     * Repetir após perda da resposta é seguro até que outro aparelho assuma. */
    public Lease liberar(UUID lease,long epoch){
        long usuario=usuario(Acao.ESCRITA);validarLease(lease,epoch);
        return tx.execute(status->{
            var atual=dados.bloquear(usuario);Instant agora=agora();
            if(atual.getEpoch()!=epoch||!Objects.equals(atual.getLease(),lease))
                return semLease("lease_perdido",atual,agora);
            if(atual.ativa(agora)&&!dados.renovar(usuario,lease,epoch,agora,agora))throw idempotencia();
            return semLease("liberada",dados.ler(usuario).orElseThrow(),agora);
        });
    }

    public Resultado salvar(UUID idOperacao,long base,int schema,UUID lease,long epoch,JsonNode snapshot){
        long usuario=usuario(Acao.ESCRITA);validarLease(lease,epoch);
        byte[] dadosCanonicos=WilddrawSaveContrato.validar(json,schema,base,idOperacao,snapshot);
        String sha=WilddrawSaveContrato.sha256(dadosCanonicos);
        String texto=new String(dadosCanonicos,StandardCharsets.UTF_8);
        return tx.execute(status->{
            var atual=dados.bloquear(usuario);Instant agora=agora();
            boolean vigente=atual.vigente(lease,epoch,agora);
            var anterior=dados.operacao(usuario,idOperacao);
            if(anterior.isPresent()){
                var op=anterior.get();
                if(op.getBase()!=base||op.getSchema()!=schema||!op.getSha256().equals(sha)
                        ||op.getEpoch()!=epoch||!op.getLease().equals(lease))throw idempotencia();
                // Acknowledge a successfully applied retry, but never restore a stale lease.
                return new Resultado("salvo",op.getAplicada(),true,vigente,visao(atual,agora));
            }
            if(!vigente)return new Resultado("lease_perdido",null,false,false,visao(atual,agora));
            if(atual.getRevisao()!=base)return new Resultado("conflito_revisao",null,false,true,visao(atual,agora));
            if(atual.getRevisao()>0&&atual.getSchema()!=schema)
                return new Resultado("schema_incompativel",null,false,true,visao(atual,agora));
            if(!dados.salvar(usuario,base,schema,texto,lease,epoch,agora))
                throw new ConflitoException("WILDDRAW_SAVE_CONFLITO","Save mudou durante a gravacao");
            dados.registrarOperacao(usuario,idOperacao,new WilddrawSaveDados.Operacao(base,base+1,schema,sha,epoch,lease),agora);
            var novo=dados.ler(usuario).orElseThrow();
            return new Resultado("salvo",base+1,false,true,visao(novo,agora));
        });
    }

    private Lease concedida(WilddrawSaveDados.Registro atual,Instant agora){
        return new Lease("ativa",atual.getLease(),atual.getEpoch(),atual.getExpira(),visao(atual,agora));
    }
    private Lease semLease(String estado,WilddrawSaveDados.Registro atual,Instant agora){
        // Never expose another session's token, even to the same authenticated account.
        return new Lease(estado,null,null,null,visao(atual,agora));
    }
    private Visao visao(WilddrawSaveDados.Registro d,Instant agora){
        try{return new Visao(d.getRevisao(),d.getSchema(),d.getSnapshot()==null?null:json.readTree(d.getSnapshot()),
                d.getAtualizado(),d.ativa(agora));}
        catch(tools.jackson.core.JacksonException ex){throw new FalhaInternaException(ex);}
    }
    private long usuario(Acao acao){
        return auth.exigir(Modulo.GAMES,acao).getId();
    }
    private static void validarLease(UUID lease,long epoch){
        if(lease==null||epoch<=0||epoch>WilddrawSaveContrato.MAX_REVISAO)throw invalido();
    }
    private static ConflitoException idempotencia(){
        return new ConflitoException("WILDDRAW_SAVE_OPERACAO_CONFLITO","Operacao repetida com parametros diferentes");
    }
    private static EntradaInvalidaException invalido(){
        return new EntradaInvalidaException("WILDDRAW_SAVE_INVALIDO","Operacao de save invalida");
    }
}
