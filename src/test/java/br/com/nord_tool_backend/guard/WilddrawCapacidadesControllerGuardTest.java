package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.controller.read.WilddrawCapacidadesController;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Guarda de contrato HTTP, autorização e limites da fronteira do servidor. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawCapacidadesControllerGuardTest {
    private final AutorizacaoService auth=mock(AutorizacaoService.class);
    private final MockEnvironment env=new MockEnvironment();
    private final WilddrawCapacidadesController controller=new WilddrawCapacidadesController(auth,env);

    private void ligar(String... chaves) {
        for(String chave:chaves)env.setProperty("wilddraw."+chave,"true");
    }
    private Map<String,Boolean> consultar() {
        var resposta=controller.consultar();
        assertEquals("no-store",resposta.getHeaders().getCacheControl());
        assertEquals(200,resposta.getStatusCode().value());
        return resposta.getBody().getBody();
    }

    @Test void naoAnunciaRotasSemConfiguracao() {
        var r=consultar();
        assertEquals(13,r.size());
        assertTrue(r.values().stream().noneMatch(Boolean::booleanValue));
        verify(auth).exigir(Modulo.GAMES,Acao.LEITURA);
    }

    @Test void dependenciasSaoFechadasECompeticaoIndependente() {
        ligar("competicao-v2.habilitada","progressao-v3.habilitada","reforco.habilitada",
                "loja.habilitada","progressao-v4.habilitada","descarte.habilitada");
        var r=consultar();
        assertTrue(r.get("competicao"));
        assertFalse(r.get("campanha"));
        assertFalse(r.get("versoes"));
        assertFalse(r.get("reforco"));
        assertFalse(r.get("reliquia"));
        assertFalse(r.get("descarte"));
    }

    @Test void recuperacaoContinuaDisponivelMesmoComEmissaoSuspensa() {
        ligar("save.habilitado","economia.habilitada","progressao.habilitada",
                "progressao-v3.habilitada","loja.habilitada","oficina.habilitada",
                "mercadores.habilitada","descarte.habilitada","reforco.habilitada",
                "forja-regional.habilitada","aprimoramentos.habilitada","competicao-v2.habilitada",
                "progressao-v4.habilitada");
        var r=consultar();
        assertTrue(r.get("versoes"));
        assertFalse(r.get("emitir"));
        assertTrue(r.get("descarte"));
        assertTrue(r.get("forjaRegional"));
        assertTrue(r.get("aprimoramento"));
        assertTrue(r.get("reliquia"));
        ligar("progressao-v3.emissao-habilitada");
        assertTrue(consultar().get("emitir"));
    }

    @Test void metadadosExigemFlagEMigracaoDoSave() {
        ligar("save-metadados.habilitado");assertFalse(consultar().getOrDefault("metadados",false));
        ligar("save.habilitado");assertTrue(consultar().get("metadados"));
    }
    @Test void comercioSoAnunciaComReservaEProgressoOficial() {
        ligar("comercio.habilitado","save.habilitado","economia.habilitada","progressao.habilitada");
        assertFalse(consultar().getOrDefault("comercio",false));
        ligar("sala-reserva.habilitada");
        assertTrue(consultar().get("comercio"));
    }
    @Test void nuncaAnunciaDadosParaContaSemPermissao() {
        doThrow(new SecurityException("sem permissao")).when(auth).exigir(Modulo.GAMES,Acao.LEITURA);
        assertThrows(SecurityException.class,controller::consultar);
    }
}
