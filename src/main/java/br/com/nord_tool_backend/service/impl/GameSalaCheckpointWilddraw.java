package br.com.nord_tool_backend.service.impl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import java.time.*;
import java.util.*;

/** Checkpoint casual transitório, nunca recibo de economia/ranking.
 * A autorização de quem escreve/lê é feita pela sala antes de chamar esta classe.
 * Fragmentos limitados conservam o limite de WebSocket já existente. */
final class GameSalaCheckpointWilddraw {
    static final int MAX_TEXTO=1_050_000,MAX_FRAGMENTO=24_000,MAX_FRAGMENTOS=44;
    static final Duration INTERVALO=Duration.ofSeconds(3),TEMPO_ENVIO=Duration.ofSeconds(20);
    private UUID envio;private int total,tamanho,proximo;private StringBuilder montando;
    private Instant iniciado;private UUID prontoId;private String pronto;private Instant prontoEm;

    boolean tem(){return pronto!=null;}
    boolean ocupa(){return pronto!=null||montando!=null;}
    void expirarPendente(Instant agora){if(montando!=null&&!agora.isBefore(iniciado.plus(TEMPO_ENVIO)))interromper();}
    void interromper(){envio=null;montando=null;iniciado=null;total=tamanho=proximo=0;}
    void limpar(){interromper();prontoId=null;pronto=null;prontoEm=null;}
    boolean iniciar(JsonNode n,Instant agora){
        UUID id=uuid(n.get("id"));int t=inteiro(n.get("partes")),l=inteiro(n.get("tamanho"));
        if(n.size()!=4||id==null||l<1||l>MAX_TEXTO||t<1||t>MAX_FRAGMENTOS||t!=(l+MAX_FRAGMENTO-1)/MAX_FRAGMENTO)return false;
        if(prontoId!=null&&prontoId.equals(id)||prontoEm!=null&&agora.isBefore(prontoEm.plus(INTERVALO)))return false;
        if(montando!=null&&agora.isBefore(iniciado.plus(TEMPO_ENVIO)))return false;
        interromper();envio=id;total=t;tamanho=l;montando=new StringBuilder(l);iniciado=agora;return true;
    }
    boolean parte(JsonNode n,Instant agora){
        UUID id=uuid(n.get("id"));int i=inteiro(n.get("i"));JsonNode v=n.get("d");
        if(montando==null||n.size()!=4||!Objects.equals(envio,id)||i!=proximo||v==null||!v.isTextual()||!agora.isBefore(iniciado.plus(TEMPO_ENVIO)))return false;
        String bruto=v.textValue();int esperado=Math.min(MAX_FRAGMENTO,tamanho-montando.length());
        if(bruto.length()!=esperado||!bruto.matches("[A-Za-z0-9+/]*={0,2}")||i<total-1&&bruto.indexOf('=')>=0){interromper();return false;}
        montando.append(bruto);proximo++;return true;
    }
    boolean terminar(JsonNode n,Instant agora){
        UUID id=uuid(n.get("id"));
        if(n.size()!=2||montando==null||!Objects.equals(envio,id)||!agora.isBefore(iniciado.plus(TEMPO_ENVIO))||proximo!=total||montando.length()!=tamanho)return false;
        String novo=montando.toString();
        try{Base64.getDecoder().decode(novo);}catch(IllegalArgumentException e){interromper();return false;}
        pronto=novo;prontoId=id;prontoEm=agora;interromper();return true;
    }
    List<ObjectNode> enviar(ObjectMapper mapper){
        if(pronto==null)return List.of();
        int n=(pronto.length()+MAX_FRAGMENTO-1)/MAX_FRAGMENTO;
        var r=new ArrayList<ObjectNode>(n+2);
        r.add(mapper.createObjectNode().put("t","wd-retomar-inicio").put("id",prontoId.toString()).put("partes",n).put("tamanho",pronto.length()));
        for(int i=0;i<n;i++)r.add(mapper.createObjectNode().put("t","wd-retomar-parte").put("id",prontoId.toString()).put("i",i).put("d",pronto.substring(i*MAX_FRAGMENTO,Math.min(pronto.length(),(i+1)*MAX_FRAGMENTO))));
        r.add(mapper.createObjectNode().put("t","wd-retomar-fim").put("id",prontoId.toString()));
        return r;
    }
    private static int inteiro(JsonNode n){return n!=null&&n.isIntegralNumber()&&n.canConvertToInt()?n.intValue():-1;}
    private static UUID uuid(JsonNode n){if(n==null||!n.isTextual()||n.textValue().length()!=36)return null;try{return UUID.fromString(n.textValue());}catch(IllegalArgumentException e){return null;}}
}
