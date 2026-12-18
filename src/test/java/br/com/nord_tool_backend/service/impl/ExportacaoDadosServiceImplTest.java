package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.ExportacaoPreparadaDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.FalhaInternaException;
import br.com.nord_tool_backend.exception.LimiteRequisicoesException;
import br.com.nord_tool_backend.repository.ExportacaoDadosRepository;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ExportacaoDadosServiceImplTest {

    private static final Clock RELOGIO = Clock.fixed(Instant.parse("2026-12-18T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
    private ExportacaoDadosRepository repository;
    private ExportacaoDadosServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(ExportacaoDadosRepository.class);
        AutorizacaoService autorizacao = mock(AutorizacaoService.class);
        when(autorizacao.exigirAutenticado()).thenReturn(new UsuarioAutenticado(7L, "a@b.com", "BASICO", Map.of(), 0, Instant.now()));
        service = new ExportacaoDadosServiceImpl(repository, autorizacao, JsonMapper.builder().build(), RELOGIO);
        when(repository.ultimaConclusao(7L)).thenReturn(Optional.empty());
    }

    @SuppressWarnings("unchecked")
    private void linhas(String chave, Map<String, Object>... linhas) {
        doAnswer(inv -> {
            Consumer<Map<String, Object>> c = inv.getArgument(2);
            for (Map<String, Object> l : linhas) c.accept(l);
            return null;
        }).when(repository).percorrer(eq(chave), eq(7L), any());
    }

    private static Map<String, String> abrir(byte[] zip) throws IOException {
        Map<String, String> m = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip), StandardCharsets.UTF_8)) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) m.put(e.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
        return m;
    }

    @Test
    void modulosListaOsQuePodemSerBaixadosSozinhos() {
        assertEquals(List.of("conta", "financeiro", "caixinha", "casamento", "treino", "estudos", "atendimento", "lugia", "musica", "acessos", "notificacoes", "compartilhamentos", "obras",
                "marketing", "equipe", "games"), service.modulos());
    }

    @Test
    void completaEscreveUmJsonPorItemComOsDadosDoUsuarioEContaParaOLimite() throws IOException {
        Map<String, Object> u = new LinkedHashMap<>();
        u.put("nome", "Ana");
        u.put("celular", null);
        linhas("EXP.CONTA.USUARIO", u);
        linhas("EXP.CONTA.ACEITES", Map.of("documento", "PRIVACIDADE", "versao", 1), Map.of("documento", "TERMOS_USO", "versao", 2));
        ExportacaoPreparadaDto p = service.preparar(null);
        assertTrue(p.completa());
        assertEquals("nordtool-meus-dados-2026-12-18.zip", p.nomeArquivo());
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        service.escrever(p, saida);

        Map<String, String> zip = abrir(saida.toByteArray());
        assertEquals(List.of("leia-me.txt", "conta/usuario.json", "conta/aceites.json", "conta/avatar.json",
                "conta/menu_favorito.json", "conta/notificacao_preferencia.json"), List.copyOf(zip.keySet()).subList(0, 6));
        assertTrue(zip.containsKey("financeiro/lancamentos.json") && zip.containsKey("casamento/convidados.json"));
        assertEquals("[{\"nome\":\"Ana\",\"celular\":null}]", zip.get("conta/usuario.json"));
        assertTrue(zip.get("conta/aceites.json").contains("TERMOS_USO"));
        assertEquals("[]", zip.get("conta/avatar.json"));
        assertTrue(zip.get("leia-me.txt").contains("todos os módulos"));
        verify(repository).registrarConclusao(7L, LocalDateTime.now(RELOGIO));
    }

    @Test
    void porModuloEscreveSoOModuloENaoContaParaOLimite() throws IOException {
        when(repository.ultimaConclusao(7L)).thenReturn(Optional.of(LocalDateTime.now(RELOGIO).minusHours(1)));
        ExportacaoPreparadaDto p = service.preparar(" Conta ");
        assertEquals("CONTA", p.modulo());
        assertEquals("nordtool-meus-dados-conta-2026-12-18.zip", p.nomeArquivo());
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        service.escrever(p, saida);
        Map<String, String> zip = abrir(saida.toByteArray());
        assertTrue(zip.containsKey("conta/usuario.json"));
        assertFalse(zip.containsKey("financeiro/lancamentos.json"));
        assertTrue(zip.get("leia-me.txt").contains("só o módulo conta"));
        verify(repository, never()).registrarConclusao(any(), any());
        verify(repository, never()).ultimaConclusao(any());
    }

    @Test
    void arquivosDoModuloEntramNaPastaArquivosComConteudoENomeSeguro() throws IOException {
        when(repository.listarArquivos("EXA.CAIXINHA.COMPROVANTES", 7L))
                .thenReturn(List.of(new ExportacaoDadosRepository.Arquivo("31", "../nota fiscal.pdf")));
        when(repository.listarArquivos("EXA.MUSICA.GRAVACOES", 7L))
                .thenReturn(List.of(new ExportacaoDadosRepository.Arquivo("g-1", "ensaio.webm")));
        doAnswer(inv -> {
            ((java.io.OutputStream) inv.getArgument(3)).write("PDF".getBytes(StandardCharsets.UTF_8));
            return null;
        }).when(repository).copiarConteudo(eq("EXC.ARQUIVO"), eq(7L), eq("31"), any());
        doAnswer(inv -> {
            java.io.OutputStream o = inv.getArgument(3);
            o.write("PARTE1".getBytes(StandardCharsets.UTF_8));
            o.write("PARTE2".getBytes(StandardCharsets.UTF_8));
            return null;
        }).when(repository).copiarConteudo(eq("EXC.MUSICA.GRAVACOES"), eq(7L), eq("g-1"), any());
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        service.escrever(service.preparar(null), saida);
        Map<String, String> zip = abrir(saida.toByteArray());
        assertEquals("PDF", zip.get("caixinha/arquivos/comprovantes/31-_nota_fiscal.pdf"));
        assertEquals("PARTE1PARTE2", zip.get("musica/arquivos/gravacoes/g-1-ensaio.webm"));
    }

    @Test
    void porModuloSoTrazOsArquivosDoModulo() throws IOException {
        service.escrever(service.preparar("estudos"), new ByteArrayOutputStream());
        verify(repository).listarArquivos("EXA.ESTUDOS.PDFS", 7L);
        verify(repository, never()).listarArquivos(eq("EXA.CAIXINHA.COMPROVANTES"), any());
    }

    @Test
    void nomeSeguroTiraCaminhoECortaNomeLongo() {
        assertEquals("5-arquivo", ExportacaoDadosServiceImpl.nomeSeguro(new ExportacaoDadosRepository.Arquivo("5", null)));
        assertEquals("5-arquivo", ExportacaoDadosServiceImpl.nomeSeguro(new ExportacaoDadosRepository.Arquivo("5", "...")));
        assertEquals("a_b-x_y.png", ExportacaoDadosServiceImpl.nomeSeguro(new ExportacaoDadosRepository.Arquivo("a/b", "x/y.png")));
        String longo = "n".repeat(200) + ".jpg";
        assertEquals(ExportacaoDadosServiceImpl.MAX_NOME + 2, ExportacaoDadosServiceImpl.nomeSeguro(new ExportacaoDadosRepository.Arquivo("5", longo)).length());
    }

    @Test
    void moduloDesconhecidoERecusado() {
        assertThrows(EntradaInvalidaException.class, () -> service.preparar("financeiro-de-outro"));
    }

    @Test
    void completaDentroDe24HorasERecusadaComCodigoProprioEADataDeLiberacao() {
        when(repository.ultimaConclusao(7L)).thenReturn(Optional.of(LocalDateTime.now(RELOGIO).minusHours(23)));
        LimiteRequisicoesException e = assertThrows(LimiteRequisicoesException.class, () -> service.preparar(""));
        assertEquals("EXPORTACAO_LIMITE", e.getCdErro());
        assertTrue(e.getMessage().contains("18/12/2026 às 13:00"), e.getMessage());
    }

    @Test
    void completaDepoisDe24HorasELiberada() {
        when(repository.ultimaConclusao(7L)).thenReturn(Optional.of(LocalDateTime.now(RELOGIO).minusHours(25)));
        assertNull(service.preparar(null).modulo());
    }

    @Test
    void falhaNoMeioNaoContaParaOLimite() {
        doThrow(new FalhaInternaException(new IllegalStateException("x"))).when(repository).percorrer(eq("EXP.CONTA.ACEITES"), eq(7L), any());
        ExportacaoPreparadaDto p = service.preparar(null);
        assertThrows(FalhaInternaException.class, () -> service.escrever(p, new ByteArrayOutputStream()));
        verify(repository, never()).registrarConclusao(any(), any());
    }

    @Test
    void todosOsItensDoCatalogoTemQueryQueFiltraPeloUsuarioESemSegredos() throws IOException {
        java.util.Properties props = new java.util.Properties();
        try (var in = getClass().getResourceAsStream("/query/exportacao.properties")) {
            props.load(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
        }
        ExportacaoDadosServiceImpl.MODULOS.forEach((modulo, itens) -> itens.forEach(item -> {
            String sql = props.getProperty("EXP." + modulo + "." + item);
            assertTrue(sql != null && sql.contains(":idUsuario"), modulo + "." + item);
            // O nome da tabela integracao_token não é coluna: as colunas lidas dela são nomeadas e não incluem o hash.
            String baixo = sql.toLowerCase(java.util.Locale.ROOT).replace("from integracao_token", "from integracao");
            assertFalse(baixo.contains("hash") || baixo.contains("token") || baixo.contains("bin_conteudo")
                    || baixo.contains("select *"), modulo + "." + item);
        }));
        ExportacaoDadosServiceImpl.ARQUIVOS.forEach((modulo, itens) -> itens.forEach(item -> {
            String lista = props.getProperty("EXA." + modulo + "." + item);
            assertTrue(lista != null && lista.contains(":idUsuario"), "EXA." + modulo + "." + item);
            assertTrue(ExportacaoDadosServiceImpl.MODULOS.containsKey(modulo), modulo);
        }));
        assertTrue(props.getProperty("EXC.ARQUIVO") != null);
        ExportacaoDadosServiceImpl.CONTEUDO_PROPRIO.forEach(c -> assertTrue(props.getProperty("EXC." + c).contains(":idUsuario"), c));
        verify(repository, never()).percorrer(anyString(), any(), any());
    }
}
