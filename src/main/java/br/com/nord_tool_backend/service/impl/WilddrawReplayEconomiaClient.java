package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.FalhaInternaException;
import br.com.nord_tool_backend.exception.LimiteRequisicoesException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/** Verificador interno do motor. Ticket/regra vêm do banco; o corpo do jogador é só quadros.
 * Primeiro recorte de economia: capítulo inicial, solo, inventário inicial e receita coletada. */
@Component
@ConditionalOnProperty(name="wilddraw.economia.habilitada",havingValue="true")
class WilddrawReplayEconomiaClient {
    static final String VERSAO="campanha-inicial-v1";
    private static final String SHA_BUNDLE="e8dfb4cc907534e067842a57263905a03f95ba0b3c610fdb699ac5e1517e2ea5";
    private static final int MAX_TICKS=60000,MAX_QUADROS=30000,MAX_INPUT=1_000_000;
    private static final Set<String> VARIAVEIS=Set.of("PATH","SYSTEMROOT","WINDIR","TEMP","TMP");
    private final ObjectMapper json;private final String node;private final Path script;
    private final Semaphore vagas=new Semaphore(2);

    WilddrawReplayEconomiaClient(ObjectMapper json,@Value("${WILDDRAW_NODE_BIN:node}") String node,
            @Value("${WILDDRAW_ECONOMIA_REPLAY_SCRIPT:scripts/wilddraw-campanha-economia-replay.cjs}") String script){
        this.json=json;this.node=node;this.script=Path.of(script).toAbsolutePath().normalize();
    }
    @lombok.Value static class Regras {UUID idPartida;long raiz;long sementeCombate;}
    @lombok.Value static class Resultado {int ticks;int moedas;int diamantes;int abates;boolean capituloConcluido;}

    static int validarQuadros(JsonNode q){
        if(q==null||!q.isArray()||q.isEmpty()||q.size()>MAX_QUADROS)throw invalido();
        int ticks=0;
        for(JsonNode f:q){
            if(!f.isArray()||f.size()!=6||!inteiro(f.get(0),1,MAX_TICKS-ticks)||!inteiro(f.get(1),-127,127)
                    ||!inteiro(f.get(2),-127,127)||!inteiro(f.get(3),0,3)||!f.get(5).isBoolean())throw invalido();
            int n=f.get(0).intValue();JsonNode c=f.get(4);
            if(!c.isNull()&&(n!=1||!c.isTextual()||!c.textValue().matches("[\\p{L}\\p{N}_-]{1,80}"))
                    ||f.get(5).booleanValue()&&n!=1)throw invalido();
            ticks+=n;
        }
        return ticks;
    }

    void exigirScript(){
        try{
            if(!Files.isRegularFile(script)||!Files.isReadable(script)||Files.size(script)>1_000_000L)throw new IOException("Verificador economia ausente");
            if(!SHA_BUNDLE.equals(sha256(Files.readAllBytes(script))))throw new IOException("Bundle de economia divergente");
        }catch(IOException e){throw new FalhaInternaException(e);}
    }

    Resultado verificar(Regras regra,JsonNode quadros){
        int ticks=validarQuadros(quadros);exigirScript();
        if(regra==null||regra.idPartida==null||regra.raiz<0||regra.raiz>0xffffffffL||regra.sementeCombate<0||regra.sementeCombate>0xffffffffL)throw invalido();
        if(!vagas.tryAcquire())throw new LimiteRequisicoesException("Validação de campanha ocupada; mantenha o replay e tente novamente.");
        Path arquivo=null;Process processo=null;
        try{
            var r=json.createObjectNode().put("versao",VERSAO).put("idPartida",regra.idPartida.toString().replace("-",""))
                    .put("raiz",regra.raiz).put("sementeCombate",regra.sementeCombate).put("bioma","jardim").put("capitulo",1);
            var entrada=json.createObjectNode();entrada.set("regras",r);entrada.set("quadros",quadros);
            byte[] dados=json.writeValueAsBytes(entrada);if(dados.length>MAX_INPUT)throw invalido();
            arquivo=Files.createTempFile("wilddraw-economia-replay-",".json");Files.write(arquivo,dados);
            var cmd=new ProcessBuilder(node,"--max-old-space-size=128",script.toString());
            cmd.environment().keySet().removeIf(k->!VARIAVEIS.contains(k.toUpperCase(Locale.ROOT)));
            processo=cmd.redirectInput(arquivo.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if(!processo.waitFor(45,TimeUnit.SECONDS))throw new IOException("Tempo limite do verificador de campanha");
            if(processo.exitValue()==2)throw invalido();
            if(processo.exitValue()!=0)throw new IOException("Verificador de campanha falhou");
            byte[] bytes=processo.getInputStream().readNBytes(1025);if(bytes.length>1024)throw new IOException("Resposta excede limite");
            JsonNode o=json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(bytes);
            if(o==null||!o.isObject()||o.size()!=6||!o.path("terminou").isBoolean()||!o.path("terminou").booleanValue()
                    ||!o.path("capituloConcluido").isBoolean()||!inteiro(o.path("ticks"),ticks,ticks)||!inteiro(o.path("moedas"),0,1000000)
                    ||!inteiro(o.path("diamantes"),0,1000000)||!inteiro(o.path("abates"),0,1000000))throw new IOException("Resposta do verificador inválida");
            return new Resultado(ticks,o.get("moedas").intValue(),o.get("diamantes").intValue(),o.get("abates").intValue(),o.get("capituloConcluido").booleanValue());
        }catch(InterruptedException e){Thread.currentThread().interrupt();throw new FalhaInternaException(e);}
        catch(IOException e){throw new FalhaInternaException(e);}
        finally{if(processo!=null){processo.destroyForcibly();try{processo.getInputStream().close();}catch(IOException ignored){}}
            if(arquivo!=null)try{Files.deleteIfExists(arquivo);}catch(IOException ignored){}vagas.release();}
    }

    static String sha256(byte[] bytes){
        try{byte[] d=MessageDigest.getInstance("SHA-256").digest(bytes);var b=new StringBuilder(64);for(byte x:d)b.append(String.format("%02x",x&255));return b.toString();}
        catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    private static boolean inteiro(JsonNode n,long min,long max){return n!=null&&n.isIntegralNumber()&&n.canConvertToLong()&&n.longValue()>=min&&n.longValue()<=max;}
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_ECONOMIA_REPLAY_INVALIDO","Replay da campanha inválido ou ainda não concluído.");}
}
