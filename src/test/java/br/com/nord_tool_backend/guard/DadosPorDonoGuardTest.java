package br.com.nord_tool_backend.guard;

import br.com.nord_tool_backend.exception.NaoAutenticadoException;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.security.EscopoDono;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collections;
import java.util.Optional;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Dados por dono: a conta do perfil Básico só vê o que é seu; os outros perfis continuam vendo os dados da equipe.
 * Toda query das telas por dono usa :dono — uma query nova sem ele vazaria dados entre contas.
 */
class DadosPorDonoGuardTest {

    private static final String[] QUERIES = {"casamento.properties", "financeiro.properties", "financeiro_investimento.properties", "financeiro_projecao.properties"};

    private static UsuarioAutenticado usuario(String perfil) {
        return new UsuarioAutenticado(42L, "a@b.com", perfil, Collections.emptyMap(), 1, Instant.now());
    }

    @Test
    void contaBasicaSoVeOsPropriosDadosEOsOutrosPerfisVeemOsDaEquipe() {
        assertEquals(42L, new EscopoDono(() -> Optional.of(usuario("BASICO")), true).dono());
        assertNull(new EscopoDono(() -> Optional.of(usuario("USER")), true).dono());
        assertNull(new EscopoDono(() -> Optional.of(usuario("ADMIN")), true).dono());
    }

    @Test
    void semUsuarioLogadoRecusaEmVezDeCairNosDadosDaEquipe() {
        assertThrows(NaoAutenticadoException.class, () -> new EscopoDono(Optional::empty, true).dono());
    }

    @Test
    void migracaoBloqueiaBasicoSemCairNosDadosDaEquipe() {
        assertThrows(AcessoNegadoException.class, () -> new EscopoDono(() -> Optional.of(usuario("BASICO")), false).dono());
        assertNull(new EscopoDono(() -> Optional.of(usuario("USER")), false).dono());
    }

    @Test
    void todaQueryDasTelasPorDonoUsaODono() throws Exception {
        for (String arquivo : QUERIES) {
            Properties q = new Properties();
            try (InputStream in = getClass().getResourceAsStream("/query/" + arquivo)) {
                q.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
            assertTrue(q.size() > 10, arquivo);
            for (String chave : q.stringPropertyNames()) {
                assertTrue(q.getProperty(chave).contains(":dono"), arquivo + ": " + chave + " sem filtro de dono");
            }
        }
    }
}
