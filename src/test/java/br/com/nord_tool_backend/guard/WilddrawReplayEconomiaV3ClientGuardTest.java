package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Guarda de autoridade do replay: resultados vêm do verificador oficial, não de alegações do cliente. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawReplayEconomiaV3ClientGuardTest {
    private final ObjectMapper json=new ObjectMapper();
    @Test void terminalComReforcosUsaBundleV3ERejeitaPrefisso()throws Exception{
        var cat=new WilddrawCatalogoEconomiaV3(json,"scripts/wilddraw-catalogo-economia-v3.json");
        var c=new WilddrawReplayEconomiaV3Client(json,"node","scripts/wilddraw-campanha-economia-v3-replay.cjs",cat);
        try(var in=getClass().getResourceAsStream("/wilddraw-economia-v3-replay.json")){
            assertNotNull(in);var f=json.readTree(in);var r=f.get("regras");var esperado=f.get("resultado");
            Map<String,WilddrawReforcoOficialDados.Peca> carga=new HashMap<>();
            r.get("carga").properties().iterator().forEachRemaining(e->{var p=e.getValue();List<String> gemas=new ArrayList<>();p.get("gemas").forEach(g->gemas.add(g.isNull()?null:g.textValue()));
                carga.put(e.getKey(),new WilddrawReforcoOficialDados.Peca(p.get("ficha").textValue(),p.get("nivel").intValue(),null,gemas));});
            var regra=new WilddrawReplayEconomiaV3Client.Regras(UUID.fromString("12345678-90ab-cdef-1234-567890ab0002"),r.get("raiz").longValue(),r.get("sementeCombate").longValue(),r.get("bioma").textValue(),r.get("capitulo").intValue(),r.get("repeticao").booleanValue(),carga,r.get("vagasLoot").intValue());
            assertEquals(5,carga.get("arco").getNivel());assertEquals(3,carga.get("torso").getNivel());
            var resultado=c.verificar(regra,f.get("quadros"));
            assertEquals(esperado.get("ticks").intValue(),resultado.getTicks());assertEquals(esperado.get("moedas").intValue(),resultado.getMoedas());assertEquals(esperado.get("diamantes").intValue(),resultado.getDiamantes());assertEquals(esperado.get("abates").intValue(),resultado.getAbates());assertEquals(esperado.get("capituloConcluido").booleanValue(),resultado.isCapituloConcluido());assertEquals(esperado.get("loot").size(),resultado.getLoot().size());
            var prefixo=json.createArrayNode().add(f.get("quadros").get(0));assertThrows(EntradaInvalidaException.class,()->c.verificar(regra,prefixo));
            var adulterada=new HashMap<>(carga);adulterada.put("arco",new WilddrawReforcoOficialDados.Peca("arco-freixo",6,null,List.of()));
            var errada=new WilddrawReplayEconomiaV3Client.Regras(regra.getIdPartida(),regra.getRaiz(),regra.getSementeCombate(),regra.getBioma(),regra.getCapitulo(),regra.isRepeticao(),adulterada,regra.getVagasLoot());assertThrows(EntradaInvalidaException.class,()->c.verificar(errada,prefixo));
        }
    }
}
