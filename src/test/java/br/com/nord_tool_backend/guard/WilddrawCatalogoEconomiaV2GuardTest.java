package br.com.nord_tool_backend.service.impl;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
/** Guarda da fronteira de catálogo oficial: rejeita bytes não pinados e fichas ou encaixes inválidos. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawCatalogoEconomiaV2GuardTest {
    @Test void fichasFixadasAosSlotsOriginais(){
        var c=new WilddrawCatalogoEconomiaV2(new ObjectMapper(),"scripts/wilddraw-catalogo-economia-v2.json");
        assertEquals(50,c.tamanho());
        assertTrue(c.encaixa("arco-raiz-antiga","arco"));assertTrue(c.encaixa("arco-raiz-antiga","armaReserva"));
        assertFalse(c.encaixa("arco-raiz-antiga","torso"));assertTrue(c.encaixa("manto-espinheiro","manto"));
        assertTrue(c.encaixa("anel-merito","anel1"));assertTrue(c.encaixa("anel-merito","anel2"));
        assertTrue(c.encaixa("amuleto-travessia","amuleto"));assertFalse(c.conhecida("item-inventado"));
        assertFalse(c.encaixa("arco-freixo","familiar"));
    }
    @Test void recusaCatalogoComBytesDivergentes(@org.junit.jupiter.api.io.TempDir java.nio.file.Path pasta)
            throws java.io.IOException {
        var alterado=pasta.resolve("catalogo-v2.json");
        java.nio.file.Files.writeString(alterado,"{\"versao\":\"local\"}");
        assertThrows(br.com.nord_tool_backend.exception.FalhaInternaException.class,
                () -> new WilddrawCatalogoEconomiaV2(new ObjectMapper(),alterado.toString()));
    }
}
