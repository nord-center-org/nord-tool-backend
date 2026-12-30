package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.FalhaInternaException;
import br.com.nord_tool_backend.exception.LimiteRequisicoesException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import lombok.Value;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/** Draft V2 separado do verificador V1, ainda não roteado. Regras exclusivamente
 * internas do futuro ticket de capítulo/carga comprovadamente possuída. */
class WilddrawReplayEconomiaV2Client {
    static final String VERSAO="campanha-loot-v2";
    private static final String SHA_BUNDLE="d80c5a6024afd707600c4bdf692c4afaf7ac4eb98147fe5c55267254d01b5126";
    private static final Set<String> VARIAVEIS=Set.of("PATH","SYSTEMROOT","WINDIR","TEMP","TMP");
    private static final Set<String> SLOTS=Set.of("arco","armaReserva","cabeca","torso","maos","pernas","pes","manto","amuleto","anel1","anel2");
    private static final List<String> PREMIOS=List.of("amuleto-travessia","anel-merito","anel-abrigado");
    private final ObjectMapper json;private final String node;private final Path script;private final Semaphore vagas=new Semaphore(2);
    WilddrawReplayEconomiaV2Client(ObjectMapper json,String node,String script){
        this.json=json;this.node=node;this.script=Path.of(script).toAbsolutePath().normalize();
    }
    @Value static class Regras { UUID idPartida;long raiz;long sementeCombate;String bioma;int capitulo;boolean repeticao;Map<String,String> carga;int vagasLoot; }
    @Value static class Loot {String id;String ficha;int capitulo;long evento;String bioma;String fonte;}
    @Value static class Conclusao {int capitulo;String bioma;long passo;long tempo;int xp;int moedas;String idItem;String ficha;}
    @Value static class Resultado {int ticks;int moedas;int diamantes;int abates;boolean capituloConcluido;List<Loot> loot;Conclusao conclusao;}

    private void exigirScript(){
        try{
            if(!Files.isRegularFile(script)||!Files.isReadable(script)||Files.size(script)>1_000_000L||
                !SHA_BUNDLE.equals(WilddrawReplayEconomiaClient.sha256(Files.readAllBytes(script))))throw new IOException("Bundle V2 ausente ou divergente");
        }catch(IOException e){throw new FalhaInternaException(e);}
    }
    Resultado verificar(Regras regra,JsonNode quadros){
        int ticks=WilddrawReplayEconomiaClient.validarQuadros(quadros);validarRegras(regra);exigirScript();
        if(!vagas.tryAcquire())throw new LimiteRequisicoesException("Verificação ocupada; mantenha o replay e tente novamente.");
        Path in=null,out=null;Process processo=null;
        try{
            var r=json.createObjectNode().put("versao",VERSAO).put("idPartida",semHifen(regra.idPartida))
                    .put("raiz",regra.raiz).put("sementeCombate",regra.sementeCombate).put("bioma",regra.bioma)
                    .put("capitulo",regra.capitulo).put("repeticao",regra.repeticao).put("vagasLoot",regra.vagasLoot);
            r.set("carga",json.valueToTree(regra.carga));
            var entrada=json.createObjectNode();entrada.set("regras",r);entrada.set("quadros",quadros);
            byte[] bytes=json.writeValueAsBytes(entrada);if(bytes.length>1_000_000)throw invalido();
            in=Files.createTempFile("wilddraw-economia-v2-in-",".json");out=Files.createTempFile("wilddraw-economia-v2-out-",".json");Files.write(in,bytes);
            var cmd=new ProcessBuilder(node,"--max-old-space-size=128",script.toString());
            cmd.environment().keySet().removeIf(k->!VARIAVEIS.contains(k.toUpperCase(Locale.ROOT)));
            // Não esperar com stdout em pipe: um lote de loot maior pode preencher o buffer.
            processo=cmd.redirectInput(in.toFile()).redirectOutput(out.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if(!processo.waitFor(45,TimeUnit.SECONDS))throw new IOException("Tempo limite do verificador V2");
            if(processo.exitValue()==2)throw invalido();
            if(processo.exitValue()!=0||Files.size(out)>256_000)throw new IOException("Verificação V2 falhou ou excedeu limite");
            var o=json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(Files.readAllBytes(out));
            return interpretar(regra,ticks,o);
        }catch(InterruptedException e){Thread.currentThread().interrupt();throw new FalhaInternaException(e);}
        catch(IOException e){throw new FalhaInternaException(e);}
        finally{
            if(processo!=null)processo.destroyForcibly();
            if(in!=null)try{Files.deleteIfExists(in);}catch(IOException ignored){}
            if(out!=null)try{Files.deleteIfExists(out);}catch(IOException ignored){}
            vagas.release();
        }
    }
    private static void validarRegras(Regras r){
        if(r==null||r.idPartida==null||r.raiz<0||r.raiz>0xffffffffL||r.sementeCombate<0||r.sementeCombate>0xffffffffL||
            !codigo(r.bioma)||r.capitulo<1||r.capitulo>1_000_000||r.vagasLoot<0||r.vagasLoot>480||r.carga==null||
            !r.carga.containsKey("arco")||r.carga.size()>SLOTS.size()||
            r.carga.entrySet().stream().anyMatch(e->!SLOTS.contains(e.getKey())||!codigo(e.getValue())))throw invalido();
    }
    static Resultado interpretar(Regras r,int ticks,JsonNode o)throws IOException{
        if(o==null||!o.isObject()||o.size()!=8||!o.path("terminou").isBoolean()||!o.path("terminou").booleanValue()||
            !o.path("capituloConcluido").isBoolean()||!inteiro(o.path("ticks"),ticks,ticks)||!inteiro(o.path("moedas"),0,1_000_000)||
            !inteiro(o.path("diamantes"),0,1_000_000)||!inteiro(o.path("abates"),0,1_000_000)||
            !o.path("loot").isArray()||o.path("loot").size()>r.vagasLoot||!o.has("conclusao"))throw resposta();
        List<Loot> loot=new ArrayList<>();Set<String> ids=new HashSet<>();
        for(JsonNode l:o.path("loot")){
            var origem=l.path("origem");
            if(!l.isObject()||l.size()!=3||!texto(l,"id")||!textoCodigo(l,"ficha")||
                !origem.isObject()||origem.size()!=6||!texto(origem,"partida")||!semHifen(r.idPartida).equals(origem.path("partida").textValue())||
                !inteiro(origem.path("vaga"),0,0)||!inteiro(origem.path("capitulo"),r.capitulo,r.capitulo)||
                !inteiro(origem.path("evento"),0,9007199254740991L)||!texto(origem,"bioma")||!r.bioma.equals(origem.path("bioma").textValue())||
                !texto(origem,"fonte")||!Set.of("elite","chefe").contains(origem.path("fonte").textValue()))throw resposta();
            long evento=origem.get("evento").longValue();String id="loot:"+semHifen(r.idPartida)+":0:"+r.capitulo+":"+evento;
            if(!id.equals(l.path("id").textValue())||!ids.add(id))throw resposta();
            loot.add(new Loot(id,l.path("ficha").textValue(),r.capitulo,evento,r.bioma,origem.path("fonte").textValue()));
        }
        boolean concluido=o.path("capituloConcluido").booleanValue();
        JsonNode c=o.get("conclusao");Conclusao conclusao=null;
        if(concluido&&!r.repeticao){
            var premio=c.path("premio");var item=c.path("item");
            int xp=6+Math.min(10,((r.capitulo-1)/5)*2),moedas=20+Math.min(40,(r.capitulo-1)*2);
            if(!c.isObject()||c.size()!=6||!inteiro(c.path("capitulo"),r.capitulo,r.capitulo)||!texto(c,"bioma")||!r.bioma.equals(c.path("bioma").textValue())||
                !inteiro(c.path("passo"),1,ticks)||!inteiro(c.path("tempo"),1,c.path("passo").longValue())||
                !premio.isObject()||premio.size()!=3||!inteiro(premio.path("v"),1,1)||!inteiro(premio.path("xp"),xp,xp)||!inteiro(premio.path("moedas"),moedas,moedas)||
                !item.isObject()||item.size()!=2||!texto(item,"id")||!texto(item,"ficha")||!("recompensa:capitulo:"+r.capitulo).equals(item.path("id").textValue())||
                !PREMIOS.get((r.capitulo-1)%PREMIOS.size()).equals(item.path("ficha").textValue()))throw resposta();
            conclusao=new Conclusao(r.capitulo,r.bioma,c.path("passo").longValue(),c.path("tempo").longValue(),xp,moedas,item.path("id").textValue(),item.path("ficha").textValue());
        }else if(!c.isNull())throw resposta();
        return new Resultado(ticks,o.path("moedas").intValue(),o.path("diamantes").intValue(),o.path("abates").intValue(),concluido,List.copyOf(loot),conclusao);
    }
    private static boolean codigo(String s){return s!=null&&s.matches("[a-z0-9-]{1,100}");}
    private static boolean texto(JsonNode n,String k){return n.path(k).isTextual();}
    private static boolean textoCodigo(JsonNode n,String k){return texto(n,k)&&codigo(n.path(k).textValue());}
    private static boolean inteiro(JsonNode n,long min,long max){return n.isIntegralNumber()&&n.canConvertToLong()&&n.longValue()>=min&&n.longValue()<=max;}
    private static String semHifen(UUID id){return id.toString().replace("-","");}
    private static IOException resposta(){return new IOException("Resposta do verificador V2 inválida");}
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_ECONOMIA_REPLAY_INVALIDO","Replay da campanha V2 inválido ou ainda não concluído.");}
}
