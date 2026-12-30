package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.JsonNodeFactory;
import java.math.BigDecimal;
import java.security.*;
import java.util.*;
import java.util.regex.Pattern;

/** Versioned, closed allowlist for untrusted non-economic save metadata. */
final class WilddrawSaveContrato {
    static final int SCHEMA=1,SCHEMA_PORTATIL=2;
    static final long MAX_REVISAO=9007199254740991L;
    static final int MAX_BYTES=1_000_000;
    private static final Set<String> BIOMAS=Set.of("jardim","geada","eclipse","brejo-sinos","costa-afundada",
            "mina-ambar","desfiladeiro-sal","forja-submersa","picos-vidro","deserto-cinza","falesias-cobre",
            "biblioteca-viva","campo-esporos","bosque-invertido","bastilha-trovao","recife-madreperola",
            "salao-espelhos","pomar-celeste","vale-ossadas","cratera-rubra");
    private static final Set<String> BIOTIPOS=Set.of("esguio","equilibrado","atletico","robusto","compacto");
    private static final Set<String> ORIGENS=Set.of("vigia","cartografo","descendente","peregrino");
    private static final Pattern CODIGO=Pattern.compile("[a-zA-Z0-9][a-zA-Z0-9_-]{0,79}");
    private static final Pattern CODIGO_PODER=Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{N}_-]{0,79}");
    private WilddrawSaveContrato(){}

    static byte[] validar(ObjectMapper json,int schema,long revisaoBase,UUID operacao,JsonNode snapshot){
        if((schema!=SCHEMA&&schema!=SCHEMA_PORTATIL)||revisaoBase<0||revisaoBase>=MAX_REVISAO||operacao==null||snapshot==null)
            throw invalido();
        campos(snapshot,"preferencias","campanhaLocal","descobertas","diario","checkpointLocal");
        boolean v2=schema==SCHEMA_PORTATIL;
        preferencias(snapshot.get("preferencias"),v2);
        var campanha=snapshot.get("campanhaLocal");
        if(!campanha.isNull())campanha(campanha,v2);
        descobertas(snapshot.get("descobertas"),v2);
        var diario=snapshot.get("diario");
        if(!diario.isNull()){
            if(campanha.isNull())throw invalido();
            diario(diario,v2);
        }
        var checkpoint=snapshot.get("checkpointLocal");
        if(!checkpoint.isNull()){
            if(v2)WilddrawCheckpointNativoV2.validar(json,checkpoint,campanha);else checkpoint(checkpoint,campanha);
        }
        try{
            byte[] bytes=json.writeValueAsBytes(canonico(snapshot));
            if(bytes.length>MAX_BYTES)throw invalido();
            return bytes;
        }catch(tools.jackson.core.JacksonException ex){throw invalido();}
    }

    /** A replay prefix for offline campaign resume, never an authoritative result. */
    private static void checkpoint(JsonNode c,JsonNode campanha){
        if(campanha.isNull())throw invalido();
        campos(c,"contrato","versaoMotor","idPartida","modo","raiz","capitulo","bioma","semente","sementeCombate","quadros");
        membro(c.get("contrato"),Set.of("wilddraw-campanha-checkpoint-v1"));
        membro(c.get("modo"),Set.of("expedicao"));
        if(!c.get("versaoMotor").isTextual()||!CODIGO.matcher(c.get("versaoMotor").textValue()).matches())throw invalido();
        if(!c.get("idPartida").isTextual()||!c.get("idPartida").textValue().matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}"))throw invalido();
        long raiz=inteiro(c.get("raiz"),0,0xffffffffL),cap=inteiro(c.get("capitulo"),1,campanha.get("capitulo").longValue());
        if(raiz!=campanha.get("raiz").longValue())throw invalido();
        String bioma=membro(c.get("bioma"),BIOMAS);
        boolean conhecido=false;
        for(JsonNode item:campanha.get("historico"))if(item.get("capitulo").longValue()==cap&&item.get("bioma").asText().equals(bioma))conhecido=true;
        if(!conhecido)throw invalido();
        inteiro(c.get("semente"),0,0xffffffffL);inteiro(c.get("sementeCombate"),0,0xffffffffL);
        var quadros=c.get("quadros");
        // An empty prefix is a valid checkpoint before the first input.
        if(!quadros.isArray())throw invalido();
        if(!quadros.isEmpty())WilddrawReplayClient.validarQuadros(quadros);
    }
    private static void preferencias(JsonNode p,boolean v2){
        if(v2)campos(p,"biotipo","camera","som","avisos","hud","feedback","desempenho","tutorial");
        else campos(p,"biotipo","camera","som","avisos");
        membro(p.get("biotipo"),BIOTIPOS);
        var c=p.get("camera");campos(c,"zoom","cinematica");bool(c.get("cinematica"));
        var zoom=c.get("zoom");
        if(!zoom.isNumber())throw invalido();
        BigDecimal z=zoom.decimalValue();
        if(z.compareTo(BigDecimal.ONE)!=0&&z.compareTo(new BigDecimal("1.12"))!=0&&z.compareTo(new BigDecimal("1.24"))!=0)
            throw invalido();
        var a=p.get("som");campos(a,"efeitosAtivos","volumeEfeitos","musicaAtiva","volumeMusica","vibracao");
        bool(a.get("efeitosAtivos"));bool(a.get("musicaAtiva"));
        inteiro(a.get("volumeEfeitos"),0,100);inteiro(a.get("volumeMusica"),0,100);inteiro(a.get("vibracao"),0,100);
        var avisos=p.get("avisos");campos(avisos,"progresso","conquistas","contratos");
        bool(avisos.get("progresso"));bool(avisos.get("conquistas"));bool(avisos.get("contratos"));
        if(v2){
            var hud=p.get("hud");campos(hud,"densidade","opacidade");
            membro(hud.get("densidade"),Set.of("compacto","completo"));
            if(inteiro(hud.get("opacidade"),65,100)%5!=0)throw invalido();
            var feedback=p.get("feedback");campos(feedback,"intensidade","textoGrande");
            membro(feedback.get("intensidade"),Set.of("suave","normal","intenso"));bool(feedback.get("textoGrande"));
            var desempenho=p.get("desempenho");campos(desempenho,"perfil","adaptar");
            membro(desempenho.get("perfil"),Set.of("economico","equilibrado","alto"));bool(desempenho.get("adaptar"));
            membro(p.get("tutorial"),Set.of("novo","dispensado","concluido"));
        }
    }

    private static void campanha(JsonNode c,boolean v2){
        if(v2){campos(c,"raiz","capitulo","bioma","historico","qualidadeCampoV2","objetivosBiomaV1","ondasTaticasV1","arcoNarrativoV1");flags(c);}
        else campos(c,"raiz","capitulo","bioma","historico");
        long raiz=inteiro(c.get("raiz"),0,0xffffffffL),atual=inteiro(c.get("capitulo"),1,MAX_REVISAO);
        String bioma=membro(c.get("bioma"),BIOMAS);
        var lista=c.get("historico");array(lista,10000);
        long anterior=0;String ultimo=null;
        for(JsonNode item:lista){
            if(v2){campos(item,"raiz","capitulo","bioma","qualidadeCampoV2","objetivosBiomaV1","ondasTaticasV1","arcoNarrativoV1");flags(item);}
            else campos(item,"raiz","capitulo","bioma");
            if(inteiro(item.get("raiz"),0,0xffffffffL)!=raiz)throw invalido();
            long n=inteiro(item.get("capitulo"),1,atual);
            if(n<=anterior)throw invalido();
            ultimo=membro(item.get("bioma"),BIOMAS);anterior=n;
        }
        if(anterior!=atual||!bioma.equals(ultimo))throw invalido();
        if(v2){
            var fim=lista.get(lista.size()-1);
            for(String k:List.of("qualidadeCampoV2","objetivosBiomaV1","ondasTaticasV1","arcoNarrativoV1"))
                if(!c.get(k).equals(fim.get(k)))throw invalido();
        }
    }

    private static void flags(JsonNode c){
        for(String k:List.of("qualidadeCampoV2","objetivosBiomaV1","ondasTaticasV1","arcoNarrativoV1"))bool(c.get(k));
    }
    private static void descobertas(JsonNode d,boolean v2){
        if(v2)campos(d,"biomas","mobs","poderes","sinergias","segredos");
        else campos(d,"biomas","mobs","poderes");
        var biomas=d.get("biomas");array(biomas,20);
        Set<String> vistos=new HashSet<>();
        for(JsonNode b:biomas)if(!vistos.add(membro(b,BIOMAS)))throw invalido();
        var mobs=d.get("mobs");array(mobs,220);vistos.clear();
        for(JsonNode m:mobs){
            if(!m.isTextual())throw invalido();
            String s=m.textValue();int i=s.indexOf(':');
            if(i<=0||!BIOMAS.contains(s.substring(0,i))||!CODIGO.matcher(s.substring(i+1)).matches()||!vistos.add(s))
                throw invalido();
        }
        var poderes=d.get("poderes");array(poderes,100);vistos.clear();
        for(JsonNode p:poderes)
            if(!p.isTextual()||!CODIGO_PODER.matcher(p.textValue()).matches()||!vistos.add(p.textValue()))throw invalido();
        if(v2){
            var sinergias=d.get("sinergias");array(sinergias,100);vistos.clear();
            for(JsonNode x:sinergias)if(!x.isTextual()||!CODIGO.matcher(x.textValue()).matches()||!vistos.add(x.textValue()))throw invalido();
            var segredos=d.get("segredos");array(segredos,60);vistos.clear();
            for(JsonNode x:segredos){
                campos(x,"bioma","tipo","capitulo");
                String b=membro(x.get("bioma"),BIOMAS),t=membro(x.get("tipo"),Set.of("bau","pista","passagem"));
                inteiro(x.get("capitulo"),1,MAX_REVISAO);if(!vistos.add(b+":"+t))throw invalido();
            }
        }
    }

    private static void diario(JsonNode d,boolean v2){
        if(v2){
            campos(d,"origem","arcosLidos","capitulosLidos","capitulosPulados","fechosLidos","pistas","decisoes");
            listaPositivos(d.get("capitulosLidos"));listaPositivos(d.get("capitulosPulados"));listaPositivos(d.get("fechosLidos"));
        }else campos(d,"origem","arcosLidos","pistas","decisoes");
        if(!d.get("origem").isNull())membro(d.get("origem"),ORIGENS);
        listaPositivos(d.get("arcosLidos"));listaPositivos(d.get("pistas"));
        var decisoes=d.get("decisoes");
        if(!decisoes.isObject()||decisoes.size()>10000)throw invalido();
        var it=decisoes.properties().iterator();
        while(it.hasNext()){
            var e=it.next();
            if(!e.getKey().matches("[1-9][0-9]{0,15}"))throw invalido();
            try{if(Long.parseLong(e.getKey())>MAX_REVISAO)throw invalido();}
            catch(NumberFormatException ex){throw invalido();}
            membro(e.getValue(),Set.of("selar","investigar"));
        }
    }

    private static void listaPositivos(JsonNode lista){
        array(lista,10000);Set<Long> unicos=new HashSet<>();
        for(JsonNode n:lista)if(!unicos.add(inteiro(n,1,MAX_REVISAO)))throw invalido();
    }

    private static void campos(JsonNode n,String... nomes){
        if(n==null||!n.isObject()||n.size()!=nomes.length)throw invalido();
        for(String s:nomes)if(!n.has(s))throw invalido();
    }
    private static void array(JsonNode n,int max){if(n==null||!n.isArray()||n.size()>max)throw invalido();}
    private static void bool(JsonNode n){if(n==null||!n.isBoolean())throw invalido();}
    private static long inteiro(JsonNode n,long min,long max){
        if(n==null||!n.isIntegralNumber()||!n.canConvertToLong()||n.longValue()<min||n.longValue()>max)throw invalido();
        return n.longValue();
    }
    private static String membro(JsonNode n,Set<String> valores){
        if(n==null||!n.isTextual()||!valores.contains(n.textValue()))throw invalido();return n.textValue();
    }

    private static JsonNode canonico(JsonNode no){
        if(no.isObject()){
            var saida=JsonNodeFactory.instance.objectNode();
            var campos=new TreeMap<String,JsonNode>();no.properties().iterator().forEachRemaining(e->campos.put(e.getKey(),e.getValue()));
            campos.forEach((k,v)->saida.set(k,canonico(v)));return saida;
        }
        if(no.isArray()){
            var saida=JsonNodeFactory.instance.arrayNode();no.forEach(v->saida.add(canonico(v)));return saida;
        }
        if(no.isIntegralNumber())return JsonNodeFactory.instance.numberNode(no.longValue());
        if(no.isNumber())return JsonNodeFactory.instance.numberNode(no.decimalValue().stripTrailingZeros());
        return no;
    }
    static String sha256(byte[] bytes){
        try{
            byte[] digest=MessageDigest.getInstance("SHA-256").digest(bytes);StringBuilder hex=new StringBuilder(64);
            for(byte b:digest)hex.append(String.format(Locale.ROOT,"%02x",b&255));return hex.toString();
        }catch(NoSuchAlgorithmException ex){throw new IllegalStateException(ex);}
    }
    private static EntradaInvalidaException invalido(){
        return new EntradaInvalidaException("WILDDRAW_SAVE_INVALIDO","Save ou versao de schema invalida");
    }
}
