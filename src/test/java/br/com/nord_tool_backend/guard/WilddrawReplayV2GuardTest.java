package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.FalhaInternaException;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;

/** Guarda de autoridade do replay: resultados vêm do verificador oficial, não de alegações do cliente. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawReplayV2GuardTest {
    @TempDir Path pasta;
    @Test void exigeBytesFixadosERejeitaBundleAusenteOuAlterado()throws Exception{
        byte[] bytes="module.exports={};".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        var regra=regra(WilddrawReplayV2.sha256(bytes));
        var leitor=new WilddrawReplayV2(new ObjectMapper(),"node",pasta);
        assertThrows(FalhaInternaException.class,()->leitor.exigir(regra));
        Files.write(pasta.resolve("motor-test.cjs"),bytes);
        assertDoesNotThrow(()->leitor.exigir(regra));
        Files.writeString(pasta.resolve("motor-test.cjs"),"alterado");
        assertThrows(FalhaInternaException.class,()->leitor.exigir(regra));
    }
    @Test void hashPadrao(){
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                WilddrawReplayV2.sha256(new byte[0]));
    }
    @Test void aceitaIdDeCartaAcentuadoDoMotorSemAceitarComandoArbitrario()throws Exception{
        var json=new ObjectMapper();
        assertEquals(1,WilddrawReplayV2.validarQuadros(json.readTree("[[1,0,0,0,\"tit\u00e3\"]]")));
        assertThrows(br.com.nord_tool_backend.exception.EntradaInvalidaException.class,
          ()->WilddrawReplayV2.validarQuadros(json.readTree("[[1,0,0,0,\"../tit\u00e3\"]]")));
    }
    private static WilddrawCompeticaoRegra regra(String hash){
        return new WilddrawCompeticaoRegra("mensal-2026-12","selo","medio","v2","motor-test",
                "jardim",99,4,hash,100,Instant.parse("2027-01-01T03:00:00Z"));
    }
}
