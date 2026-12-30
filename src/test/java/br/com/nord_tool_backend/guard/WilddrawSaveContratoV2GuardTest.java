package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

/** Guarda do contrato de save: o cliente não injeta estado oficial ou contorna o modo permitido. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawSaveContratoV2GuardTest {
    private final ObjectMapper json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
    /** Checkpoint real gerado pelo motor local criarLimiar, 24 passos, sem conta real. */
    private ObjectNode fixture()throws Exception{
        try(var in=getClass().getResourceAsStream("/wilddraw-save-native-v2.json")){
            assertNotNull(in);return (ObjectNode)json.readTree(in);
        }
    }
    private byte[] validar(JsonNode s){return WilddrawSaveContrato.validar(json,2,0,UUID.randomUUID(),s);}
    @Test void preservaIdsDePoderEmPortugues()throws Exception{
        var s=fixture();var poderes=(ArrayNode)s.path("descobertas").path("poderes");
        for(String id:java.util.List.of("titã","têmpera","sequência","imóvel","refúgio","raçafam","dança","lpoção"))poderes.add(id);
        var salvo=json.readTree(validar(s));assertEquals(poderes,salvo.path("descobertas").path("poderes"));
        poderes.add("<script>");assertThrows(EntradaInvalidaException.class,()->validar(s));
    }
    @Test void preservaMetadadosAtuaisECheckpointNativo()throws Exception{
        var s=fixture();var canonico=json.readTree(validar(s));
        assertEquals(s.path("checkpointLocal").path("dados").path("estado").path("corpo"),
                canonico.path("checkpointLocal").path("dados").path("estado").path("corpo"));
        assertTrue(canonico.path("campanhaLocal").path("ondasTaticasV1").booleanValue());
        assertEquals(1,canonico.path("diario").path("capitulosLidos").get(0).asInt());
        assertEquals("dispensado",canonico.path("preferencias").path("tutorial").asText());
        assertThrows(EntradaInvalidaException.class,()->WilddrawSaveContrato.validar(json,1,0,UUID.randomUUID(),s));
    }
    @Test void recusaFlagsDivergentesCamposEconomicosECheckpointCorrompido()throws Exception{
        var s=fixture();
        ((ObjectNode)s.get("campanhaLocal")).put("qualidadeCampoV2",false);
        assertThrows(EntradaInvalidaException.class,()->validar(s));
        ((ObjectNode)s.get("campanhaLocal")).put("qualidadeCampoV2",true);
        s.put("moedas",99999);assertThrows(EntradaInvalidaException.class,()->validar(s));s.remove("moedas");
        var d=(ObjectNode)s.path("checkpointLocal").path("dados").path("estado");
        long antes=d.path("checksum").asLong();d.put("checksum",antes^1);
        assertThrows(EntradaInvalidaException.class,()->validar(s));
    }
    @Test void checksumRefeitoNaoAutorizaModoCompetitivoNemPrototipo()throws Exception{
        var s=fixture();var d=(ObjectNode)s.path("checkpointLocal").path("dados").path("estado");
        var grafo=(ArrayNode)json.readTree(d.path("corpo").asText());var nos=grafo.get(1);
        JsonNode raiz=nos.get(grafo.get(0).get(1).asInt()).get(1);
        JsonNode ref=campo(raiz,"estado").get(1);
        var estado=(ArrayNode)nos.get(ref.get(1).asInt()).get(1);
        ArrayNode modo=campo(estado,"modo");modo.set(1,json.getNodeFactory().textNode("arena"));
        atualizar(d,grafo);assertThrows(EntradaInvalidaException.class,()->validar(s));
        modo.set(1,json.getNodeFactory().textNode("expedicao"));
        estado.add(json.createArrayNode().add("__proto__").add("x"));
        atualizar(d,grafo);assertThrows(EntradaInvalidaException.class,()->validar(s));
    }
    private static ArrayNode campo(JsonNode obj,String k){for(JsonNode x:obj)if(x.get(0).asText().equals(k))return (ArrayNode)x;throw new AssertionError(k);}
    private void atualizar(ObjectNode d,JsonNode grafo)throws Exception{
        String s=json.writeValueAsString(grafo);int h=0x811c9dc5;for(int i=0;i<s.length();i++)h=(h^s.charAt(i))*0x01000193;
        d.put("corpo",s).put("checksum",Integer.toUnsignedLong(h));
    }
}
