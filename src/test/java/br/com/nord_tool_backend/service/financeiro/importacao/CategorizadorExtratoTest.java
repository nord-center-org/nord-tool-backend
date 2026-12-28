package br.com.nord_tool_backend.service.financeiro.importacao;

import br.com.nord_tool_backend.domain.FinanceiroCategoria;
import br.com.nord_tool_backend.domain.FinanceiroRegraCategoria;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Descrições fictícias. */
class CategorizadorExtratoTest {

    private static FinanceiroCategoria cat(long id, String nome, String tipo) {
        FinanceiroCategoria c = new FinanceiroCategoria();
        c.setId(id);
        c.setNmCategoria(nome);
        c.setCdTipo(tipo);
        c.setInAtivo(true);
        return c;
    }

    private static final List<FinanceiroCategoria> CATEGORIAS = List.of(cat(1, "Salário", "ENTRADA"), cat(2, "Moradia", "SAIDA"),
            cat(3, "Assinaturas", "SAIDA"), cat(4, "Contas da casa", "SAIDA"), cat(5, "Lazer", "SAIDA"));

    private static MovimentoExtrato m(String d, String v) {
        return new MovimentoExtrato(LocalDate.of(2026, 11, 5), d, new BigDecimal(v));
    }

    @Test
    void palavrasComunsVaoParaAsCategoriasQueAPessoaTem() {
        assertEquals(Optional.of(1L), CategorizadorExtrato.categoria(m("CRED SALARIO EMPRESA FICTICIA", "5000"), CATEGORIAS, List.of()));
        assertEquals(Optional.of(3L), CategorizadorExtrato.categoria(m("NETFLIX.COM 11/2026", "-39.90"), CATEGORIAS, List.of()));
        assertEquals(Optional.of(4L), CategorizadorExtrato.categoria(m("DEB AUT ENERGIA ELETRICA", "-180"), CATEGORIAS, List.of()));
        // sem categoria "Mercado" cadastrada: fica para classificar
        assertEquals(Optional.empty(), CategorizadorExtrato.categoria(m("SUPERMERCADO EXEMPLO", "-80"), CATEGORIAS, List.of()));
        // tipo diferente não casa: entrada com "aluguel" não vira Moradia
        assertEquals(Optional.empty(), CategorizadorExtrato.categoria(m("ALUGUEL RECEBIDO", "1200"), CATEGORIAS, List.of()));
    }

    @Test
    void regraDaPessoaVemAntesDaPalavraComumEAMaisLongaGanha() {
        FinanceiroRegraCategoria geral = new FinanceiroRegraCategoria();
        geral.setDsPadrao("pix enviado");
        geral.setCdTipo("SAIDA");
        geral.setIdCategoria(4L);
        FinanceiroRegraCategoria especifica = new FinanceiroRegraCategoria();
        especifica.setDsPadrao("pix enviado clube teste");
        especifica.setCdTipo("SAIDA");
        especifica.setIdCategoria(5L);
        List<FinanceiroRegraCategoria> regras = List.of(especifica, geral);
        assertEquals(Optional.of(5L), CategorizadorExtrato.categoria(m("PIX ENVIADO 03/12 CLUBE TESTE", "-50"), CATEGORIAS, regras));
        assertEquals(Optional.of(4L), CategorizadorExtrato.categoria(m("PIX ENVIADO 04/12 OUTRA PESSOA", "-50"), CATEGORIAS, regras));
    }

    @Test
    void padraoTiraNumerosAcentoEPontuacao() {
        assertEquals("pix enviado joao", CategorizadorExtrato.padrao("PIX ENVIADO 27/11 JOÃO - 123"));
        assertEquals("", CategorizadorExtrato.padrao("12/11 123"));
    }
}
