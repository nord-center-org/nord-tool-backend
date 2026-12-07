package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.repository.BlocoVersaoRepository;
import br.com.nord_tool_backend.repository.BlocoVersaoRepository.UltimaVersao;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Collections;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BlocoVersaoGuardaServiceImplTest {

    private static final String DOC = "ARQUIVO_BLOCO";
    private static final String LONGO = "<p>VIS-GEM-05 a 08, VIS-CLA-09 a 17 e VIS-GPT-01 a 28, com o texto completo</p>";
    private static final String CURTO = "<p>VIS-GEM-05</p>";

    private BlocoVersaoRepository repository;
    private BlocoVersaoGuardaServiceImpl guarda;
    private final UsuarioAutenticado eu = new UsuarioAutenticado(7L, "eu@obra.com", "USUARIO", Collections.emptyMap(), 0, Instant.now());

    @BeforeEach
    void setUp() {
        repository = mock(BlocoVersaoRepository.class);
        guarda = new BlocoVersaoGuardaServiceImpl(repository);
    }

    private void ultima(Long autor, boolean recente, int versao) {
        when(repository.ultima(DOC, 5L, BlocoVersaoGuardaServiceImpl.MINUTOS_ENTRE_VERSOES)).thenReturn(Optional.of(new UltimaVersao(autor, recente, versao)));
    }

    @Test
    void primeiraVezGuardaOQueEstavaSalvo() {
        when(repository.ultima(DOC, 5L, BlocoVersaoGuardaServiceImpl.MINUTOS_ENTRE_VERSOES)).thenReturn(Optional.empty());
        guarda.antesDeSalvar(DOC, 5L, 3, CURTO, CURTO + "<p>mais</p>", eu, 40);
        verify(repository).inserir(DOC, 5L, 3, CURTO, 7L);
        verify(repository).podar(DOC, 5L, 40);
    }

    @Test
    void textoQueEncolheSempreFicaGuardado() {
        ultima(7L, true, 2);
        guarda.antesDeSalvar(DOC, 5L, 3, LONGO, CURTO, eu, 40);
        verify(repository).inserir(DOC, 5L, 3, LONGO, 7L);
    }

    @Test
    void outraPessoaSalvandoPorCimaGuarda() {
        ultima(3L, true, 2);
        guarda.antesDeSalvar(DOC, 5L, 3, CURTO, CURTO + "x", eu, 40);
        verify(repository).inserir(DOC, 5L, 3, CURTO, 7L);
    }

    @Test
    void mesmoAutorDigitandoGuardaNoMaximoUmaACadaIntervalo() {
        ultima(7L, true, 2);
        guarda.antesDeSalvar(DOC, 5L, 3, CURTO, CURTO + "x", eu, 40);
        verify(repository, never()).inserir(anyString(), any(), anyInt(), anyString(), any());
        ultima(7L, false, 2);
        guarda.antesDeSalvar(DOC, 5L, 3, CURTO, CURTO + "x", eu, 40);
        verify(repository).inserir(DOC, 5L, 3, CURTO, 7L);
    }

    @Test
    void naoGuardaVazioIgualOuJaGuardado() {
        guarda.antesDeSalvar(DOC, 5L, 3, null, CURTO, eu, 40);
        guarda.antesDeSalvar(DOC, 5L, 3, "", CURTO, eu, 40);
        guarda.antesDeSalvar(DOC, 5L, 3, CURTO, null, eu, 40);
        guarda.antesDeSalvar(DOC, 5L, 3, CURTO, CURTO, eu, 40);
        ultima(3L, false, 3);
        guarda.antesDeSalvar(DOC, 5L, 3, LONGO, CURTO, eu, 40);
        guarda.guardar(DOC, 5L, 3, "", eu, 40);
        guarda.guardar(DOC, 5L, 3, null, eu, 40);
        verify(repository, never()).inserir(anyString(), any(), anyInt(), anyString(), any());
    }

    @Test
    void apagarLevaAsVersoesDoArquivo() {
        guarda.apagar(DOC, 5L);
        verify(repository).apagarDoRecurso(DOC, 5L);
    }
}
