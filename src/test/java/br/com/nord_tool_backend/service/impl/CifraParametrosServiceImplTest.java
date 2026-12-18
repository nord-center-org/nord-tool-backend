package br.com.nord_tool_backend.service.impl;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CifraParametrosServiceImplTest {

    private final CifraParametrosServiceImpl cifra = new CifraParametrosServiceImpl("chaves-jwt", "segredo");

    @Test
    void voltaOMesmoTextoENaoGuardaEmClaro() {
        String c = cifra.cifrar("link?token=abc");
        assertFalse(c.contains("abc"));
        assertNotEquals(c, cifra.cifrar("link?token=abc"));
        assertEquals("link?token=abc", cifra.decifrar(c));
    }

    @Test
    void outraChaveOuConteudoAdulteradoNaoAbre() {
        String c = cifra.cifrar("texto");
        assertNull(new CifraParametrosServiceImpl("outra", "chave").decifrar(c));
        byte[] b = Base64.getDecoder().decode(c);
        b[b.length - 1] ^= 1;
        assertNull(cifra.decifrar(Base64.getEncoder().encodeToString(b)));
        assertNull(cifra.decifrar("curto"));
        assertNull(cifra.decifrar(Base64.getEncoder().encodeToString("x".getBytes(StandardCharsets.UTF_8))));
        assertNull(cifra.decifrar("@@@"));
    }

    @Test
    void nuloFicaNuloESemChaveAindaFunciona() {
        assertNull(cifra.cifrar(null));
        assertNull(cifra.decifrar(null));
        CifraParametrosServiceImpl local = new CifraParametrosServiceImpl(null, null);
        assertEquals("ok", local.decifrar(local.cifrar("ok")));
    }
}
