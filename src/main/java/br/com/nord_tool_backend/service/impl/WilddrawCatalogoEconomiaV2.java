package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.FalhaInternaException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Catálogo da mesma versão do motor, derivado da fonte do frontend e pinado.
 * Posse do item é conferida separadamente no ledger JDBC. */
class WilddrawCatalogoEconomiaV2 {
    private static final String SHA="1d780df1cb458b2af691e9f70281144ec519fa12cc418dec5ef26afa73d3d038";
    private static final Set<String> SLOTS=Set.of("arco","armaReserva","cabeca","torso","maos","pernas","pes","manto","amuleto","anel1","anel2");
    private final Map<String,Set<String>> itens;
    WilddrawCatalogoEconomiaV2(ObjectMapper json,String caminho){
        try{
            Path p=Path.of(caminho).toAbsolutePath().normalize();
            if(!Files.isRegularFile(p)||Files.size(p)>100_000)throw new IOException("Catálogo V2 ausente");
            byte[] bytes=Files.readAllBytes(p);
            if(!SHA.equals(WilddrawReplayEconomiaClient.sha256(bytes)))throw new IOException("Catálogo V2 divergente");
            var v=json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(bytes);
            if(v==null||!v.isObject()||v.size()!=2||!"campanha-loot-v2".equals(v.path("versao").textValue())||!v.path("itens").isArray()||v.path("itens").size()!=50)throw invalido();
            Map<String,Set<String>> mapa=new HashMap<>();
            for(var f:v.path("itens")){
                if(!f.isObject()||f.size()!=2||!f.path("ficha").isTextual()||!f.path("ficha").textValue().matches("[a-z0-9-]{1,100}")||!f.path("slots").isArray()||f.path("slots").isEmpty())throw invalido();
                Set<String> slots=new HashSet<>();
                for(var s:f.path("slots"))if(!s.isTextual()||!SLOTS.contains(s.textValue())||!slots.add(s.textValue()))throw invalido();
                if(mapa.put(f.path("ficha").textValue(),Set.copyOf(slots))!=null)throw invalido();
            }
            itens=Map.copyOf(mapa);
        }catch(IOException e){throw new FalhaInternaException(e);}
    }
    boolean encaixa(String ficha,String slot){return ficha!=null&&slot!=null&&itens.getOrDefault(ficha,Set.of()).contains(slot);}
    boolean conhecida(String ficha){return ficha!=null&&itens.containsKey(ficha);}
    int tamanho(){return itens.size();}
    private static IOException invalido(){return new IOException("Catálogo V2 inválido");}
}
