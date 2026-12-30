package br.com.nord_tool_backend.service.impl;

import org.springframework.transaction.annotation.Transactional;

import br.com.nord_tool_backend.exception.*;
import br.com.nord_tool_backend.repository.WilddrawEventoRepository;
import br.com.nord_tool_backend.security.*;
import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import lombok.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.file.Path;
import java.time.*;
import java.util.*;

/** Servidor escolhe regras do calendario; cliente escolhe apenas dificuldade
 * existente, nunca seed, atributos, resultado, hash ou premio. */
@Service
@ConditionalOnProperty(name="wilddraw.competicao-v2.habilitada",havingValue="true")
public class WilddrawCompeticaoV2Service {
    static final String MOTOR="wilddraw-competicao-motor-v2.1",VERSAO="evento-neutro-v2.1";
    static final String SHA="7459e03b443ba54220ec1224332b5d7d5881c74d18d4ee94f88b73263e654b72";
    static final String MOTOR_MENSAL="wilddraw-competicao-motor-v2.2",VERSAO_MENSAL="evento-mensal-tematico-v2.2";
    static final String SHA_MENSAL="f6ca00cf74859685dc1a35e1e0b854815be2253362dc6b4cf36a69d6ccfbf27d";
    static final String MOTOR_FESTIVAL="wilddraw-competicao-motor-v2.3",VERSAO_FESTIVAL="evento-festival-tematico-v2.3";
    static final String SHA_FESTIVAL="8139b890d4875bbb1902365098c036dee39c66454666316e23046925bc7aee4e";
    private static final List<String> DIFICULDADES=List.of("facil","medio","dificil");
    private final AutorizacaoService auth;private final WilddrawCompeticaoDados dados;private final WilddrawEventoRepository edicoes;
    private final TransactionTemplate tx;private final Clock clock;private final boolean temasHabilitados,festivaisHabilitados;private final WilddrawCompeticaoTentativas tentativas;private final WilddrawCompeticaoPremiacao premiacao;
    @Autowired
    WilddrawCompeticaoV2Service(AutorizacaoService auth,WilddrawCompeticaoDados dados,WilddrawEventoRepository edicoes,TransactionTemplate tx,ObjectMapper json,
        @org.springframework.beans.factory.annotation.Value("${WILDDRAW_NODE_BIN:node}") String node,
        @org.springframework.beans.factory.annotation.Value("${WILDDRAW_COMPETICAO_MOTORES:scripts}") String pasta,
        @org.springframework.beans.factory.annotation.Value("${wilddraw.competicao-v2.temas-habilitados:false}") boolean temasHabilitados,
        @org.springframework.beans.factory.annotation.Value("${wilddraw.competicao-v2.festivais-habilitados:false}") boolean festivaisHabilitados){
        this(auth,dados,edicoes,tx,new WilddrawReplayV2(json,node,Path.of(pasta)),Clock.systemUTC(),temasHabilitados,festivaisHabilitados);
    }
    WilddrawCompeticaoV2Service(AutorizacaoService auth,WilddrawCompeticaoDados dados,WilddrawEventoRepository edicoes,TransactionTemplate tx,WilddrawCompeticaoTentativas.Verificador replay,Clock clock){
        this(auth,dados,edicoes,tx,replay,clock,false);
    }
    WilddrawCompeticaoV2Service(AutorizacaoService auth,WilddrawCompeticaoDados dados,WilddrawEventoRepository edicoes,TransactionTemplate tx,WilddrawCompeticaoTentativas.Verificador replay,Clock clock,boolean temasHabilitados){
        this(auth,dados,edicoes,tx,replay,clock,temasHabilitados,false);
    }
    WilddrawCompeticaoV2Service(AutorizacaoService auth,WilddrawCompeticaoDados dados,WilddrawEventoRepository edicoes,TransactionTemplate tx,WilddrawCompeticaoTentativas.Verificador replay,Clock clock,boolean temasHabilitados,boolean festivaisHabilitados){
        this.auth=auth;this.dados=dados;this.edicoes=edicoes;this.tx=tx;this.clock=clock;this.temasHabilitados=temasHabilitados;this.festivaisHabilitados=festivaisHabilitados;
        tentativas=new WilddrawCompeticaoTentativas(dados,edicoes,tx,replay,clock);premiacao=new WilddrawCompeticaoPremiacao(dados,edicoes,tx,clock);
    }
    @Value public static class RegraVisao {String edicao;String modo;String dificuldade;String versaoRegra;String versaoMotor;String bioma;long semente;Integer limite;String perfil;}
    @Value public static class ReservaVisao {String contrato;UUID idTentativa;long idUsuario;RegraVisao regra;String particao;String diaBrasilia;String inicio;String expiraEm;String situacao;}
    @Value public static class Classificado {int posicao;String nome;int pontos;}
    @Value public static class Particao {RegraVisao regra;String particao;int minimoParticipacao;int topRanking;List<Classificado> ranking;}
    @Value public static class Visao {String contrato;String agoraServidor;String edicao;String nome;boolean edicaoAtiva;boolean usouHoje;ReservaVisao reserva;Integer pontosConfirmados;List<Particao> particoes;List<WilddrawCompeticaoDados.PremioVisao> meusPremios;}
    @Value public static class Resultado {UUID idTentativa;String particao;int pontos;}
    static WilddrawCompeticaoRegra regra(WilddrawCalendario.Edicao e,String dificuldade){
        if(dificuldade==null||!DIFICULDADES.contains(dificuldade)||!Set.of("selo","surto").contains(e.getModo()))throw invalido();
        return new WilddrawCompeticaoRegra(e.getId(),e.getModo(),dificuldade,VERSAO,MOTOR,e.getBioma(),e.getSemente(),e.getLimite(),SHA,400,e.getFim());
    }
    private static WilddrawCompeticaoRegra regraMensal(WilddrawCalendario.Edicao e,String dificuldade){
        regra(e,dificuldade);
        if(!e.getId().startsWith("mensal-"))throw invalido();
        return new WilddrawCompeticaoRegra(e.getId(),e.getModo(),dificuldade,VERSAO_MENSAL,MOTOR_MENSAL,e.getBioma(),e.getSemente(),e.getLimite(),SHA_MENSAL,400,e.getFim());
    }
    /** Version frozen at first provision under the edition lock.
     * Separate toggles permit rollback without invalidating existing attempts. */
    private String motorSelecionado(WilddrawCalendario.Edicao e,List<WilddrawCompeticaoDados.RegraRegistrada> regras){
        boolean mensal=e.getId().startsWith("mensal-"),festival=e.getId().startsWith("festival-");
        if(regras.isEmpty())return mensal&&temasHabilitados?MOTOR_MENSAL:festival&&festivaisHabilitados?MOTOR_FESTIVAL:MOTOR;
        var motores=new HashSet<String>();for(var p:regras)motores.add(p.getRegra().getVersaoMotor());
        if(motores.equals(Set.of(MOTOR)))return MOTOR;
        if(motores.equals(Set.of(MOTOR_MENSAL))&&mensal)return MOTOR_MENSAL;
        if(motores.equals(Set.of(MOTOR_FESTIVAL))&&festival)return MOTOR_FESTIVAL;
        throw conflito("Versoes de regra divergentes; consulte o ranking novamente.");
    }
    private WilddrawCompeticaoRegra regraSelecionada(WilddrawCalendario.Edicao e,String dificuldade,String motor){
        if(MOTOR_MENSAL.equals(motor))return regraMensal(e,dificuldade);
        var legado=regra(e,dificuldade);
        if(MOTOR.equals(motor))return legado;
        if(!MOTOR_FESTIVAL.equals(motor)||!e.getId().startsWith("festival-"))throw invalido();
        return new WilddrawCompeticaoRegra(e.getId(),e.getModo(),dificuldade,VERSAO_FESTIVAL,MOTOR_FESTIVAL,e.getBioma(),e.getSemente(),e.getLimite(),SHA_FESTIVAL,400,e.getFim());
    }
    private static RegraVisao visao(WilddrawCompeticaoRegra r){return new RegraVisao(r.getEdicao(),r.getModo(),r.getDificuldade(),r.getVersaoRegra(),r.getVersaoMotor(),r.getBioma(),r.getSemente(),r.getLimite(),r.getPerfil());}
    private ReservaVisao reserva(WilddrawCompeticaoRegra.Reserva r){return new ReservaVisao(WilddrawCompeticaoRegra.CONTRATO,r.getIdTentativa(),r.getIdUsuario(),visao(r.getRegra()),r.getRegra().particao(),WilddrawCompeticaoRegra.diaBrasilia(r.getInicio()).toString(),r.getInicio().toString(),r.getExpiraEm().toString(),r.situacao(clock.instant()));}
    @Transactional(readOnly = true)
    public Visao consultar(String id){
        long u=usuario(Acao.LEITURA);var e=WilddrawCalendario.obter(id);Instant agora=clock.instant();
        var registro=dados.ativa(id,u,agora).or(()->dados.ultimaHoje(id,u,WilddrawCompeticaoRegra.diaBrasilia(agora)));var r=registro.map(this::reserva).orElse(null);var pontos=registro.map(WilddrawCompeticaoRegra.Reserva::getPontosVerificados).orElse(null);
        var particoes=new LinkedHashMap<String,Particao>();
        var regras=dados.regrasDaEdicao(id);
        for(var p:regras){
            var classificacao=dados.ranking(p.getId(),100);var lista=new ArrayList<Classificado>();for(var c:classificacao)lista.add(new Classificado(lista.size()+1,c.getNome(),c.getPontos()));
            var g=p.getRegra();particoes.put(g.particao(),new Particao(visao(g),g.particao(),g.getMinimoParticipacao(),g.topRanking(),List.copyOf(lista)));
        }
        if(e.ativa(agora)){String motor=motorSelecionado(e,regras);for(String d:DIFICULDADES){var g=regraSelecionada(e,d,motor);particoes.putIfAbsent(g.particao(),new Particao(visao(g),g.particao(),g.getMinimoParticipacao(),g.topRanking(),List.of()));}}
        return new Visao(WilddrawCompeticaoRegra.CONTRATO,agora.toString(),id,e.getNome(),e.ativa(agora),edicoes.iniciouHoje(id,u,WilddrawCompeticaoRegra.diaBrasilia(agora)),r,pontos,List.copyOf(particoes.values()),dados.premios(u));
    }
    /** Comando interno agendado, separado das consultas de ranking. Cada partição é fechada sob bloqueio transacional. */
    void apurarPendentes(){
        for(String particao:dados.pendentes(clock.instant()))premiacao.fechar(particao);
    }

    public ReservaVisao iniciar(String id,String particao){
        long u=usuario(Acao.ESCRITA);if(particao==null||particao.length()>512)throw invalido();var e=WilddrawCalendario.obter(id);if(!e.ativa(clock.instant()))throw conflito("Edicao fechada.");
        tx.executeWithoutResult(st->{
            edicoes.registrarEdicao(id,e.getFim(),e.getPremios());
            var f=edicoes.bloquearEdicao(id).orElseThrow();
            if(f.isPremiado()||!f.getFim().equals(e.getFim())||!e.ativa(clock.instant()))throw conflito("Edicao fechada ou alterada.");
            var regras=dados.regrasDaEdicao(id);String motor=motorSelecionado(e,regras);
            var existente=dados.regra(particao).orElse(null);
            var g=existente!=null?existente.getRegra():DIFICULDADES.stream().map(d->regraSelecionada(e,d,motor)).filter(r->r.particao().equals(particao)).findFirst().orElseThrow(WilddrawCompeticaoV2Service::invalido);
            if(!g.getEdicao().equals(id)||!g.getVersaoMotor().equals(motor))throw invalido();
            dados.provisionar(g);
        });
        return reserva(tentativas.iniciar(particao,u));
    }
    public ReservaVisao retomar(UUID id,String particao){if(id==null||particao==null)throw invalido();return reserva(tentativas.retomar(id,particao,usuario(Acao.ESCRITA)));}
    public Object prefixo(UUID id){if(id==null)throw invalido();return tentativas.prefixo(id,usuario(Acao.LEITURA));}
    public Object guardarPrefixo(UUID id,UUID op,long base,boolean terminal,JsonNode q){if(id==null)throw invalido();return tentativas.guardarPrefixo(id,usuario(Acao.ESCRITA),op,base,terminal,q);}
    public Resultado finalizar(UUID id,JsonNode q){
        long u=usuario(Acao.ESCRITA);if(id==null)throw invalido();
        var r=dados.tentativa(id,u).orElseThrow(()->new NaoEncontradoException("Tentativa nao encontrada"));
        return new Resultado(id,r.getRegra().particao(),tentativas.finalizarComPrefixo(id,u,q));
    }
    private long usuario(Acao a){return auth.exigir(Modulo.GAMES,a).getId();}
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_COMPETICAO_INVALIDA","Escolha uma regra oficial valida.");}
    private static ConflitoException conflito(String m){return new ConflitoException("WILDDRAW_COMPETICAO_CONFLITO",m);}
}
