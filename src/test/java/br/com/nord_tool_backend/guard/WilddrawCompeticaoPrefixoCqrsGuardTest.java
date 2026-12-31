package br.com.nord_tool_backend.guard;

import br.com.nord_tool_backend.service.impl.WilddrawCompeticaoV2ServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WilddrawCompeticaoPrefixoCqrsGuardTest {

    @Test
    void prefixoDaTentativaPossuiTransacaoSomenteLeitura() throws NoSuchMethodException {
        // O acesso JDBC fica no helper de tentativas, fora da detecção direta da guarda global.
        var metodo = WilddrawCompeticaoV2ServiceImpl.class.getMethod("prefixo", UUID.class);
        var transacao = metodo.getAnnotation(Transactional.class);
        assertNotNull(transacao, "GET do prefixo requer transação de leitura na implementação");
        assertTrue(transacao.readOnly(), "GET nunca pode iniciar transação de escrita");
    }
}
