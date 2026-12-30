package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.core.JacksonException;
import java.util.HashSet;
import java.util.Set;

/** Valida formato, escopo e integridade acidental do checkpoint offline. Nao certifica economia,
 * dano, loot, vitoria, replay oficial ou direito a recompensa. Nunca executar o grafo no servidor. */
final class WilddrawCheckpointNativoV2 {
    private static final int MAX_CORPO=750_000,MAX_NOS=30_000;
    private static final Set<String> CHAVES_BLOQUEADAS=Set.of("constructor","prototype","__proto__");
    private WilddrawCheckpointNativoV2(){}

    static void validar(ObjectMapper json,JsonNode c,JsonNode campanha){
        if(campanha==null||campanha.isNull())throw invalido();
        campos(c,"contrato","versaoMotor","raiz","capitulo","bioma","config","dados");
        if(!texto(c.get("contrato"),"wilddraw-campanha-checkpoint-v2")||!texto(c.get("versaoMotor"),"motor-v3-native-v1"))throw invalido();
        long raiz=numero(c.get("raiz"),0,0xffffffffL),cap=numero(c.get("capitulo"),1,WilddrawSaveContrato.MAX_REVISAO);
        if(raiz!=campanha.get("raiz").longValue()||cap>campanha.get("capitulo").longValue()||!c.get("bioma").isTextual())throw invalido();
        String bioma=c.get("bioma").textValue();
        boolean conhecido=false;
        for(JsonNode item:campanha.get("historico"))if(item.get("capitulo").longValue()==cap&&texto(item.get("bioma"),bioma))conhecido=true;
        if(!conhecido)throw invalido();

        String config=string(c.get("config"),10000);
        JsonNode cfg=ler(json,config,8);
        if(!array(cfg,3)||numero(cfg.get(0),1,1)!=1||numero(cfg.get(2),1,1)!=1)throw invalido();
        String interna=string(cfg.get(1),10000);JsonNode regras=ler(json,interna,8);
        if(!array(regras,2)||!array(regras.get(0),2)||!texto(regras.get(0).get(0),"expedicao")||!texto(regras.get(0).get(1),bioma)||!array(regras.get(1),1))throw invalido();
        JsonNode vaga=regras.get(1).get(0);
        if(!array(vaga,5)||!vaga.get(0).isNull()||!vaga.get(1).isBoolean()||vaga.get(1).booleanValue()
                ||!vaga.get(2).isNull()||!vaga.get(4).isBoolean()||vaga.get(4).booleanValue())throw invalido();
        if(!vaga.get(3).isNull())numero(vaga.get(3),0,63);

        JsonNode d=c.get("dados");campos(d,"versao","rodada","vitorias","pontos","estado");
        numero(d.get("versao"),1,1);numero(d.get("rodada"),1,1);
        if(!array(d.get("vitorias"),1)||numero(d.get("vitorias").get(0),0,0)!=0)throw invalido();
        var pontos=d.get("pontos");if(!pontos.isNull()){if(!array(pontos,1))throw invalido();numero(pontos.get(0),0,1_000_000_000);}
        JsonNode e=d.get("estado");campos(e,"versao","id","config","corpo","checksum");
        numero(e.get("versao"),1,1);
        if(!texto(e.get("id"),"limiar")||!texto(e.get("config"),interna))throw invalido();
        String corpo=string(e.get("corpo"),MAX_CORPO);
        long checksum=numero(e.get("checksum"),0,0xffffffffL);
        int h=0x811c9dc5;for(int i=0;i<corpo.length();i++)h=(h^corpo.charAt(i))*0x01000193;
        if(Integer.toUnsignedLong(h)!=checksum)throw invalido();

        JsonNode grafo=ler(json,corpo,12);
        if(!array(grafo,2)||!grafo.get(1).isArray()||grafo.get(1).size()>MAX_NOS)throw invalido();
        JsonNode nos=grafo.get(1);
        for(JsonNode no:nos)validarNo(no,nos.size());
        JsonNode raizObj=referencia(grafo.get(0),nos,"o");
        JsonNode estado=referencia(campo(raizObj,"estado"),nos,"o");
        if(!texto(campo(estado,"modo"),"expedicao")||!campo(estado,"combateV3").isBoolean()||!campo(estado,"combateV3").booleanValue()
                ||numero(campo(estado,"sementeTerreno"),0,0xffffffffL)!=raiz)throw invalido();
        for(String k:Set.of("capituloReplay","tituloEvento","cercoInfinito","sentinela"))
            if(!falsoOuAusente(campo(estado,k)))throw invalido();
        long andar=numero(campo(estado,"andar"),cap,campanha.get("capitulo").longValue());
        JsonNode biomeEstado=campo(estado,"bioma");
        boolean andarConhecido=false;
        for(JsonNode item:campanha.get("historico"))if(item.get("capitulo").longValue()==andar&&item.get("bioma").equals(biomeEstado))andarConhecido=true;
        if(!andarConhecido||!Set.of("preparo","batalha","ofertas").contains(campo(estado,"fase").asText()))throw invalido();
        JsonNode jogadores=referencia(campo(estado,"jogadores"),nos,"a");
        if(!array(jogadores,1))throw invalido();
        JsonNode jogador=referencia(jogadores.get(0),nos,"o");
        if(!falsoOuAusente(campo(jogador,"bot")))throw invalido();
    }

    private static void validarNo(JsonNode n,int tamanho){
        if(!array(n,2)||!n.get(0).isTextual())throw invalido();
        String tag=n.get(0).asText();JsonNode valor=n.get(1);
        if(tag.equals("g")){numero(valor,0,0xffffffffL);return;}
        if(!valor.isArray()||!Set.of("a","s","m","o").contains(tag))throw invalido();
        Set<String> chaves=new HashSet<>();
        for(JsonNode v:valor){
            if(tag.equals("o")){
                if(!array(v,2)||!v.get(0).isTextual()||CHAVES_BLOQUEADAS.contains(v.get(0).asText())
                        ||!chaves.add(v.get(0).asText()))throw invalido();
                valor(v.get(1),tamanho);
            }else if(tag.equals("m")){
                if(!array(v,2))throw invalido();valor(v.get(0),tamanho);valor(v.get(1),tamanho);
            }else valor(v,tamanho);
        }
    }
    private static void valor(JsonNode v,int tamanho){
        if(v==null)throw invalido();
        if(v.isNull()||v.isBoolean()||v.isTextual()||v.isNumber())return;
        if(array(v,1)&&texto(v.get(0),"u"))return;
        if(array(v,2)&&texto(v.get(0),"n")&&Set.of("Infinity","-Infinity","NaN","-0").contains(v.get(1).asText()))return;
        if(array(v,2)&&texto(v.get(0),"r")){numero(v.get(1),0,tamanho-1);return;}
        throw invalido();
    }
    private static JsonNode referencia(JsonNode r,JsonNode nos,String tag){
        if(!array(r,2)||!texto(r.get(0),"r"))throw invalido();
        JsonNode n=nos.get((int)numero(r.get(1),0,nos.size()-1));
        if(!array(n,2)||!texto(n.get(0),tag))throw invalido();
        return n.get(1);
    }
    private static JsonNode campo(JsonNode obj,String chave){
        for(JsonNode par:obj)if(texto(par.get(0),chave))return par.get(1);
        return tools.jackson.databind.node.MissingNode.getInstance();
    }
    private static boolean falsoOuAusente(JsonNode n){
        return n==null||n.isMissingNode()||n.isNull()||n.isBoolean()&&!n.booleanValue()||array(n,1)&&texto(n.get(0),"u");
    }
    private static JsonNode ler(ObjectMapper json,String s,int maxProfundidade){
        try{
            try(JsonParser p=json.reader().with(tools.jackson.core.StreamReadFeature.STRICT_DUPLICATE_DETECTION).createParser(s)){

                int d=0,tokens=0;
                for(JsonToken t=p.nextToken();t!=null;t=p.nextToken()){
                    if(++tokens>300_000)throw invalido();
                    if(t.isStructStart()&&++d>maxProfundidade)throw invalido();
                    if(t.isStructEnd())d--;
                }
            }
            return json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(s);
        }catch(JacksonException e){throw invalido();}
    }
    private static boolean array(JsonNode n,int tamanho){return n!=null&&n.isArray()&&n.size()==tamanho;}
    private static boolean texto(JsonNode n,String s){return n!=null&&n.isTextual()&&s.equals(n.textValue());}
    private static String string(JsonNode n,int limite){if(n==null||!n.isTextual()||n.textValue().length()>limite)throw invalido();return n.textValue();}
    private static long numero(JsonNode n,long min,long max){if(n==null||!n.isIntegralNumber()||!n.canConvertToLong()||n.longValue()<min||n.longValue()>max)throw invalido();return n.longValue();}
    private static void campos(JsonNode n,String... nomes){if(n==null||!n.isObject()||n.size()!=nomes.length)throw invalido();for(String s:nomes)if(!n.has(s))throw invalido();}
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_CHECKPOINT_INVALIDO","Checkpoint local Wilddraw invalido");}
}
