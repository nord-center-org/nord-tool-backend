package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.FinanceiroPerfilInvestidor;
import br.com.nord_tool_backend.dto.FinanceiroPerfilInvestidorDto;
import br.com.nord_tool_backend.dto.FinanceiroPerguntaPerfilDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.form.FinanceiroPerfilInvestidorForm;
import br.com.nord_tool_backend.repository.FinanceiroPerfilInvestidorRepository;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.financeiro.perfil.QuestionarioPerfil;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** SPEC-39 E10. Respostas fictícias. */
class FinanceiroPerfilInvestidorServiceImplTest {

    /** Todas as perguntas pontuadas com a opção de índice {@code i} (0 a 3). */
    private static Map<String, String> respostas(int i) {
        Map<String, String> r = new HashMap<>();
        for (FinanceiroPerguntaPerfilDto p : QuestionarioPerfil.perguntas()) {
            r.put(p.cdPergunta(), p.opcoes().get(Math.min(i, p.opcoes().size() - 1)).cdOpcao());
        }
        return r;
    }

    @Test
    void pontosDaoOsTresPerfisComAvisoEClasses() {
        FinanceiroPerfilInvestidorDto conservador = QuestionarioPerfil.calcular(respostas(0));
        assertEquals("CONSERVADOR", conservador.getCdPerfil());
        assertEquals(0, conservador.getNrPontos());
        assertEquals(List.of("Tesouro Selic", "CDB com liquidez diária", "LCI e LCA"), conservador.getClasses());
        assertTrue(conservador.getDsAviso().contains("Não é recomendação de investimento"));

        FinanceiroPerfilInvestidorDto moderado = QuestionarioPerfil.calcular(respostas(2));
        assertEquals("MODERADO", moderado.getCdPerfil());
        assertEquals(16, moderado.getNrPontos());

        FinanceiroPerfilInvestidorDto arrojado = QuestionarioPerfil.calcular(respostas(3));
        assertEquals("ARROJADO", arrojado.getCdPerfil());
        assertEquals(24, arrojado.getNrPontos());
        assertTrue(arrojado.getClasses().contains("Ações"));
        assertEquals("VENCIMENTO", arrojado.getCdLiquidez());
        assertFalse(arrojado.isInDividendos());
    }

    @Test
    void prazoCurtoEReservaPequenaLimitamOPerfil() {
        Map<String, String> curto = respostas(3);
        curto.put("PRAZO", "ATE_1");
        FinanceiroPerfilInvestidorDto a = QuestionarioPerfil.calcular(curto);
        assertEquals("CONSERVADOR", a.getCdPerfil());
        assertTrue(a.getDsExplicacao().contains("menos de 1 ano"));

        Map<String, String> semReserva = respostas(3);
        semReserva.put("RESERVA", "MENOS_3");
        FinanceiroPerfilInvestidorDto b = QuestionarioPerfil.calcular(semReserva);
        assertEquals("MODERADO", b.getCdPerfil());
        assertTrue(b.getDsExplicacao().contains("reserva de emergência"));
    }

    @Test
    void recusaRespostaFaltandoOuOpcaoInexistente() {
        Map<String, String> falta = respostas(1);
        falta.remove("PERDA");
        assertThrows(EntradaInvalidaException.class, () -> QuestionarioPerfil.calcular(falta));
        Map<String, String> errada = respostas(1);
        errada.put("OBJETIVO", "QUALQUER");
        assertThrows(EntradaInvalidaException.class, () -> QuestionarioPerfil.calcular(errada));
        assertThrows(EntradaInvalidaException.class, () -> QuestionarioPerfil.calcular(null));
    }

    @Test
    void responderGravaOsCodigosEDevolveAData() {
        FinanceiroPerfilInvestidorRepository repo = mock(FinanceiroPerfilInvestidorRepository.class);
        FinanceiroPerfilInvestidor gravado = new FinanceiroPerfilInvestidor();
        gravado.setDhResposta(LocalDateTime.of(2026, 12, 28, 9, 30));
        when(repo.obter()).thenReturn(Optional.of(gravado));
        FinanceiroPerfilInvestidorForm form = new FinanceiroPerfilInvestidorForm();
        form.setRespostas(respostas(2));

        FinanceiroPerfilInvestidorDto d = new FinanceiroPerfilInvestidorServiceImpl(repo, mock(AutorizacaoService.class)).responder(form, 7L);

        ArgumentCaptor<FinanceiroPerfilInvestidor> p = ArgumentCaptor.forClass(FinanceiroPerfilInvestidor.class);
        verify(repo).gravar(p.capture(), eq(7L));
        assertEquals("MODERADO", p.getValue().getCdPerfil());
        assertEquals(respostas(2), FinanceiroPerfilInvestidorServiceImpl.respostas(p.getValue().getDsRespostas()));
        assertEquals("28/12/2026 09:30", d.getDhResposta());
    }

    @Test
    void obterRecalculaAPartirDasRespostasGravadas() {
        FinanceiroPerfilInvestidorRepository repo = mock(FinanceiroPerfilInvestidorRepository.class);
        FinanceiroPerfilInvestidorServiceImpl s = new FinanceiroPerfilInvestidorServiceImpl(repo, mock(AutorizacaoService.class));
        when(repo.obter()).thenReturn(Optional.empty());
        assertTrue(s.obter().isEmpty());

        FinanceiroPerfilInvestidor g = new FinanceiroPerfilInvestidor();
        FinanceiroPerfilInvestidorForm form = new FinanceiroPerfilInvestidorForm();
        form.setRespostas(respostas(3));
        when(repo.obter()).thenReturn(Optional.empty());
        s.responder(form, 1L);
        ArgumentCaptor<FinanceiroPerfilInvestidor> p = ArgumentCaptor.forClass(FinanceiroPerfilInvestidor.class);
        verify(repo).gravar(p.capture(), eq(1L));
        g.setDsRespostas(p.getValue().getDsRespostas());
        when(repo.obter()).thenReturn(Optional.of(g));
        assertEquals("ARROJADO", s.obter().orElseThrow().getCdPerfil());
        assertEquals(10, s.questionario().size());
    }
}
