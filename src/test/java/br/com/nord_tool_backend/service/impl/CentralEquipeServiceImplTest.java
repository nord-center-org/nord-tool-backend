package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.CentralIntegranteDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.NaoAutenticadoException;
import br.com.nord_tool_backend.repository.CentralEquipeRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CentralEquipeServiceImplTest {
    private final CentralEquipeRepository repository = mock(CentralEquipeRepository.class);
    private final AutorizacaoService autorizacao = mock(AutorizacaoService.class);
    private final CentralEquipeServiceImpl service = new CentralEquipeServiceImpl(repository, autorizacao);

    @Test
    void retornaFichasAposExigirLeitura() {
        List<CentralIntegranteDto> fichas = List.of(CentralIntegranteDto.builder().slug("rodolfo").build());
        when(repository.listarAtivos()).thenReturn(fichas);

        assertEquals(fichas, service.listarIntegrantes());

        InOrder fluxo = inOrder(autorizacao, repository);
        fluxo.verify(autorizacao).exigir(Modulo.CENTRAL_EQUIPE, Acao.LEITURA);
        fluxo.verify(repository).listarAtivos();
    }

    @Test
    void naoConsultaBancoSemPermissao() {
        when(autorizacao.exigir(Modulo.CENTRAL_EQUIPE, Acao.LEITURA))
                .thenThrow(new AcessoNegadoException("Acesso negado"));

        assertThrows(AcessoNegadoException.class, service::listarIntegrantes);
        verifyNoInteractions(repository);
    }

    @Test
    void retornaApenasModoSimuladoMesmoSemIntegrantes() {
        assertEquals("SIMULADO", service.modo().getModo());

        verify(autorizacao).exigir(Modulo.CENTRAL_EQUIPE, Acao.LEITURA);
        verifyNoInteractions(repository);
    }

    @Test
    void naoExibeModoQuandoNaoAutenticado() {
        when(autorizacao.exigir(Modulo.CENTRAL_EQUIPE, Acao.LEITURA))
                .thenThrow(new NaoAutenticadoException("Sessão inválida"));

        assertThrows(NaoAutenticadoException.class, service::modo);
        verifyNoInteractions(repository);
    }
}
