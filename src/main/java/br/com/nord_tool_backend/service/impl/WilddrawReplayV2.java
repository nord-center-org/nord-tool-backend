package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.FalhaInternaException;
import br.com.nord_tool_backend.exception.LimiteRequisicoesException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.*;
import java.security.*;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * Versioned verifier, intentionally not wired to Spring until an approved
 * neutral-engine bundle exists. The server provisions each version and hash;
 * a request never controls the executable path, command or expected digest.
 */
final class WilddrawReplayV2 implements WilddrawCompeticaoTentativas.Verificador {
    private static final int MAX_SCRIPT=8*1024*1024;
    private static final Set<String> VARIAVEIS=Set.of("PATH","SYSTEMROOT","WINDIR","TEMP","TMP");
    private final ObjectMapper json;
    private final String node;
    private final Path pasta;
    private final Semaphore vagas=new Semaphore(2);

    WilddrawReplayV2(ObjectMapper json,String node,Path pasta) {
        this.json=json;this.node=node;this.pasta=pasta.toAbsolutePath().normalize();
    }

    @Override public void exigir(WilddrawCompeticaoRegra regra) {
        try { bundle(regra); if(!nodeDisponivel())throw new IOException("Node Wilddraw V2 indisponivel"); }
        catch(IOException ex){throw new FalhaInternaException(ex);}
    }

    private boolean nodeDisponivel(){
        Path caminho=Path.of(node);
        if(caminho.isAbsolute()||caminho.getNameCount()>1)
            return Files.isRegularFile(caminho)&&Files.isReadable(caminho);
        String path=System.getenv("PATH");
        if(path==null)return false;
        String nome=java.io.File.separatorChar==92&&!node.toLowerCase(Locale.ROOT).endsWith(".exe")?node+".exe":node;
        for(String item:path.split(java.util.regex.Pattern.quote(java.io.File.pathSeparator)))
            if(!item.isBlank()&&Files.isRegularFile(Path.of(item.replace("\"",""),nome)))return true;
        return false;
    }
    private byte[] bundle(WilddrawCompeticaoRegra regra)throws IOException{
        Path arquivo=pasta.resolve(regra.getVersaoMotor()+".cjs").normalize();
        if(!arquivo.getParent().equals(pasta)||!Files.isRegularFile(arquivo,LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Motor Wilddraw V2 indisponivel");
        byte[] bytes;
        try(var entrada=Files.newInputStream(arquivo)){bytes=entrada.readNBytes(MAX_SCRIPT+1);}
        if(bytes.length>MAX_SCRIPT||!regra.getSha256Motor().equals(sha256(bytes)))
            throw new IOException("Hash do motor Wilddraw V2 divergente");
        return bytes;
    }

    @Override public int validar(WilddrawCompeticaoRegra regra,JsonNode quadros){
        validarQuadros(quadros);
        if(!vagas.tryAcquire())throw new LimiteRequisicoesException("Verificacao ocupada. Tente novamente.");
        Path script=null,entrada=null;
        Process processo=null;
        try{
            // Execute the exact bytes that were verified, not a mutable file path.
            byte[] bytes=bundle(regra);
            script=Files.createTempFile("wilddraw-v2-", ".cjs");
            Files.write(script,bytes);
            entrada=Files.createTempFile("wilddraw-v2-", ".json");
            var payload=json.createObjectNode();
            payload.put("contrato",WilddrawCompeticaoRegra.CONTRATO);
            payload.put("particao",regra.particao());
            var r=payload.putObject("regra");
            r.put("edicao",regra.getEdicao());r.put("modo",regra.getModo());
            r.put("dificuldade",regra.getDificuldade());r.put("versaoRegra",regra.getVersaoRegra());
            r.put("versaoMotor",regra.getVersaoMotor());r.put("bioma",regra.getBioma());r.put("semente",regra.getSemente());
            if(regra.getLimite()==null)r.putNull("limite");else r.put("limite",regra.getLimite());
            r.put("perfil",WilddrawCompeticaoRegra.PERFIL);
            payload.set("quadros",quadros);
            json.writeValue(entrada.toFile(),payload);
            var comando=new ProcessBuilder(node,"--max-old-space-size=128",script.toString());
            comando.environment().keySet().removeIf(k->!VARIAVEIS.contains(k.toUpperCase(Locale.ROOT)));
            processo=comando.redirectInput(entrada.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            if(!processo.waitFor(45,TimeUnit.SECONDS))throw new IOException("Tempo limite do verificador Wilddraw V2");
            if(processo.exitValue()==2)throw invalido();
            if(processo.exitValue()!=0)throw new IOException("Falha no verificador Wilddraw V2");
            byte[] saida=processo.getInputStream().readNBytes(4097);
            if(saida.length>4096)throw new IOException("Resposta do motor excede limite");
            var resposta=json.reader().with(tools.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .readTree(saida);
            if(resposta==null||!resposta.isObject()||resposta.size()!=5
                    ||!WilddrawCompeticaoRegra.CONTRATO.equals(resposta.path("contrato").asText())
                    ||!regra.particao().equals(resposta.path("particao").asText())
                    ||!WilddrawCompeticaoRegra.PERFIL.equals(resposta.path("perfil").asText())
                    ||!resposta.path("concluido").isBoolean()
                    ||!resposta.path("pontuacao").isIntegralNumber()||!resposta.path("pontuacao").canConvertToInt()
                    ||resposta.path("pontuacao").intValue()<0)
                throw new IOException("Resposta de versao ou perfil invalida");
            if(!resposta.path("concluido").booleanValue())throw invalido();
            return resposta.path("pontuacao").intValue();
        }catch(IOException ex){throw new FalhaInternaException(ex);}
        catch(InterruptedException ex){Thread.currentThread().interrupt();throw new FalhaInternaException(ex);}
        finally{
            if(processo!=null){processo.destroyForcibly();try{processo.getInputStream().close();}catch(IOException ignored){}}
            apagar(script);apagar(entrada);vagas.release();
        }
    }

    static int validarQuadros(JsonNode quadros){
        if(quadros==null||!quadros.isArray()||quadros.isEmpty()||quadros.size()>60000)throw invalido();
        int ticks=0;
        for(var q:quadros){
            if(!q.isArray()||q.size()!=5||!inteiro(q.get(0),1,60000-ticks)||!inteiro(q.get(1),-127,127)||!inteiro(q.get(2),-127,127)||!inteiro(q.get(3),0,3))throw invalido();
            var carta=q.get(4);int n=q.get(0).intValue();
            if(!carta.isNull()&&(n!=1||!carta.isTextual()||!carta.textValue().matches("[\\p{L}\\p{M}0-9_-]{1,80}")))throw invalido();
            ticks+=n;
        }
        return ticks;
    }
    private static boolean inteiro(JsonNode v,int min,int max){return v!=null&&v.isIntegralNumber()&&v.canConvertToInt()&&v.intValue()>=min&&v.intValue()<=max;}
    static String sha256(byte[] bytes){
        try{
            byte[] digest=MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder hex=new StringBuilder(64);
            for(byte b:digest)hex.append(String.format(Locale.ROOT,"%02x",b&0xff));
            return hex.toString();
        }catch(NoSuchAlgorithmException ex){throw new IllegalStateException(ex);}
    }

    private static void apagar(Path arquivo){
        if(arquivo!=null)try{Files.deleteIfExists(arquivo);}catch(IOException ignored){/* arquivos temporarios sem conta */}
    }
    private static EntradaInvalidaException invalido(){
        return new EntradaInvalidaException("WILDDRAW_REPLAY_INVALIDO","Replay invalido ou incompleto");
    }
}
