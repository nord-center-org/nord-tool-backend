package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.FalhaInternaException;
import tools.jackson.databind.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Catalogo derivado das regras reais do frontend; SHA imutavel por versao. */
final class WilddrawCatalogoEconomiaV3 {
    static final String VERSAO="campanha-aprimorada-v3";
    private static final String SHA="54f286c095decb552527e24782a42be5276fb696f6583cb72f4525859ffeec39";
    private static final Set<String> SLOTS=Set.of("arco","armaReserva","cabeca","torso","maos","pernas","pes","manto","amuleto","anel1","anel2");
    private final Map<String,Ficha> fichas;
    private final Map<String,Receita> receitas;
    @lombok.Value static class Receita {String id;String bioma;String ficha;Map<String,Integer> materiais;}
    @lombok.Value static class Ficha {String id;Set<String> slots;String raridade;List<Integer> reforcoMoedas;List<Integer> reforcoDiamantes;int encantoMoedas;int encantoDiamantes;Set<String> encantos;List<Integer> encaixes;}
    WilddrawCatalogoEconomiaV3(ObjectMapper json,String caminho){
        try{
            Path p=Path.of(caminho).toAbsolutePath().normalize();if(!Files.isRegularFile(p)||Files.size(p)>200_000)throw invalido();
            byte[] b=Files.readAllBytes(p);if(!SHA.equals(WilddrawReplayEconomiaClient.sha256(b)))throw invalido();
            var v=json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(b);
            if(v==null||!v.isObject()||v.size()!=4||!VERSAO.equals(v.path("versao").textValue())||!v.path("itens").isArray()||v.path("itens").size()!=70||!v.path("receitas").isArray()||v.path("receitas").size()!=20)throw invalido();
            if(!textos(v.path("gemas"),Set.of("rubi","safira","esmeralda","ambar","ametista","onix")).equals(Set.of("rubi","safira","esmeralda","ambar","ametista","onix")))throw invalido();
            Map<String,Ficha> m=new HashMap<>();
            for(var f:v.path("itens")){
                String id=f.path("ficha").textValue(),raridade=f.path("raridade").textValue();
                if(!f.isObject()||f.size()!=9||id==null||!id.matches("[a-z0-9-]{1,100}")||raridade==null||!Set.of("comum","incomum","rara","epica").contains(raridade))throw invalido();
                var slots=textos(f.path("slots"),SLOTS);if(slots.isEmpty())throw invalido();
                var moeda=inteiros(f.path("reforcoMoedas"),5,1,1080);var diamante=inteiros(f.path("reforcoDiamantes"),5,3,7);var encaixes=inteiros(f.path("encaixes"),6,0,3);
                if(!f.path("encantoMoedas").isIntegralNumber()||!f.path("encantoDiamantes").isIntegralNumber()||f.path("encantoMoedas").intValue()<100||f.path("encantoMoedas").intValue()>200||f.path("encantoDiamantes").intValue()!=3)throw invalido();
                var encantos=textos(f.path("encantos"),Set.of("predador","bastiao","vitalidade","passo"));
                if(m.put(id,new Ficha(id,slots,raridade,moeda,diamante,f.path("encantoMoedas").intValue(),3,encantos,encaixes))!=null)throw invalido();
            }
            Map<String,Receita> r=new LinkedHashMap<>();Set<String> biomas=new HashSet<>();
            for(var receita:v.path("receitas")){
                String id=receita.path("id").textValue(),bioma=receita.path("bioma").textValue(),ficha=receita.path("ficha").textValue();
                if(!receita.isObject()||receita.size()!=4||bioma==null||!bioma.matches("[a-z0-9-]{1,32}")||!Objects.equals(id,"regional-v1:"+bioma)||!Objects.equals(ficha,"forjado-"+bioma)||!biomas.add(bioma))throw invalido();
                var f=m.get(ficha);if(f==null||!"incomum".equals(f.getRaridade())||!Set.of("amuleto","anel1","anel2").containsAll(f.getSlots()))throw invalido();
                var materiais=receita.path("materiais");String fragmento="fragmento:"+bioma;
                if(!materiais.isObject()||materiais.size()!=2||!materiais.path(fragmento).isIntegralNumber()||materiais.path(fragmento).intValue()!=2||!materiais.path("sucata-comum").isIntegralNumber()||materiais.path("sucata-comum").intValue()!=1)throw invalido();
                if(r.put(id,new Receita(id,bioma,ficha,Map.of(fragmento,2,"sucata-comum",1)))!=null)throw invalido();
            }
            receitas=Collections.unmodifiableMap(r);
            fichas=Map.copyOf(m);
        }catch(IOException e){throw new FalhaInternaException(e);}
    }
    Optional<Ficha> ficha(String id){return id==null?Optional.empty():Optional.ofNullable(fichas.get(id));}
    Optional<Receita> receita(String id){return id==null?Optional.empty():Optional.ofNullable(receitas.get(id));}
    List<Receita> receitas(){return List.copyOf(receitas.values());}
    int tamanho(){return fichas.size();}
    private static Set<String> textos(JsonNode v,Set<String> permitido)throws IOException{
        if(!v.isArray())throw invalido();Set<String> r=new HashSet<>();for(var x:v)if(!x.isTextual()||!permitido.contains(x.textValue())||!r.add(x.textValue()))throw invalido();return Set.copyOf(r);
    }
    private static List<Integer> inteiros(JsonNode v,int n,int min,int max)throws IOException{
        if(!v.isArray()||v.size()!=n)throw invalido();List<Integer> r=new ArrayList<>();for(var x:v){if(!x.isIntegralNumber()||!x.canConvertToInt()||x.intValue()<min||x.intValue()>max)throw invalido();r.add(x.intValue());}return List.copyOf(r);
    }
    private static IOException invalido(){return new IOException("Catalogo V3 invalido");}
}
