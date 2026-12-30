package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.*;
import tools.jackson.databind.*;
import lombok.Value;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/** Novo pin V4. Regras lidas exclusivamente do ticket persistido; nao aceita
 * niveis enviados pelo jogador. V2 continua com seu proprio bundle e SHA. */
final class WilddrawReplayEconomiaV4Client {
    static final String VERSAO="campanha-reliquia-v4";
    private static final String SHA_BUNDLE="ec58c3c8aa7f0c7258f6cb2bb04a5738d8268d632264a0480236084078da058a";
    private static final Set<String> VARIAVEIS=Set.of("PATH","SYSTEMROOT","WINDIR","TEMP","TMP");
    private final ObjectMapper json;private final String node;private final Path script;private final WilddrawCatalogoEconomiaV3 catalogo;
    private final Semaphore vagas=new Semaphore(2);
    WilddrawReplayEconomiaV4Client(ObjectMapper json,String node,String script,WilddrawCatalogoEconomiaV3 catalogo){
        this.json=json;this.node=node;this.script=Path.of(script).toAbsolutePath().normalize();this.catalogo=catalogo;
    }
    @Value static class Regras {UUID idPartida;long raiz;long sementeCombate;String bioma;int capitulo;boolean repeticao;Map<String,WilddrawReforcoOficialDados.Peca> carga;int vagasLoot;WilddrawReliquiaOficialDados.Reliquia reliquia;}
    void exigirScript(){
        try{if(!Files.isRegularFile(script)||!Files.isReadable(script)||Files.size(script)>1_000_000L||!SHA_BUNDLE.equals(WilddrawReplayEconomiaClient.sha256(Files.readAllBytes(script))))throw new IOException("Bundle V4 ausente ou divergente");}
        catch(IOException e){throw new FalhaInternaException(e);}
    }
    WilddrawReplayEconomiaV2Client.Resultado verificar(Regras regra,JsonNode quadros){
        int ticks=WilddrawReplayEconomiaClient.validarQuadros(quadros);var base=validarRegras(regra);exigirScript();
        if(!vagas.tryAcquire())throw new LimiteRequisicoesException("Verificacao ocupada; mantenha o replay.");
        Path in=null,out=null,verificado=null;Process processo=null;
        try{
            var r=json.createObjectNode().put("versao",VERSAO).put("idPartida",regra.idPartida.toString().replace("-",""))
                .put("raiz",regra.raiz).put("sementeCombate",regra.sementeCombate).put("bioma",regra.bioma)
                .put("capitulo",regra.capitulo).put("repeticao",regra.repeticao).put("vagasLoot",regra.vagasLoot);
            r.set("carga",json.valueToTree(regra.carga));r.set("reliquia",json.valueToTree(regra.reliquia));var entrada=json.createObjectNode();entrada.set("regras",r);entrada.set("quadros",quadros);
            byte[] bytes=json.writeValueAsBytes(entrada);if(bytes.length>1_000_000)throw invalido();
            in=Files.createTempFile("wilddraw-economia-v4-in-",".json");out=Files.createTempFile("wilddraw-economia-v4-out-",".json");Files.write(in,bytes);
            byte[] pin=Files.readAllBytes(script);if(pin.length>1_000_000||!SHA_BUNDLE.equals(WilddrawReplayEconomiaClient.sha256(pin)))throw new IOException("Pin V4 divergente");
            verificado=Files.createTempFile("wilddraw-economia-v4-pin-",".cjs");Files.write(verificado,pin);
            var cmd=new ProcessBuilder(node,"--max-old-space-size=128",verificado.toString());cmd.environment().keySet().removeIf(k->!VARIAVEIS.contains(k.toUpperCase(Locale.ROOT)));
            processo=cmd.redirectInput(in.toFile()).redirectOutput(out.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if(!processo.waitFor(45,TimeUnit.SECONDS))throw new IOException("Tempo limite do verificador V4");
            if(processo.exitValue()==2)throw invalido();
            if(processo.exitValue()!=0||Files.size(out)>256_000)throw new IOException("Verificacao V4 falhou ou excedeu limite");
            var o=json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(Files.readAllBytes(out));
            // O contrato de resultado de capitulo/loot nao muda. Valida estrutura,
            // limites, identidade, seed/capitulo e premio pela mesma rotina.
            return WilddrawReplayEconomiaV2Client.interpretar(base,ticks,o);
        }catch(InterruptedException e){Thread.currentThread().interrupt();throw new FalhaInternaException(e);}
        catch(IOException e){throw new FalhaInternaException(e);}
        finally{if(processo!=null)processo.destroyForcibly();if(in!=null)try{Files.deleteIfExists(in);}catch(IOException ignored){}if(out!=null)try{Files.deleteIfExists(out);}catch(IOException ignored){}if(verificado!=null)try{Files.deleteIfExists(verificado);}catch(IOException ignored){}vagas.release();}
    }
    private WilddrawReplayEconomiaV2Client.Regras validarRegras(Regras r){
        if(r==null||r.reliquia!=null&&(r.reliquia.getId()==null||r.reliquia.getRaridade()==null||!r.reliquia.getId().matches("wilddraw-v2-[1-9][0-9]{0,18}-(?:[1-5]|participacao)")||!Set.of("lendaria","epica","rara","incomum","comum").contains(r.reliquia.getRaridade())))throw invalido();
        if(r==null||r.idPartida==null||r.raiz<0||r.raiz>0xffffffffL||r.sementeCombate<0||r.sementeCombate>0xffffffffL||r.capitulo<1||r.capitulo>1000000||r.vagasLoot<0||r.vagasLoot>480||r.bioma==null||!WilddrawEconomiaProgressaoDados.BIOMAS.contains(r.bioma)||r.carga==null||!r.carga.containsKey("arco")||r.carga.size()>11)throw invalido();
        Map<String,String> fichas=new HashMap<>();
        for(var e:r.carga.entrySet()){var p=e.getValue();if(p==null||p.getNivel()<0||p.getNivel()>5||p.getGemas()==null)throw invalido();
            var f=catalogo.ficha(p.getFicha()).orElseThrow(WilddrawReplayEconomiaV4Client::invalido);
            if(!f.getSlots().contains(e.getKey())||p.getGemas().size()!=f.getEncaixes().get(p.getNivel())||p.getEncanto()!=null&&(p.getNivel()<1||!f.getEncantos().contains(p.getEncanto()))||p.getGemas().stream().anyMatch(g->g!=null&&!WilddrawAprimoramentosOficiaisDados.GEMAS.contains(g)))throw invalido();
            fichas.put(e.getKey(),p.getFicha());
        }
        return new WilddrawReplayEconomiaV2Client.Regras(r.idPartida,r.raiz,r.sementeCombate,r.bioma,r.capitulo,r.repeticao,Map.copyOf(fichas),r.vagasLoot);
    }
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_ECONOMIA_REPLAY_INVALIDO","Replay da campanha V4 invalido ou ainda nao concluido.");}
}
