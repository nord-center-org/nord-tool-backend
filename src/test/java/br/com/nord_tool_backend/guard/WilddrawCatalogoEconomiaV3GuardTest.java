package br.com.nord_tool_backend.service.impl;

import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.List;

/** Guarda da fronteira de catálogo oficial: rejeita bytes não pinados e fichas ou encaixes inválidos. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawCatalogoEconomiaV3GuardTest {
    @Test void catalogoPinadoUsaPrecosEEncaixesReais(){
        var c=new WilddrawCatalogoEconomiaV3(new ObjectMapper(),"scripts/wilddraw-catalogo-economia-v3.json");
        assertEquals(70,c.tamanho());
        assertEquals(20,c.receitas().size());assertEquals(20,c.receitas().stream().map(WilddrawCatalogoEconomiaV3.Receita::getBioma).distinct().count());
        var receita=c.receita("regional-v1:jardim").orElseThrow();assertEquals("forjado-jardim",receita.getFicha());assertEquals(java.util.Map.of("fragmento:jardim",2,"sucata-comum",1),receita.getMateriais());assertTrue(c.receita("regional-v1:fantasma").isEmpty());
        var base=c.ficha("arco-freixo").orElseThrow();assertEquals(List.of(80,140,230,360,540),base.getReforcoMoedas());
        assertEquals(List.of(3,4,5,6,7),base.getReforcoDiamantes());assertEquals(List.of(0,0,1,1,1,1),base.getEncaixes());
        assertEquals(100,base.getEncantoMoedas());assertTrue(base.getEncantos().contains("predador"));assertFalse(base.getEncantos().contains("bastiao"));
        assertEquals(List.of(100,175,288,450,675),c.ficha("manto-espinheiro").orElseThrow().getReforcoMoedas());
        assertTrue(c.ficha("forjado-jardim").orElseThrow().getSlots().contains("amuleto"));assertTrue(c.ficha("inexistente").isEmpty());
    }
    @Test void recusaCatalogoComBytesDivergentes(@org.junit.jupiter.api.io.TempDir java.nio.file.Path pasta)
            throws java.io.IOException {
        var alterado=pasta.resolve("catalogo-v3.json");
        java.nio.file.Files.writeString(alterado,"{\"versao\":\"local\"}");
        assertThrows(br.com.nord_tool_backend.exception.FalhaInternaException.class,
                () -> new WilddrawCatalogoEconomiaV3(new ObjectMapper(),alterado.toString()));
    }
}
