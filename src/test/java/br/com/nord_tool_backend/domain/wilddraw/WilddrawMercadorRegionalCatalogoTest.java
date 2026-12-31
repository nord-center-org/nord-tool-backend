package br.com.nord_tool_backend.domain.wilddraw;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class WilddrawMercadorRegionalCatalogoTest {
    @Test void vinteBiomasRotacoesEPrecosCongelados(){
        var produtos=WilddrawMercadorRegionalCatalogo.produtos();
        assertEquals(20,produtos.size());assertEquals(20,new HashSet<>(produtos).size());
        assertEquals(WilddrawBiomas.EM_ORDEM,produtos.stream().map(WilddrawMercadorRegionalCatalogo::bioma).collect(java.util.stream.Collectors.toList()));
        assertEquals(185,WilddrawMercadorRegionalCatalogo.preco(0));assertEquals(176,WilddrawMercadorRegionalCatalogo.preco(1));assertEquals(167,WilddrawMercadorRegionalCatalogo.preco(2));assertEquals(158,WilddrawMercadorRegionalCatalogo.preco(3));assertEquals(158,WilddrawMercadorRegionalCatalogo.preco(99));
        for(var p:produtos){int dias=0;for(int i=0;i<6;i++)if(WilddrawMercadorRegionalCatalogo.ativa(p,LocalDate.parse("2026-12-28").plusDays(i)))dias++;assertEquals(3,dias,p);}
        assertFalse(WilddrawMercadorRegionalCatalogo.ativa("arco-raiz-antiga",LocalDate.now()));assertNull(WilddrawMercadorRegionalCatalogo.bioma("arco-raiz-antiga"));
    }
    @Test void reputacaoProvemApenasDeCapitulosConcluidos(){
        var c=List.of(new WilddrawMercadorRegionalCatalogo.CapituloReputacao("jardim",true),new WilddrawMercadorRegionalCatalogo.CapituloReputacao("geada",false),new WilddrawMercadorRegionalCatalogo.CapituloReputacao("jardim",true),new WilddrawMercadorRegionalCatalogo.CapituloReputacao("jardim",true),new WilddrawMercadorRegionalCatalogo.CapituloReputacao("jardim",true));
        assertEquals(Map.of("jardim",3),WilddrawMercadorRegionalCatalogo.reputacao(c));
    }
}
