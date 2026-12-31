package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.FalhaInternaException;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import lombok.Value;
import org.springframework.transaction.support.TransactionTemplate;
import java.security.SecureRandom;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Draft V3: serviço interno não registrado em rota/Spring. Uma transação concede
 * apenas resultado do verificador pinado; nunca importa XP, saldo ou item de cliente. */
public class WilddrawEconomiaProgressaoV3Servico {
    private final AutorizacaoService auth;private final WilddrawSaveDados saves;private final WilddrawEconomiaDados dados;
    private final WilddrawEconomiaProgressaoDados progresso;private final WilddrawReplayEconomiaV3Client replay;private final WilddrawEconomiaRegraV3Dados regras;private final WilddrawReforcoOficialDados reforco;private final WilddrawCatalogoEconomiaV3 catalogo;
    private final TransactionTemplate tx;private final ObjectMapper json;private final Clock clock;private final SecureRandom sorteio=new SecureRandom();
    WilddrawEconomiaProgressaoV3Servico(AutorizacaoService auth,WilddrawSaveDados saves,WilddrawEconomiaDados dados,
        WilddrawEconomiaProgressaoDados progresso,WilddrawReplayEconomiaV3Client replay,WilddrawEconomiaRegraV3Dados regras,WilddrawReforcoOficialDados reforco,WilddrawCatalogoEconomiaV3 catalogo,TransactionTemplate tx,ObjectMapper json,Clock clock){
        this.auth=auth;this.saves=saves;this.dados=dados;this.progresso=progresso;this.replay=replay;this.regras=regras;this.reforco=reforco;this.catalogo=catalogo;this.tx=tx;this.json=json;this.clock=clock;
    }
    @Value public static class TicketV3 {UUID idPartida;String versao;long raiz;long sementeCombate;String estado;long epoch;int capitulo;String bioma;boolean repeticao;Map<String,WilddrawReforcoOficialDados.Peca> carga;int vagasLoot;}
    @Value public static class LiquidacaoV2 {UUID partida;long revisaoRecibo;long revisaoCarteira;long moedas;long diamantes;long xpJornada;int capituloLiberado;JsonNode resultado;boolean idempotente;}
    @Value public static class CapituloVisao {int numero;String bioma;boolean concluido;}
    @Value public static class ItemVisao {String id;String ficha;String origem;String local;}
    @Value public static class PerfilV2 {boolean iniciada;Long raiz;int capituloLiberado;long xpJornada;long revisaoCarteira;long moedas;long diamantes;List<CapituloVisao> capitulos;List<ItemVisao> itens;Map<String,String> equipados;}
    public PerfilV2 perfil(){
        long u=usuario(Acao.LEITURA);
        return WilddrawLeituraTransacional.executar(tx,()->{
            var c=progresso.campanha(u,false);var carteira=dados.carteira(u);
            if(c.isEmpty())return new PerfilV2(false,null,1,0,carteira.getRevisao(),carteira.getMoedas(),carteira.getDiamantes(),List.of(),List.of(),Map.of());
            List<CapituloVisao> fases=new ArrayList<>();
            for(var p:progresso.capitulos(u))fases.add(new CapituloVisao(p.getNumero(),p.getBioma(),p.isConcluido()));
            List<ItemVisao> itens=new ArrayList<>();
            for(var i:progresso.itens(u))itens.add(new ItemVisao(i.getId(),i.getFicha(),i.getOrigem(),i.getLocal()));
            var p=c.get();return new PerfilV2(true,p.getRaiz(),p.getLiberado(),p.getXp(),carteira.getRevisao(),carteira.getMoedas(),carteira.getDiamantes(),List.copyOf(fases),List.copyOf(itens),progresso.equipados(u));
        });
    }
    public TicketV3 aberta(){
        long u=usuario(Acao.LEITURA);
        return WilddrawLeituraTransacional.executar(tx,()->dados.aberta(u).map(t->ticket(t,regra(u,t))).orElse(null));
    }
    /** Recupera a resposta perdida da emissão pelo UUID da operação da própria conta.
     * Não cria ticket/lease, não entrega ID de lease e não autoriza transferência. */
    public TicketV3 consultarOperacao(UUID op){
        long u=usuario(Acao.LEITURA);if(op==null)throw invalido();
        return WilddrawLeituraTransacional.executar(tx,()->dados.porOperacao(u,op).map(p->ticket(p,regra(u,p))).orElse(null));
    }
    public LiquidacaoV2 consultarRecibo(UUID id){
        long u=usuario(Acao.LEITURA);if(id==null)throw invalido();
        return WilddrawLeituraTransacional.executar(tx,()->{
            var p=dados.partida(u,id,false).orElseThrow(WilddrawEconomiaProgressaoV3Servico::invalido);regra(u,p);
            if(!"LIQUIDADA".equals(p.getEstado()))throw conflito("Ticket ainda não liquidado.");
            var recibo=dados.recibo(u,id).orElseThrow(WilddrawEconomiaProgressaoV3Servico::reciboAusente);
            return liquidacao(u,id,recibo,dados.carteira(u),true);
        });
    }
    private long usuario(Acao a){return auth.exigir(Modulo.GAMES,a).getId();}
    private Instant agora(){return clock.instant().truncatedTo(ChronoUnit.MICROS);}
    /** Cliente escolhe apenas número do capítulo já liberado. Raiz, bioma, carga e vagas vêm da conta oficial. */
    public TicketV3 emitir(UUID op,UUID lease,long epoch,int capitulo){
        long u=usuario(Acao.ESCRITA);validar(op,lease,epoch);if(capitulo<1||capitulo>1_000_000)throw invalido();
        return tx.execute(status->{
            var s=saves.bloquear(u);Instant t=agora();
            if(!s.vigente(lease,epoch,t))throw conflito("Lease não está vigente.");
            var anterior=dados.porOperacao(u,op);
            if(anterior.isPresent()){
                var p=anterior.get();exigirVinculo(p,lease,epoch);var r=regra(u,p);
                if(r.getCapitulo()!=capitulo)throw conflito("Operação pertence a outro capítulo.");
                return ticket(p,r);
            }
            if(dados.aberta(u).isPresent())throw conflito("Existe uma tentativa aberta.");
            if(dados.exigeV4(u))throw conflito("A reliquia equipada requer a regra V4.");
            replay.exigirScript();
            var c=progresso.iniciar(u,Integer.toUnsignedLong(sorteio.nextInt()),t);
            var etapa=progresso.capitulo(u,capitulo).orElseThrow(()->conflito("Capítulo ainda não liberado."));
            if(capitulo>c.getLiberado())throw conflito("Capítulo ainda não liberado.");
            var carga=reforco.carga(u,catalogo);if(!carga.containsKey("arco"))throw conflito("Carga oficial sem arma.");
            var p=new WilddrawEconomiaDados.Partida(UUID.randomUUID(),u,op,epoch,lease,WilddrawReplayEconomiaV3Client.VERSAO,c.getRaiz(),
                Integer.toUnsignedLong(sorteio.nextInt()),"ABERTA",null);
            var r=new WilddrawEconomiaRegraV3Dados.Regra(capitulo,etapa.getBioma(),etapa.isConcluido(),carga,progresso.vagas(u));
            dados.inserir(p,t);regras.inserir(u,p.getId(),r);return ticket(p,r);
        });
    }
    public TicketV3 consultar(UUID id){
        long u=usuario(Acao.LEITURA);if(id==null)throw invalido();
        return WilddrawLeituraTransacional.executar(tx,()->{
            var p=dados.partida(u,id,false).orElseThrow(WilddrawEconomiaProgressaoV3Servico::invalido);return ticket(p,regra(u,p));
        });
    }
    public LiquidacaoV2 liquidar(UUID id,UUID lease,long epoch,JsonNode quadros){
        long u=usuario(Acao.ESCRITA);validar(id,lease,epoch);WilddrawReplayEconomiaClient.validarQuadros(quadros);
        final String hash;
        try{byte[] b=json.writeValueAsBytes(quadros);if(b.length>900_000)throw invalido();hash=WilddrawReplayEconomiaClient.sha256(b);}
        catch(tools.jackson.core.JacksonException e){throw invalido();}
        var inicial=dados.partida(u,id,false).orElseThrow(WilddrawEconomiaProgressaoV3Servico::invalido);exigirVinculo(inicial,lease,epoch);
        var r=regra(u,inicial);
        if("LIQUIDADA".equals(inicial.getEstado()))return repetida(u,inicial,hash);
        if(!"ABERTA".equals(inicial.getEstado()))throw conflito("Ticket não está aberto.");
        var s=saves.ler(u).orElseThrow(WilddrawEconomiaProgressaoV3Servico::invalido);if(s.getEpoch()!=epoch||!Objects.equals(s.getLease(),lease))throw conflito("Sessão anterior.");
        exigirPrefixo(u,id,quadros);
        var resultado=replay.verificar(new WilddrawReplayEconomiaV3Client.Regras(id,inicial.getRaiz(),inicial.getSementeCombate(),r.getBioma(),r.getCapitulo(),r.isRepeticao(),r.getCarga(),r.getVagas()),quadros);
        return tx.execute(status->{
            var atual=saves.bloquear(u);var p=dados.partida(u,id,true).orElseThrow(WilddrawEconomiaProgressaoV3Servico::invalido);exigirVinculo(p,lease,epoch);
            if("LIQUIDADA".equals(p.getEstado()))return repetida(u,p,hash);
            if(!"ABERTA".equals(p.getEstado())||p.getRaiz()!=inicial.getRaiz()||p.getSementeCombate()!=inicial.getSementeCombate()||!r.equals(regra(u,p))||
                atual.getEpoch()!=epoch||!Objects.equals(atual.getLease(),lease))throw conflito("Ticket mudou durante a verificação.");
            exigirPrefixo(u,id,quadros);
            var campanha=progresso.campanha(u,true).orElseThrow(WilddrawEconomiaProgressaoV3Servico::invalido);
            var etapa=progresso.capitulo(u,r.getCapitulo()).orElseThrow(WilddrawEconomiaProgressaoV3Servico::invalido);
            if(campanha.getRaiz()!=p.getRaiz()||!etapa.getBioma().equals(r.getBioma())||etapa.isConcluido()!=r.isRepeticao())throw conflito("Progressão oficial mudou.");
            var premio=resultado.getConclusao();int xp=premio==null?0:premio.getXp(),bonus=premio==null?0:premio.getMoedas();
            if((long)resultado.getMoedas()+bonus>1_000_000)throw conflito("Limite de recompensa.");
            Instant t=agora();
            if(premio!=null){
                if(r.isRepeticao()||premio.getCapitulo()!=etapa.getNumero()||!progresso.concluir(u,id,campanha,etapa,xp,t))throw conflito("Conclusão já registrada ou fora de ordem.");
                progresso.inserirItem(u,id,premio.getIdItem(),premio.getFicha(),"CAPITULO",t);
            }
            for(var loot:resultado.getLoot())progresso.inserirItem(u,id,loot.getId(),loot.getFicha(),"LOOT",t);
            var carteira=dados.bloquearCarteira(u);
            int total=resultado.getMoedas()+bonus;
            var nova=new WilddrawEconomiaDados.Carteira(somar(carteira.getRevisao(),1),somar(carteira.getMoedas(),total),somar(carteira.getDiamantes(),resultado.getDiamantes()));
            var recibo=new WilddrawEconomiaDados.Recibo(id,nova.getRevisao(),resultado.getTicks(),total,resultado.getDiamantes(),resultado.getAbates(),resultado.isCapituloConcluido());
            if(!dados.atualizarCarteira(u,carteira.getRevisao(),nova)||!dados.finalizar(u,id,hash,t))throw conflito("Revisão mudou.");
            dados.inserirRecibo(u,recibo,t);progresso.inserirRecibo(u,id,xp,bonus,resultado);dados.removerPrefixo(u,id);
            return liquidacao(u,id,recibo,nova,false);
        });
    }
    private LiquidacaoV2 repetida(long u,WilddrawEconomiaDados.Partida p,String hash){
        if(!Objects.equals(p.getHash(),hash))throw conflito("Ticket já liquidado com outro replay.");
        var recibo=dados.recibo(u,p.getId()).orElseThrow(WilddrawEconomiaProgressaoV3Servico::reciboAusente);
        return liquidacao(u,p.getId(),recibo,dados.carteira(u),true);
    }
    private LiquidacaoV2 liquidacao(long u,UUID id,WilddrawEconomiaDados.Recibo r,WilddrawEconomiaDados.Carteira c,boolean repetida){
        var resultado=progresso.resultado(u,id).orElseThrow(WilddrawEconomiaProgressaoV3Servico::reciboAusente);
        var campanha=progresso.campanha(u,false).orElseThrow(WilddrawEconomiaProgressaoV3Servico::reciboAusente);
        return new LiquidacaoV2(id,r.getRevisao(),c.getRevisao(),c.getMoedas(),c.getDiamantes(),campanha.getXp(),campanha.getLiberado(),resultado,repetida);
    }
    private WilddrawEconomiaRegraV3Dados.Regra regra(long u,WilddrawEconomiaDados.Partida p){
        if(!WilddrawReplayEconomiaV3Client.VERSAO.equals(p.getVersao()))throw conflito("Versão de ticket incompatível.");
        return regras.regra(u,p.getId()).orElseThrow(WilddrawEconomiaProgressaoV3Servico::invalido);
    }
    private static TicketV3 ticket(WilddrawEconomiaDados.Partida p,WilddrawEconomiaRegraV3Dados.Regra r){return new TicketV3(p.getId(),p.getVersao(),p.getRaiz(),p.getSementeCombate(),p.getEstado(),p.getEpoch(),r.getCapitulo(),r.getBioma(),r.isRepeticao(),r.getCarga(),r.getVagas());}
    private void exigirPrefixo(long u,UUID id,JsonNode q){
        dados.prefixo(u,id).ifPresent(p->{try{var a=json.readTree(p.getQuadros());if(!WilddrawEconomiaServico.estendePrefixo(a,q)||p.isTerminalDeclarado()&&!a.equals(q))throw conflito("Replay diverge do prefixo privado.");}
            catch(tools.jackson.core.JacksonException e){throw new FalhaInternaException(e);}});
    }
    private static void validar(UUID id,UUID lease,long epoch){if(id==null||lease==null||epoch<1||epoch>WilddrawSaveContrato.MAX_REVISAO)throw invalido();}
    private static void exigirVinculo(WilddrawEconomiaDados.Partida p,UUID lease,long epoch){if(p.getEpoch()!=epoch||!p.getLease().equals(lease))throw conflito("Ticket pertence a outra sessão.");}
    private static long somar(long a,long b){if(a<0||b<0||a>WilddrawSaveContrato.MAX_REVISAO-b)throw conflito("Limite de saldo.");return a+b;}
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_ECONOMIA_INVALIDA","Ticket de campanha inválido.");}
    private static ConflitoException conflito(String s){return new ConflitoException("WILDDRAW_ECONOMIA_CONFLITO",s);}
    private static FalhaInternaException reciboAusente(){return new FalhaInternaException(new IllegalStateException("Recibo V2 ausente"));}
}
