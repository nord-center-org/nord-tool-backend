package br.com.nord_tool_backend.service.impl;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class WilddrawCatalogoEconomiaV2Test {
    @Test void fichasFixadasAosSlotsOriginais(){
        var c=new WilddrawCatalogoEconomiaV2(new ObjectMapper(),"scripts/wilddraw-catalogo-economia-v2.json");
        assertEquals(50,c.tamanho());
        assertTrue(c.encaixa("arco-raiz-antiga","arco"));assertTrue(c.encaixa("arco-raiz-antiga","armaReserva"));
        assertFalse(c.encaixa("arco-raiz-antiga","torso"));assertTrue(c.encaixa("manto-espinheiro","manto"));
        assertTrue(c.encaixa("anel-merito","anel1"));assertTrue(c.encaixa("anel-merito","anel2"));
        assertTrue(c.encaixa("amuleto-travessia","amuleto"));assertFalse(c.conhecida("item-inventado"));
        assertFalse(c.encaixa("arco-freixo","familiar"));
    }
}
