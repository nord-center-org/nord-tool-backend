package br.com.nord_tool_backend.service.impl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.ByteArrayInputStream;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.NoSuchElementException;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class CatalogoIsoDiscoTest {
    @TempDir Path pasta;

    @Test
    void retomaPublicaELeComDuasSessoesSemExporUploadParcial() throws Exception {
        byte[] bloco = iso();
        String hash = sha(bloco);
        CatalogoIsoDisco inicial = new CatalogoIsoDisco(pasta, 2 * CatalogoIsoDisco.MAX_ISO, 3);
        UUID id = UUID.fromString((String) inicial.iniciar(17, "ISO teste.iso", bloco.length).get("id"));
        assertThrows(NoSuchElementException.class, () -> inicial.envio(18, id));
        assertThrows(NoSuchElementException.class, () -> inicial.baixar(id, 0));
        assertThrows(IllegalArgumentException.class, () -> inicial.publicar(17, id));
        inicial.bloco(17, id, 0, hash, new ByteArrayInputStream(bloco));
        CatalogoIsoDisco reaberto = new CatalogoIsoDisco(pasta, 2 * CatalogoIsoDisco.MAX_ISO, 3);
        assertEquals(id.toString(), reaberto.iniciar(17, "ISO teste.iso", bloco.length).get("id"));
        assertTrue(reaberto.listar().isEmpty());
        assertEquals(Boolean.TRUE, reaberto.publicar(17, id).get("publicado"));
        assertArrayEquals(bloco, reaberto.baixar(id, 0));
        assertEquals(1, reaberto.listar().size());
        assertThrows(IllegalArgumentException.class, () -> reaberto.cancelar(17, id));
    }

    @Test
    void aplicaCotaNomeCabecalhoEHash() throws Exception {
        CatalogoIsoDisco disco = new CatalogoIsoDisco(pasta, 65536, 1);
        assertThrows(IllegalArgumentException.class, () -> disco.iniciar(17, "../x.iso", 65536));
        UUID id = UUID.fromString((String) disco.iniciar(17, "teste.iso", 65536).get("id"));
        assertThrows(IllegalArgumentException.class, () -> disco.iniciar(18, "outro.iso", 65536));
        byte[] nulo = new byte[65536];
        assertThrows(IllegalArgumentException.class, () -> disco.bloco(17, id, 0, sha(nulo), new ByteArrayInputStream(nulo)));
        assertThrows(IllegalArgumentException.class, () -> disco.bloco(17, id, 0, "0".repeat(64), new ByteArrayInputStream(iso())));
        disco.cancelar(17, id);
        assertDoesNotThrow(() -> disco.iniciar(18, "outro.iso", 65536));
    }

    @Test
    void recusaIndiceForaDaIsoSemLerOFluxo() throws Exception {
        // A disponibilidade de disco depende do ambiente; aqui se testa o calculo
        // de indice com um disco pequeno sem criar grandes artefatos de teste.
        CatalogoIsoDisco disco = new CatalogoIsoDisco(pasta, CatalogoIsoDisco.MAX_ISO, 2);
        UUID id = UUID.fromString((String) disco.iniciar(17, "teste.iso", 65536).get("id"));
        assertTimeout(Duration.ofSeconds(2), () -> assertThrows(IllegalArgumentException.class,
                () -> disco.bloco(17, id, 2303, "1".repeat(64), new ByteArrayInputStream(new byte[0]))));
    }

    private static byte[] iso() {
        byte[] b = new byte[65536];
        byte[] marca = {1, 67, 68, 48, 48, 49, 1};
        System.arraycopy(marca, 0, b, 32768, marca.length);
        return b;
    }

    private static String sha(byte[] bytes) throws Exception {
        StringBuilder r = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(bytes)) r.append(String.format("%02x", b & 255));
        return r.toString();
    }
}
