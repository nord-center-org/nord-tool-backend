package br.com.nord_tool_backend.service.impl;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

/** Guarda de autoridade do replay: resultados vêm do verificador oficial, não de alegações do cliente. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawReplayEconomiaClientGuardTest {
    private final ObjectMapper json=new ObjectMapper();
    private final WilddrawReplayEconomiaClient client=new WilddrawReplayEconomiaClient(json,"node","scripts/wilddraw-campanha-economia-replay.cjs");
    @Test void formatoLimitadoERecusaSaldoOuAcaoForjada()throws Exception{
        for(String q:new String[]{"[]","[[60001,0,0,0,null,false]]","[[2,0,0,0,\"carta\",false]]","[[1,0,0,4,null,false]]","[[1,0,0,0,null,false,999]]"})
            assertThrows(EntradaInvalidaException.class,()->WilddrawReplayEconomiaClient.validarQuadros(json.readTree(q)));
        assertEquals(60,WilddrawReplayEconomiaClient.validarQuadros(json.readTree("[[60,0,0,0,null,false]]")));
        assertEquals(1,WilddrawReplayEconomiaClient.validarQuadros(json.readTree("[[1,0,0,0,\"raçafam\",false]]")));
    }
    @Test @EnabledIfEnvironmentVariable(named="WILDDRAW_ISOLATED_QA",matches="true")
    void bundleRealDerivaReceitaDeReplayTerminal()throws Exception{
        try(var in=getClass().getResourceAsStream("/wilddraw-economia-replay-inicial.json")){
            assertNotNull(in);var q=json.readTree(in).get("quadros");
            var regras=new WilddrawReplayEconomiaClient.Regras(UUID.fromString("12345678-90ab-cdef-1234-567890abcdef"),99,102);
            var r=client.verificar(regras,q);assertEquals(27525,r.getTicks());assertEquals(742,r.getMoedas());
            assertEquals(4,r.getDiamantes());assertEquals(192,r.getAbates());assertFalse(r.isCapituloConcluido());
            assertThrows(EntradaInvalidaException.class,()->client.verificar(regras,json.readTree("[[1,0,0,0,null,false]]")));
        }
    }
}
