package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Guarda de autoridade do replay: resultados vêm do verificador oficial, não de alegações do cliente. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawReplayEconomiaV2ClientGuardTest {
    private final ObjectMapper json=new ObjectMapper();
    @Test void terminalRealComLootERecompensaCapitulo()throws Exception{
        var c=new WilddrawReplayEconomiaV2Client(json,"node","scripts/wilddraw-campanha-economia-v2-replay.cjs");
        try(var in=getClass().getResourceAsStream("/wilddraw-economia-v2-replay.json")){
            assertNotNull(in);var f=json.readTree(in);var r=f.get("regras");
            var regras=new WilddrawReplayEconomiaV2Client.Regras(UUID.fromString("12345678-90ab-cdef-1234-567890ab0002"),
                    r.get("raiz").longValue(),r.get("sementeCombate").longValue(),r.get("bioma").textValue(),r.get("capitulo").intValue(),
                    r.get("repeticao").booleanValue(),json.convertValue(r.get("carga"),new TypeReference<Map<String,String>>(){}),r.get("vagasLoot").intValue());
            var result=c.verificar(regras,f.get("quadros"));
            assertEquals(36648,result.getTicks());assertEquals(1552,result.getMoedas());assertEquals(9,result.getDiamantes());assertEquals(287,result.getAbates());
            assertTrue(result.isCapituloConcluido());assertEquals(5,result.getLoot().size());
            assertEquals(1,result.getLoot().stream().filter(l->l.getFonte().equals("chefe")).count());
            assertEquals(5,result.getLoot().stream().map(WilddrawReplayEconomiaV2Client.Loot::getId).distinct().count());
            assertEquals("arco-raiz-antiga",result.getLoot().stream().filter(l->l.getFonte().equals("chefe")).findFirst().orElseThrow().getFicha());
            var premio=result.getConclusao();assertNotNull(premio);assertEquals(6,premio.getXp());assertEquals(20,premio.getMoedas());assertEquals("amuleto-travessia",premio.getFicha());
            var prefixo=json.createArrayNode().add(f.get("quadros").get(0));
            assertThrows(EntradaInvalidaException.class,()->c.verificar(regras,prefixo));
            var invalida=new WilddrawReplayEconomiaV2Client.Regras(regras.getIdPartida(),99,102,"jardim",1,false,Map.of("arco","arco-freixo","vida","999"),480);
            assertThrows(EntradaInvalidaException.class,()->c.verificar(invalida,prefixo));
        }
    }
}
