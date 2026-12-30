package br.com.nord_tool_backend.domain.wilddraw;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WilddrawDescarteOficialCatalogoTest {
    @Test void catalogoFechadoEReciclagemSemArbitragem(){
        assertEquals(27,WilddrawDescarteOficialCatalogo.fichas().size());
        assertEquals(36,WilddrawDescarteOficialCatalogo.credito("arco-freixo"));
        assertEquals("sucata-comum",WilddrawDescarteOficialCatalogo.material("arco-freixo"));
        for(String f:WilddrawMercadorRegionalCatalogo.produtos()){
            assertTrue(WilddrawDescarteOficialCatalogo.elegivel(f));
            assertTrue(WilddrawDescarteOficialCatalogo.credito(f)<WilddrawMercadorRegionalCatalogo.preco(3));
            assertEquals("fragmento:"+WilddrawMercadorRegionalCatalogo.bioma(f),WilddrawDescarteOficialCatalogo.material(f));
        }
        for(String f:new String[]{"arco-raiz-antiga","gibao-eclipse","amuleto-travessia","inexistente"}){
            assertFalse(WilddrawDescarteOficialCatalogo.elegivel(f));assertEquals(0,WilddrawDescarteOficialCatalogo.credito(f));assertNull(WilddrawDescarteOficialCatalogo.material(f));
        }
    }
}
