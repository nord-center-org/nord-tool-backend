package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.LugiaAssistenteDto;
import br.com.nord_tool_backend.dto.LugiaConversaDto;
import br.com.nord_tool_backend.dto.LugiaMensagemDto;
import br.com.nord_tool_backend.dto.LugiaModelosDto;
import br.com.nord_tool_backend.dto.LugiaParteDto;
import br.com.nord_tool_backend.dto.LugiaPessoaDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.exception.NegocioException;
import br.com.nord_tool_backend.form.LugiaAnexoForm;
import br.com.nord_tool_backend.form.LugiaAssistenteForm;
import br.com.nord_tool_backend.form.LugiaChatForm;
import br.com.nord_tool_backend.form.LugiaTituloForm;
import br.com.nord_tool_backend.repository.LugiaRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.BlocoAssistenteService;
import br.com.nord_tool_backend.service.LugiaTempoRealService;
import br.com.nord_tool_backend.service.lugia.LugiaAgenteClient;
import br.com.nord_tool_backend.service.lugia.LugiaFalhaException;
import br.com.nord_tool_backend.service.lugia.LugiaIaProvider;
import br.com.nord_tool_backend.service.lugia.LugiaProperties;
import br.com.nord_tool_backend.service.lugia.LugiaResposta;
import br.com.nord_tool_backend.service.lugia.LugiaSaida;
import br.com.nord_tool_backend.service.lugia.LugiaGroqProvider;
import br.com.nord_tool_backend.service.lugia.LugiaOpenAiProvider;
import br.com.nord_tool_backend.service.lugia.LugiaOpenRouterProvider;
import br.com.nord_tool_backend.service.lugia.LugiaProvedorCompativel;
import br.com.nord_tool_backend.service.lugia.LugiaProvedoresCompativeis;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LugiaServiceImplTest {

    private LugiaRepository repository;
    private AutorizacaoService autorizacao;
    private LugiaIaProvider claude;
    private LugiaIaProvider gemini;
    private LugiaAgenteClient agente;
    private BlocoAssistenteService blocoAssistente;
    private LugiaTempoRealService tempoReal;
    private LugiaServiceImpl service;
    private SaidaGravada saida;
    private MutableClock relogio;

    @BeforeEach
    void setUp() {
        repository = mock(LugiaRepository.class);
        autorizacao = mock(AutorizacaoService.class);
        claude = provedor("claude", "Claude", true, "claude-opus-5-5");
        gemini = provedor("gemini", "Gemini", false, "gemini-flash-latest");
        agente = mock(LugiaAgenteClient.class);
        blocoAssistente = mock(BlocoAssistenteService.class);
        tempoReal = mock(LugiaTempoRealService.class);
        relogio = new MutableClock(Instant.parse("2026-10-29T12:00:00Z"));
        service = new LugiaServiceImpl(repository, autorizacao, Arrays.asList(claude, gemini), agente, propriedades(""), blocoAssistente, relogio, tempoReal);
        saida = new SaidaGravada();
        logado(Acao.LEITURA);
        when(repository.criarConversa(eq(7L), anyString())).thenReturn(30L);
    }

    private static LugiaIaProvider provedor(String id, String nome, boolean disponivel, String modelo) {
        LugiaIaProvider p = mock(LugiaIaProvider.class);
        when(p.id()).thenReturn(id);
        when(p.nome()).thenReturn(nome);
        when(p.disponivel()).thenReturn(disponivel);
        when(p.modelos()).thenReturn(Collections.singletonList(modelo));
        when(p.aceitaDadosPessoais(any())).thenReturn(true);
        return p;
    }

    private static LugiaProperties propriedades(String cadeiaAutomatico) {
        return new LugiaProperties("sk-ant", "", "", "claude-opus-5-5", "", "gemini-flash-latest", 1,
                "ghp", "", "claude-opus-5-5", "", "", "", "", "", "", "", "", "", "", "", cadeiaAutomatico, "");
    }

    private static LugiaIaProvider gratuito(String id, String nome, boolean leAnexos, String... modelos) {
        LugiaIaProvider p = mock(LugiaIaProvider.class);
        when(p.id()).thenReturn(id);
        when(p.nome()).thenReturn(nome);
        when(p.disponivel()).thenReturn(true);
        when(p.gratuito()).thenReturn(true);
        when(p.leAnexos()).thenReturn(leAnexos);
        when(p.modelos()).thenReturn(Arrays.asList(modelos));
        when(p.aceitaDadosPessoais(any())).thenReturn(true);
        return p;
    }

    private LugiaServiceImpl comGratuitos(String cadeia, LugiaIaProvider... gratuitos) {
        List<LugiaIaProvider> todos = new ArrayList<>(Collections.singletonList(claude));
        todos.addAll(Arrays.asList(gratuitos));
        return new LugiaServiceImpl(repository, autorizacao, todos, agente, propriedades(cadeia), blocoAssistente, relogio, tempoReal);
    }

    private static void responde(LugiaIaProvider p, String texto) {
        when(p.conversar(anyString(), anyString(), anyList(), any())).thenAnswer(inv -> {
            Consumer<String> aoTexto = inv.getArgument(3);
            aoTexto.accept(texto);
            return new LugiaResposta(texto, null, "stop", 4, 2);
        });
    }

    private static void noLimite(LugiaIaProvider p, long pausaSegundos) {
        LugiaFalhaException limite = new LugiaFalhaException("Limite de uso do " + p.nome() + " atingido; tente em instantes.", null, pausaSegundos);
        when(p.conversar(anyString(), anyString(), anyList(), any())).thenThrow(limite);
    }

    private static LugiaChatForm automatico(String texto) {
        LugiaChatForm f = chat(texto);
        f.setModelo("automatico");
        return f;
    }

    private UsuarioAutenticado logado(Acao nivel) {
        Map<Modulo, Acao> permissoes = new EnumMap<>(Modulo.class);
        permissoes.put(Modulo.LUGIA, nivel);
        UsuarioAutenticado u = new UsuarioAutenticado(7L, "nick@nord.com", "ADMIN", permissoes, 0, Instant.now());
        when(autorizacao.exigir(eq(Modulo.LUGIA), any())).thenReturn(u);
        return u;
    }

    private UsuarioAutenticado logadoComo(Long id, Acao nivel) {
        Map<Modulo, Acao> permissoes = new EnumMap<>(Modulo.class);
        permissoes.put(Modulo.LUGIA, nivel);
        UsuarioAutenticado u = new UsuarioAutenticado(id, "outro@nord.com", "USUARIO", permissoes, 0, Instant.now());
        when(autorizacao.exigir(eq(Modulo.LUGIA), any())).thenReturn(u);
        return u;
    }

    private static LugiaChatForm chat(String texto) {
        LugiaChatForm f = new LugiaChatForm();
        f.setModelo("claude-opus-5-5");
        f.setTexto(texto);
        return f;
    }

    private static LugiaAnexoForm anexo(String mime, String base64) {
        LugiaAnexoForm a = new LugiaAnexoForm();
        a.setNome("print.png");
        a.setMime(mime);
        a.setBase64(base64);
        return a;
    }

    @SuppressWarnings("unchecked")
    private void claudeResponde(String... pedacos) {
        when(claude.conversar(anyString(), anyString(), anyList(), any())).thenAnswer(inv -> {
            Consumer<String> aoTexto = inv.getArgument(3);
            StringBuilder total = new StringBuilder();
            for (String p : pedacos) {
                aoTexto.accept(p);
                total.append(p);
            }
            return new LugiaResposta(total.toString(), "{\"content\":[]}", "end_turn", 10, 3);
        });
    }

    @Test
    void modelosListaSoProvedoresDisponiveisESemAgenteParaLeitura() {
        when(agente.disponivel()).thenReturn(true);

        LugiaModelosDto dto = service.modelos();

        assertEquals(1, dto.getModelos().size());
        assertEquals("claude-opus-5-5", dto.getModelos().get(0).getId());
        assertEquals("Claude · claude-opus-5-5", dto.getModelos().get(0).getNome());
        assertEquals("LEITURA", dto.getNivel());
        assertFalse(dto.isAgenteDisponivel());
    }

    @Test
    void modelosLiberaAgenteParaAdminComAgenteConfigurado() {
        logado(Acao.ADMIN);
        when(agente.disponivel()).thenReturn(true);

        assertTrue(service.modelos().isAgenteDisponivel());
    }

    @Test
    void conversarCriaConversaTransmiteEGravaAsDuasMensagens() {
        claudeResponde("Olá, ", "Nick!");

        service.conversar(chat("Oi Lugia"), saida);

        assertEquals(Arrays.asList("abrir", "conversa:30", "texto:Olá, ", "texto:Nick!", "fim:end_turn"), saida.eventos);
        verify(repository).criarConversa(7L, "Oi Lugia");
        ArgumentCaptor<LugiaMensagemDto> msgs = ArgumentCaptor.forClass(LugiaMensagemDto.class);
        verify(repository, times(2)).adicionarMensagem(eq(30L), msgs.capture(), any(), any(), any());
        assertEquals(LugiaMensagemDto.USUARIO, msgs.getAllValues().get(0).getPapel());
        LugiaMensagemDto resposta = msgs.getAllValues().get(1);
        assertEquals("claude", resposta.getProvedor());
        assertEquals("Olá, Nick!", resposta.getPartes().get(0).getTexto());
        assertEquals("{\"content\":[]}", resposta.getNativo());
        verify(repository).adicionarMensagem(eq(30L), eq(resposta), eq("claude-opus-5-5"), eq(10), eq(3));
    }

    @Test
    void chatDosCadernosLevaOBlocoDeNotasNoPromptEMarcaOTitulo() {
        claudeResponde("Achei no caderno 12");
        when(blocoAssistente.contexto("Onde anotei o cimento?", "CADERNO", 12L)).thenReturn("## Bloco de notas da pessoa");
        LugiaChatForm form = chat("Onde anotei o cimento?");
        form.setContexto("cadernos");
        form.setTipoAberto("CADERNO");
        form.setIdAberto(12L);

        service.conversar(form, saida);

        verify(repository).criarConversa(7L, "Cadernos · Onde anotei o cimento?");
        ArgumentCaptor<String> sistema = ArgumentCaptor.forClass(String.class);
        verify(claude).conversar(eq("claude-opus-5-5"), sistema.capture(), anyList(), any());
        assertTrue(sistema.getValue().startsWith(LugiaServiceImpl.sistema()));
        assertTrue(sistema.getValue().endsWith("## Bloco de notas da pessoa"));
    }

    @Test
    void chatNormalNaoLeOBlocoDeNotas() {
        claudeResponde("Oi");

        service.conversar(chat("Oi"), saida);

        verify(blocoAssistente, never()).contexto(any(), any(), any());
        verify(claude).conversar(eq("claude-opus-5-5"), eq(LugiaServiceImpl.sistema()), anyList(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void conversarContinuaConversaComHistoricoCompleto() {
        LugiaConversaDto conversa = new LugiaConversaDto();
        conversa.setId(5L);
        conversa.setTitulo("Anterior");
        when(repository.buscarConversa(7L, 5L)).thenReturn(Optional.of(conversa));
        when(repository.mensagens(5L)).thenReturn(new ArrayList<>(Arrays.asList(
                new LugiaMensagemDto("usuario", null, Collections.singletonList(LugiaParteDto.texto("Oi")), null),
                new LugiaMensagemDto("assistente", "gemini", Collections.singletonList(LugiaParteDto.texto("Olá")), null))));
        claudeResponde("Tudo certo");
        LugiaChatForm form = chat("E aí?");
        form.setIdConversa(5L);

        service.conversar(form, saida);

        ArgumentCaptor<List<LugiaMensagemDto>> historico = ArgumentCaptor.forClass(List.class);
        verify(claude).conversar(eq("claude-opus-5-5"), anyString(), historico.capture(), any());
        assertEquals(3, historico.getValue().size());
        assertEquals("E aí?", historico.getValue().get(2).getPartes().get(0).getTexto());
        verify(repository, never()).criarConversa(anyLong(), anyString());
    }

    @Test
    void conversarRecusaAntesDeAbrirTransmissao() {
        LugiaChatForm modeloInexistente = chat("oi");
        modeloInexistente.setModelo("gpt-x");
        assertThrows(EntradaInvalidaException.class, () -> service.conversar(modeloInexistente, saida));

        LugiaChatForm provedorSemChave = chat("oi");
        provedorSemChave.setModelo("gemini-flash-latest");
        assertThrows(EntradaInvalidaException.class, () -> service.conversar(provedorSemChave, saida));

        assertThrows(EntradaInvalidaException.class, () -> service.conversar(chat("   "), saida));

        LugiaChatForm outraPessoa = chat("oi");
        outraPessoa.setIdConversa(99L);
        when(repository.buscarConversa(7L, 99L)).thenReturn(Optional.empty());
        assertThrows(NaoEncontradoException.class, () -> service.conversar(outraPessoa, saida));

        assertTrue(saida.eventos.isEmpty());
        verify(repository, never()).adicionarMensagem(anyLong(), any(), any(), any(), any());
    }

    @Test
    void anexosValidamTipoQuantidadeETamanho() {
        LugiaChatForm tipo = chat("veja");
        tipo.getAnexos().add(anexo("text/html", "AAAA"));
        assertThrows(EntradaInvalidaException.class, () -> service.conversar(tipo, saida));

        LugiaChatForm invalido = chat("veja");
        invalido.getAnexos().add(anexo("image/png", "não é base64"));
        assertThrows(EntradaInvalidaException.class, () -> service.conversar(invalido, saida));

        LugiaChatForm muitos = chat("veja");
        for (int i = 0; i < 6; i++) muitos.getAnexos().add(anexo("image/png", "AAAA"));
        assertThrows(EntradaInvalidaException.class, () -> service.conversar(muitos, saida));

        LugiaChatForm grande = chat("veja");
        char[] dados = new char[1_500_000];
        Arrays.fill(dados, 'A');
        grande.getAnexos().add(anexo("image/png", new String(dados)));
        assertThrows(EntradaInvalidaException.class, () -> service.conversar(grande, saida));
    }

    @Test
    void anexosValidosViramPartesAntesDoTextoSemPrefixoDataUrl() {
        LugiaChatForm form = chat("Quero mudar isto");
        form.getAnexos().add(anexo("image/png", "data:image/png;base64,AAAA"));

        List<LugiaParteDto> partes = service.partes(form);

        assertEquals(2, partes.size());
        assertEquals(LugiaParteDto.IMAGEM, partes.get(0).getTipo());
        assertEquals("AAAA", partes.get(0).getBase64());
        assertEquals("Quero mudar isto", partes.get(1).getTexto());
    }

    @Test
    void falhaDoProvedorGravaRespostaParcialEAvisa() {
        when(claude.conversar(anyString(), anyString(), anyList(), any())).thenAnswer(inv -> {
            Consumer<String> aoTexto = inv.getArgument(3);
            aoTexto.accept("Começando");
            throw new LugiaFalhaException("Limite de uso do Claude atingido; tente em instantes.");
        });

        service.conversar(chat("oi"), saida);

        assertEquals("erro:Limite de uso do Claude atingido; tente em instantes.", saida.eventos.get(saida.eventos.size() - 1));
        ArgumentCaptor<LugiaMensagemDto> msgs = ArgumentCaptor.forClass(LugiaMensagemDto.class);
        verify(repository, times(2)).adicionarMensagem(eq(30L), msgs.capture(), any(), any(), any());
        assertEquals("Começando", msgs.getAllValues().get(1).getPartes().get(0).getTexto());
    }

    @Test
    void modoAgenteExigeAdmin() {
        LugiaChatForm form = chat("Mude o título da tela de medições");
        form.setModo("agente");
        when(agente.disponivel()).thenReturn(false);

        assertThrows(NegocioException.class, () -> service.conversar(form, saida));

        verify(autorizacao).exigir(Modulo.LUGIA, Acao.ADMIN);
        assertTrue(saida.eventos.isEmpty());
    }

    @Test
    void modoAgenteCriaSessaoNaPrimeiraMensagemETransmiteProgresso() {
        logado(Acao.ADMIN);
        when(agente.disponivel()).thenReturn(true);
        when(agente.criarSessao("Mude o título")).thenReturn("sesn_1");
        when(agente.executar(eq("sesn_1"), anyList(), any())).thenAnswer(inv -> {
            LugiaSaida s = inv.getArgument(2);
            s.ferramenta("bash: git status");
            s.texto("PR aberto");
            return new LugiaResposta("PR aberto", null, "end_turn", null, null);
        });
        LugiaChatForm form = chat("Mude o título");
        form.setModo("agente");
        form.setModelo(null);

        service.conversar(form, saida);

        verify(repository).definirSessaoAgente(30L, "sesn_1");
        assertEquals(Arrays.asList("abrir", "conversa:30", "ferramenta:bash: git status", "texto:PR aberto", "fim:end_turn"), saida.eventos);
        ArgumentCaptor<LugiaMensagemDto> msgs = ArgumentCaptor.forClass(LugiaMensagemDto.class);
        verify(repository, times(2)).adicionarMensagem(eq(30L), msgs.capture(), any(), isNull(), isNull());
        assertEquals("agente", msgs.getAllValues().get(1).getProvedor());
        verify(claude, never()).conversar(anyString(), anyString(), anyList(), any());
    }

    @Test
    void modoAgenteReaproveitaSessaoDaConversa() {
        logado(Acao.ADMIN);
        when(agente.disponivel()).thenReturn(true);
        LugiaConversaDto conversa = new LugiaConversaDto();
        conversa.setId(5L);
        conversa.setTitulo("Ajustes");
        conversa.setSessaoAgente("sesn_9");
        when(repository.buscarConversa(7L, 5L)).thenReturn(Optional.of(conversa));
        when(repository.mensagens(5L)).thenReturn(new ArrayList<>());
        when(agente.executar(eq("sesn_9"), anyList(), any())).thenReturn(new LugiaResposta("Feito", null, "end_turn", null, null));
        LugiaChatForm form = chat("Agora o botão");
        form.setModo("agente");
        form.setIdConversa(5L);

        service.conversar(form, saida);

        verify(agente, never()).criarSessao(anyString());
        verify(repository, never()).definirSessaoAgente(anyLong(), anyString());
    }

    @Test
    void mensagensTiramBase64EExigemConversaDoUsuario() {
        LugiaConversaDto conversa = new LugiaConversaDto();
        conversa.setId(5L);
        when(repository.buscarConversa(7L, 5L)).thenReturn(Optional.of(conversa));
        when(repository.mensagens(5L)).thenReturn(Collections.singletonList(new LugiaMensagemDto("usuario", null, Arrays.asList(
                new LugiaParteDto(LugiaParteDto.IMAGEM, null, "image/png", "AAAA", "print.png"), LugiaParteDto.texto("Veja")), "{}")));

        List<LugiaMensagemDto> mensagens = service.mensagens(5L);

        assertNull(mensagens.get(0).getPartes().get(0).getBase64());
        assertEquals("print.png", mensagens.get(0).getPartes().get(0).getNome());
        assertEquals("Veja", mensagens.get(0).getPartes().get(1).getTexto());
        assertNull(mensagens.get(0).getNativo());

        when(repository.buscarConversa(7L, 6L)).thenReturn(Optional.empty());
        assertThrows(NaoEncontradoException.class, () -> service.mensagens(6L));
    }

    @Test
    void renomearEExcluirSoDoProprioUsuario() {
        LugiaTituloForm form = new LugiaTituloForm();
        form.setTitulo("  Novo título ");
        when(repository.renomear(7L, 5L, "Novo título")).thenReturn(true);
        service.renomear(5L, form);

        when(repository.renomear(7L, 6L, "Novo título")).thenReturn(false);
        assertThrows(NaoEncontradoException.class, () -> service.renomear(6L, form));

        when(repository.excluir(7L, 5L)).thenReturn(true);
        service.excluir(5L);
        assertThrows(NaoEncontradoException.class, () -> service.excluir(8L));
    }

    @Test
    void tituloInicialUsaTextoOuNomeDoAnexo() {
        assertEquals("oi lugia", LugiaServiceImpl.tituloInicial("  oi   lugia ", Collections.emptyList()));
        assertEquals(60, LugiaServiceImpl.tituloInicial(new String(new char[80]).replace('\0', 'x'), Collections.emptyList()).length());
        assertEquals("termo.pdf", LugiaServiceImpl.tituloInicial("", Collections.singletonList(
                new LugiaParteDto(LugiaParteDto.PDF, null, null, "AAAA", "termo.pdf"))));
    }

    @Test
    void modelosOfereceAutomaticoPrimeiroSoComProvedorGratuito() {
        assertFalse(service.modelos().getModelos().stream().anyMatch(m -> "automatico".equals(m.getId())));

        LugiaModelosDto dto = comGratuitos("", gratuito("groq", "Groq", false, "gpt-oss-120b")).modelos();

        assertEquals("automatico", dto.getModelos().get(0).getId());
        assertEquals("automatico", dto.getModelos().get(0).getProvedor());
        assertEquals(Arrays.asList("automatico", "claude-opus-5-5", "gpt-oss-120b"),
                dto.getModelos().stream().map(m -> m.getId()).collect(java.util.stream.Collectors.toList()));
    }

    @Test
    void automaticoSemGratuitoDisponivelRecusa() {
        assertThrows(EntradaInvalidaException.class, () -> service.conversar(automatico("oi"), saida));
        assertTrue(saida.eventos.isEmpty());
    }

    @Test
    void automaticoPassaParaOProximoQuandoUmAtingeOLimiteAntesDeResponder() {
        LugiaIaProvider groq = gratuito("groq", "Groq", false, "gpt-oss-120b");
        LugiaIaProvider mistral = gratuito("mistral", "Mistral", false, "mistral-small-latest");
        noLimite(groq, 3600);
        responde(mistral, "Oi!");

        comGratuitos("", groq, mistral).conversar(automatico("oi"), saida);

        assertEquals(Arrays.asList("abrir", "conversa:30", "provedor:groq/gpt-oss-120b",
                "ferramenta:Groq indisponível agora; passando para Mistral", "provedor:mistral/mistral-small-latest",
                "texto:Oi!", "fim:stop"), saida.eventos);
        verify(claude, never()).conversar(anyString(), anyString(), anyList(), any());
        ArgumentCaptor<LugiaMensagemDto> msgs = ArgumentCaptor.forClass(LugiaMensagemDto.class);
        verify(repository).adicionarMensagem(eq(30L), msgs.capture(), eq("mistral-small-latest"), eq(4), eq(2));
        assertEquals("mistral", msgs.getValue().getProvedor());
    }

    @Test
    void responderUmaVezPassaParaOProximoESemGravarConversa() {
        LugiaIaProvider groq = gratuito("groq", "Groq", false, "gpt-oss-120b");
        LugiaIaProvider mistral = gratuito("mistral", "Mistral", false, "mistral-small-latest");
        noLimite(groq, 3600);
        responde(mistral, "{\"demandas\":[]}");

        assertEquals("{\"demandas\":[]}", comGratuitos("", groq, mistral).responderUmaVez("sistema", "pedido"));

        verify(mistral).conversar(eq("mistral-small-latest"), eq("sistema"), anyList(), any());
        verify(claude, never()).conversar(anyString(), anyString(), anyList(), any());
        verify(repository, never()).criarConversa(anyLong(), anyString());
    }

    @Test
    void responderUmaVezComTodasNoLimiteDaErroDeNegocio() {
        LugiaIaProvider groq = gratuito("groq", "Groq", false, "gpt-oss-120b");
        noLimite(groq, 3600);
        assertThrows(NegocioException.class, () -> comGratuitos("", groq).responderUmaVez("s", "p"));
        assertThrows(NegocioException.class, () -> service.responderUmaVez("s", "p"));
    }

    @Test
    void automaticoDeixaQuemAtingiuOLimiteNoFimAteAPausaAcabar() {
        LugiaIaProvider groq = gratuito("groq", "Groq", false, "gpt-oss-120b");
        LugiaIaProvider mistral = gratuito("mistral", "Mistral", false, "mistral-small-latest");
        noLimite(groq, 120);
        responde(mistral, "Oi!");
        LugiaServiceImpl auto = comGratuitos("", groq, mistral);
        auto.conversar(automatico("oi"), saida);

        relogio.avancar(60);
        auto.conversar(automatico("de novo"), new SaidaGravada());
        verify(groq, times(1)).conversar(anyString(), anyString(), anyList(), any());
        verify(mistral, times(2)).conversar(anyString(), anyString(), anyList(), any());

        relogio.avancar(61);
        auto.conversar(automatico("e agora"), new SaidaGravada());
        verify(groq, times(2)).conversar(anyString(), anyString(), anyList(), any());
    }

    @Test
    void automaticoNaoTrocaDepoisQueARespostaComecou() {
        LugiaIaProvider groq = gratuito("groq", "Groq", false, "gpt-oss-120b");
        LugiaIaProvider mistral = gratuito("mistral", "Mistral", false, "mistral-small-latest");
        when(groq.conversar(anyString(), anyString(), anyList(), any())).thenAnswer(inv -> {
            Consumer<String> aoTexto = inv.getArgument(3);
            aoTexto.accept("Come");
            throw new LugiaFalhaException("Falha no Groq (500).");
        });

        comGratuitos("", groq, mistral).conversar(automatico("oi"), saida);

        assertEquals("erro:Falha no Groq (500).", saida.eventos.get(saida.eventos.size() - 1));
        verify(mistral, never()).conversar(anyString(), anyString(), anyList(), any());
        verify(repository).adicionarMensagem(eq(30L), any(), eq("gpt-oss-120b"), isNull(), isNull());
    }

    @Test
    void automaticoAvisaQuandoTodosEstaoNoLimite() {
        LugiaIaProvider groq = gratuito("groq", "Groq", false, "gpt-oss-120b");
        LugiaIaProvider mistral = gratuito("mistral", "Mistral", false, "mistral-small-latest");
        noLimite(groq, 0);
        noLimite(mistral, 0);

        comGratuitos("", groq, mistral).conversar(automatico("oi"), saida);

        assertEquals("erro:Todas as IAs gratuitas estão no limite agora. Tente de novo em alguns minutos ou escolha outro modelo.",
                saida.eventos.get(saida.eventos.size() - 1));
        verify(repository, times(1)).adicionarMensagem(anyLong(), any(), any(), any(), any());
    }

    @Test
    void automaticoComAnexoComecaPorQuemLeImagemEPdf() {
        LugiaIaProvider groq = gratuito("groq", "Groq", false, "gpt-oss-120b");
        LugiaIaProvider geminiGratis = gratuito("gemini", "Gemini", true, "gemini-flash-latest");
        responde(geminiGratis, "Vi o print");
        LugiaChatForm form = automatico("O que tem aqui?");
        form.getAnexos().add(anexo("image/png", "AAAA"));

        comGratuitos("", groq, geminiGratis).conversar(form, saida);

        assertEquals("provedor:gemini/gemini-flash-latest", saida.eventos.get(2));
        verify(groq, never()).conversar(anyString(), anyString(), anyList(), any());
    }

    @Test
    void cadeiaConfiguradaDefineOrdemEIgnoraModelosIndisponiveis() {
        LugiaIaProvider groq = gratuito("groq", "Groq", false, "gpt-oss-120b", "llama-3.1-8b-instant");
        LugiaIaProvider mistral = gratuito("mistral", "Mistral", false, "mistral-small-latest");

        List<LugiaServiceImpl.Opcao> cadeia = comGratuitos("mistral-small-latest, claude-opus-5-5, inexistente, llama-3.1-8b-instant",
                groq, mistral).cadeiaAutomatico();

        assertEquals(Arrays.asList("mistral:mistral-small-latest", "groq:llama-3.1-8b-instant"),
                cadeia.stream().map(LugiaServiceImpl.Opcao::chave).collect(java.util.stream.Collectors.toList()));
    }

    @Test
    void modeloEscolhidoSemAutomaticoNaoTrocaDeProvedor() {
        LugiaIaProvider groq = gratuito("groq", "Groq", false, "gpt-oss-120b");
        LugiaIaProvider mistral = gratuito("mistral", "Mistral", false, "mistral-small-latest");
        noLimite(groq, 60);
        LugiaChatForm form = chat("oi");
        form.setModelo("gpt-oss-120b");

        comGratuitos("", groq, mistral).conversar(form, saida);

        assertEquals("erro:Limite de uso do Groq atingido; tente em instantes.", saida.eventos.get(saida.eventos.size() - 1));
        verify(mistral, never()).conversar(anyString(), anyString(), anyList(), any());
    }

    /** Relógio que só anda quando o teste manda. */
    private static final class MutableClock extends Clock {
        private Instant agora;

        MutableClock(Instant agora) { this.agora = agora; }

        void avancar(long segundos) { agora = agora.plusSeconds(segundos); }

        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return agora; }
    }

    /** Saída que só registra os eventos em ordem. */
    // ---------------------------------------------------------------- v5: conversa com uma pessoa

    private static LugiaConversaDto conversaComPessoa(Long id, Long dono, Long pessoa) {
        LugiaConversaDto c = new LugiaConversaDto();
        c.setId(id);
        c.setTitulo("Rodolfo · oi");
        c.setIdDono(dono);
        c.setIdPessoa(pessoa);
        return c;
    }

    @Test
    void conversaNovaComPessoaGravaSemChamarIa() {
        when(repository.pessoas(7L)).thenReturn(Collections.singletonList(new LugiaPessoaDto(9L, "Rodolfo")));
        when(repository.criarConversaComPessoa(eq(7L), anyString(), eq(9L), isNull())).thenReturn(40L);
        LugiaChatForm f = chat("Bom dia, Rodolfo");
        f.setIdPessoa(9L);

        service.conversar(f, saida);

        ArgumentCaptor<LugiaMensagemDto> gravada = ArgumentCaptor.forClass(LugiaMensagemDto.class);
        verify(repository).adicionarMensagem(eq(40L), gravada.capture(), isNull(), isNull(), isNull());
        assertEquals(LugiaMensagemDto.PESSOA, gravada.getValue().getPapel());
        assertEquals(7L, gravada.getValue().getIdAutor());
        verify(repository).marcarLida(40L, 7L);
        verify(claude, never()).conversar(anyString(), anyString(), anyList(), any());
        assertEquals(Arrays.asList("abrir", "conversa:40", "fim:pessoa"), saida.eventos);
        // v8: a pessoa recebe na hora, com o nome de quem escreveu (null = o serviço de avisos usa o login).
        verify(tempoReal).mensagemNova(eq(40L), eq(9L), isNull(), eq("Bom dia, Rodolfo"), any());
    }

    @Test
    void pessoaRespondeNaConversaDoDono() {
        when(repository.buscarConversa(7L, 40L)).thenReturn(Optional.of(conversaComPessoa(40L, 3L, 7L)));
        LugiaChatForm f = chat("Recebido, vou ver");
        f.setIdConversa(40L);
        f.setModelo(null);

        service.conversar(f, saida);

        ArgumentCaptor<LugiaMensagemDto> gravada = ArgumentCaptor.forClass(LugiaMensagemDto.class);
        verify(repository).adicionarMensagem(eq(40L), gravada.capture(), isNull(), isNull(), isNull());
        assertEquals(7L, gravada.getValue().getIdAutor());
        verify(repository).marcarLida(40L, 7L);
        verify(claude, never()).conversar(anyString(), anyString(), anyList(), any());
        // v8: a resposta da pessoa avisa o dono da conversa.
        verify(tempoReal).mensagemNova(eq(40L), eq(3L), isNull(), eq("Recebido, vou ver"), any());
    }

    @Test
    void naoConversaComQuemNaoEstaNaLista() {
        when(repository.pessoas(7L)).thenReturn(Collections.emptyList());
        LugiaChatForm f = chat("oi");
        f.setIdPessoa(99L);
        assertThrows(EntradaInvalidaException.class, () -> service.conversar(f, saida));
        verify(repository, never()).criarConversaComPessoa(anyLong(), anyString(), anyLong(), any());
    }

    @Test
    void naoConversaConsigoMesmo() {
        LugiaChatForm f = chat("oi");
        f.setIdPessoa(7L);
        assertThrows(EntradaInvalidaException.class, () -> service.conversar(f, saida));
    }

    @Test
    void conversaComPessoaNaoUsaModoExecutar() {
        logado(Acao.ADMIN);
        when(agente.disponivel()).thenReturn(true);
        when(repository.buscarConversa(7L, 40L)).thenReturn(Optional.of(conversaComPessoa(40L, 7L, 9L)));
        LugiaChatForm f = chat("faça isso");
        f.setIdConversa(40L);
        f.setModo("agente");
        assertThrows(EntradaInvalidaException.class, () -> service.conversar(f, saida));
        verify(agente, never()).executar(any(), any(), any());
    }

    @Test
    void abrirConversaComPessoaMarcaComoLidaEMostraAutor() {
        when(repository.buscarConversa(7L, 40L)).thenReturn(Optional.of(conversaComPessoa(40L, 3L, 7L)));
        LugiaMensagemDto m = new LugiaMensagemDto(LugiaMensagemDto.PESSOA, null,
                Collections.singletonList(new LugiaParteDto(LugiaParteDto.TEXTO, "oi", null, null, null)), null);
        m.setIdAutor(3L);
        m.setNmAutor("Nicolas");
        when(repository.mensagens(40L)).thenReturn(Collections.singletonList(m));

        List<LugiaMensagemDto> lidas = service.mensagens(40L);

        verify(repository).marcarLida(40L, 7L);
        assertEquals(3L, lidas.get(0).getIdAutor());
        assertEquals("Nicolas", lidas.get(0).getNmAutor());
    }

    @Test
    void abrirConversaComIaNaoMarcaLeitura() {
        LugiaConversaDto c = new LugiaConversaDto();
        c.setId(30L);
        when(repository.buscarConversa(7L, 30L)).thenReturn(Optional.of(c));
        when(repository.mensagens(30L)).thenReturn(Collections.emptyList());
        service.mensagens(30L);
        verify(repository, never()).marcarLida(anyLong(), anyLong());
    }

    @Test
    void pessoasDisponiveis() {
        when(repository.pessoas(7L)).thenReturn(Collections.singletonList(new LugiaPessoaDto(9L, "Rodolfo")));
        assertEquals("Rodolfo", service.pessoas().get(0).getNome());
    }

    // ---------------------------------------------------------------- v7: Rodolfo como assistente

    private static LugiaAssistenteDto rodolfo(Long idUsuario) {
        LugiaAssistenteDto a = new LugiaAssistenteDto();
        a.setCodigo("rodolfo");
        a.setNome("Rodolfo");
        a.setCargo("Coordenação da Equipe");
        a.setIdUsuario(idUsuario);
        a.setNmUsuario(idUsuario == null ? null : "Login do Rodolfo");
        return a;
    }

    private static LugiaChatForm paraRodolfo(String texto) {
        LugiaChatForm f = chat(texto);
        f.setModelo(null);
        f.setAssistente("rodolfo");
        return f;
    }

    @Test
    void conversaComRodolfoVaiParaOLoginDeleSemIa() {
        when(repository.assistentes()).thenReturn(Collections.singletonList(rodolfo(9L)));
        when(repository.pessoas(7L)).thenReturn(Collections.singletonList(new LugiaPessoaDto(9L, "Login do Rodolfo")));
        when(repository.criarConversaComPessoa(eq(7L), anyString(), eq(9L), eq("rodolfo"))).thenReturn(50L);

        service.conversar(paraRodolfo("Rodolfo, prioridade de hoje?"), saida);

        ArgumentCaptor<String> titulo = ArgumentCaptor.forClass(String.class);
        verify(repository).criarConversaComPessoa(eq(7L), titulo.capture(), eq(9L), eq("rodolfo"));
        assertTrue(titulo.getValue().startsWith("Rodolfo · "));
        ArgumentCaptor<LugiaMensagemDto> gravada = ArgumentCaptor.forClass(LugiaMensagemDto.class);
        verify(repository).adicionarMensagem(eq(50L), gravada.capture(), isNull(), isNull(), isNull());
        assertNull(gravada.getValue().getAssistente(), "quem pergunta não responde como o Rodolfo");
        verify(claude, never()).conversar(anyString(), anyString(), anyList(), any());
        assertEquals(Arrays.asList("abrir", "conversa:50", "fim:pessoa"), saida.eventos);
    }

    @Test
    void respostaDoLoginDoRodolfoFicaGravadaComoRodolfo() {
        logadoComo(9L, Acao.LEITURA);
        when(repository.assistentes()).thenReturn(Collections.singletonList(rodolfo(9L)));
        LugiaConversaDto c = conversaComPessoa(50L, 7L, 9L);
        c.setAssistente("rodolfo");
        when(repository.buscarConversa(9L, 50L)).thenReturn(Optional.of(c));
        LugiaChatForm f = chat("Primeiro a revisão do caderno.");
        f.setModelo(null);
        f.setIdConversa(50L);

        service.conversar(f, saida);

        ArgumentCaptor<LugiaMensagemDto> gravada = ArgumentCaptor.forClass(LugiaMensagemDto.class);
        verify(repository).adicionarMensagem(eq(50L), gravada.capture(), isNull(), isNull(), isNull());
        assertEquals("rodolfo", gravada.getValue().getAssistente());
        assertEquals(9L, gravada.getValue().getIdAutor());
        // v8: o dono recebe a notificação "Rodolfo no chat da Lugia".
        verify(tempoReal).mensagemNova(eq(50L), eq(7L), eq("Rodolfo"), eq("Primeiro a revisão do caderno."), any());
    }

    @Test
    void donoNaConversaComRodolfoNaoRespondeComoRodolfo() {
        LugiaConversaDto c = conversaComPessoa(50L, 7L, 9L);
        c.setAssistente("rodolfo");
        when(repository.buscarConversa(7L, 50L)).thenReturn(Optional.of(c));
        LugiaChatForm f = chat("Obrigado!");
        f.setModelo(null);
        f.setIdConversa(50L);

        service.conversar(f, saida);

        ArgumentCaptor<LugiaMensagemDto> gravada = ArgumentCaptor.forClass(LugiaMensagemDto.class);
        verify(repository).adicionarMensagem(eq(50L), gravada.capture(), isNull(), isNull(), isNull());
        assertNull(gravada.getValue().getAssistente());
        // v8: a pergunta do dono chega ao login do Rodolfo na hora.
        verify(tempoReal).mensagemNova(eq(50L), eq(9L), isNull(), eq("Obrigado!"), any());
    }

    @Test
    void trechoDoAvisoCortaTextoLongoEJuntaEspacos() {
        assertNull(LugiaServiceImpl.trechoDoAviso(null));
        assertEquals("a b c", LugiaServiceImpl.trechoDoAviso("  a\n b \t c "));
        String longo = LugiaServiceImpl.trechoDoAviso(String.join("", Collections.nCopies(200, "x")));
        assertEquals(140, longo.length());
        assertTrue(longo.endsWith("…"));
    }

    @Test
    void rodolfoSemLoginLigadoAvisa() {
        when(repository.assistentes()).thenReturn(Collections.singletonList(rodolfo(null)));
        NegocioException e = assertThrows(NegocioException.class, () -> service.conversar(paraRodolfo("oi"), saida));
        assertTrue(e.getMessage().contains("ainda não está ligado"));
        verify(repository, never()).criarConversaComPessoa(anyLong(), anyString(), anyLong(), any());
    }

    @Test
    void rodolfoNaoAbreConversaComEleMesmo() {
        logadoComo(9L, Acao.LEITURA);
        when(repository.assistentes()).thenReturn(Collections.singletonList(rodolfo(9L)));
        assertThrows(EntradaInvalidaException.class, () -> service.conversar(paraRodolfo("oi"), saida));
    }

    @Test
    void assistenteLugiaEhOChatComIa() {
        when(claude.conversar(anyString(), anyString(), anyList(), any())).thenReturn(new LugiaResposta("ok", null, "stop", 1, 1));
        LugiaChatForm f = chat("oi");
        f.setAssistente("lugia");
        service.conversar(f, saida);
        verify(repository, never()).assistentes();
        verify(repository).criarConversa(eq(7L), anyString());
    }

    @Test
    void assistentesEscondemOLoginDeQuemNaoAdministra() {
        when(repository.assistentes()).thenReturn(Collections.singletonList(rodolfo(9L)));
        LugiaAssistenteDto a = service.assistentes().get(0);
        assertTrue(a.isDisponivel());
        assertFalse(a.isSouEu());
        assertNull(a.getIdUsuario());
        assertNull(a.getNmUsuario());
    }

    @Test
    void assistentesMostramOLoginParaAdminEMarcamSouEu() {
        logadoComo(9L, Acao.ADMIN);
        when(repository.assistentes()).thenReturn(Collections.singletonList(rodolfo(9L)));
        LugiaAssistenteDto a = service.assistentes().get(0);
        assertTrue(a.isSouEu());
        assertEquals(9L, a.getIdUsuario());
    }

    @Test
    void adminLigaRodolfoAoLogin() {
        logado(Acao.ADMIN);
        when(repository.assistentes()).thenReturn(Collections.singletonList(rodolfo(null)));
        when(repository.usuarioApto(9L)).thenReturn(true);
        when(repository.ligarAssistente("rodolfo", 9L)).thenReturn(true);
        LugiaAssistenteForm f = new LugiaAssistenteForm();
        f.setIdUsuario(9L);
        service.ligarAssistente("rodolfo", f);
        verify(repository).ligarAssistente("rodolfo", 9L);
    }

    @Test
    void ligarRecusaLoginInativoOuJaUsado() {
        logado(Acao.ADMIN);
        LugiaAssistenteDto outro = rodolfo(9L);
        outro.setCodigo("outro");
        when(repository.assistentes()).thenReturn(Arrays.asList(rodolfo(null), outro));
        LugiaAssistenteForm f = new LugiaAssistenteForm();
        f.setIdUsuario(8L);
        when(repository.usuarioApto(8L)).thenReturn(false);
        assertThrows(EntradaInvalidaException.class, () -> service.ligarAssistente("rodolfo", f));
        f.setIdUsuario(9L);
        when(repository.usuarioApto(9L)).thenReturn(true);
        assertThrows(EntradaInvalidaException.class, () -> service.ligarAssistente("rodolfo", f));
        verify(repository, never()).ligarAssistente(anyString(), any());
    }

    @Test
    void ligarExigeAdmin() {
        when(autorizacao.exigir(Modulo.LUGIA, Acao.ADMIN)).thenThrow(new NegocioException("SEM_PERMISSAO", "sem permissão"));
        assertThrows(NegocioException.class, () -> service.ligarAssistente("rodolfo", new LugiaAssistenteForm()));
        verify(repository, never()).ligarAssistente(anyString(), any());
    }

    private static final class SaidaGravada implements LugiaSaida {
        final List<String> eventos = new ArrayList<>();

        @Override public void abrir() { eventos.add("abrir"); }
        @Override public void conversa(Long idConversa) { eventos.add("conversa:" + idConversa); }
        @Override public void texto(String delta) { eventos.add("texto:" + delta); }
        @Override public void ferramenta(String descricao) { eventos.add("ferramenta:" + descricao); }
        @Override public void provedor(String id, String modelo) { eventos.add("provedor:" + id + "/" + modelo); }
        @Override public void fim(String motivo) { eventos.add("fim:" + motivo); }
        @Override public void erro(String mensagem) { eventos.add("erro:" + mensagem); }
    }

    // SPEC-20 E07: as opções de não guardar e não treinar vão em cada pedido onde a API do provedor permite.

    private static LugiaProperties propriedadesProvedores(String coletaOpenrouter) {
        return new LugiaProperties("", "sk-openai", "", "", "gpt-5", "", 1, "", "", "", "", "", "", "gsk", "llama",
                "sk-or", "openrouter/free", "", "", "", "", "", coletaOpenrouter);
    }

    private static List<LugiaMensagemDto> historicoSimples() {
        LugiaParteDto parte = new LugiaParteDto();
        parte.setTipo(LugiaParteDto.TEXTO);
        parte.setTexto("Olá");
        LugiaMensagemDto mensagem = new LugiaMensagemDto();
        mensagem.setPapel(LugiaMensagemDto.USUARIO);
        mensagem.setPartes(Collections.singletonList(parte));
        return Collections.singletonList(mensagem);
    }

    @Test
    void openRouterNegaColetaDeDadosPorPadrao() {
        ObjectNode corpo = new LugiaOpenRouterProvider(propriedadesProvedores(null), new ObjectMapper())
                .corpo("openrouter/free", "sistema", historicoSimples());
        assertEquals("deny", corpo.path("provider").path("data_collection").asString());
        assertEquals("openrouter/free", corpo.path("model").asString());
        assertEquals("Olá", corpo.path("messages").path(1).path("content").asString());
    }

    @Test
    void openRouterSoPermiteColetaComAllowExplicito() {
        ObjectMapper json = new ObjectMapper();
        assertEquals("allow", new LugiaOpenRouterProvider(propriedadesProvedores(" ALLOW "), json)
                .corpo("m", "s", historicoSimples()).path("provider").path("data_collection").asString());
        assertEquals("deny", new LugiaOpenRouterProvider(propriedadesProvedores("talvez"), json)
                .corpo("m", "s", historicoSimples()).path("provider").path("data_collection").asString());
    }

    @Test
    void openAiNaoGuardaAResposta() {
        ObjectNode corpo = new LugiaOpenAiProvider(propriedadesProvedores(""), new ObjectMapper())
                .corpo("gpt-5", "sistema", historicoSimples());
        assertTrue(corpo.has("store"));
        assertFalse(corpo.path("store").asBoolean(true));
        assertEquals("sistema", corpo.path("instructions").asString());
    }

    @Test
    void provedorSemOpcaoPorPedidoNaoAcrescentaCampos() {
        ObjectNode corpo = new LugiaGroqProvider(propriedadesProvedores(""), new ObjectMapper())
                .corpo("llama", "sistema", historicoSimples());
        assertFalse(corpo.has("provider"));
        assertFalse(corpo.has("store"));
        assertTrue(corpo.path("stream_options").path("include_usage").asBoolean());
    }

    // ---------- SPEC-10 E02: provedor compatível só por configuração e lista fechada do OpenRouter ----------

    private static LugiaProperties propriedadesOpenRouter(String modelos) {
        return new LugiaProperties("", "", "", "", "", "", 1, "", "", "", "", "", "", "", "",
                "sk-or", modelos, "", "", "", "", "", "");
    }

    @Test
    void provedorDaListaApareceNosModelosComONomeDele() {
        LugiaProvedoresCompativeis registro = new LugiaProvedoresCompativeis("[{\"id\":\"exemplo\",\"nome\":\"Exemplo IA\","
                + "\"baseUrl\":\"https://api.exemplo.test/v1\",\"chave\":\"LUGIA_CHAVE_EXEMPLO\",\"modelos\":[\"modelo-a\"],\"gratuito\":true}]",
                v -> "sk-teste", new ObjectMapper());
        LugiaServiceImpl comLista = new LugiaServiceImpl(repository, autorizacao, Arrays.asList(claude, gemini), registro, agente,
                propriedades(""), blocoAssistente, relogio, tempoReal);
        LugiaModelosDto dto = comLista.modelos();
        assertTrue(dto.getModelos().stream().anyMatch(m -> "exemplo".equals(m.getProvedor()) && "modelo-a".equals(m.getId())
                && "Exemplo IA".equals(m.getNomeProvedor())));
        assertEquals("automatico", dto.getModelos().get(0).getId(), "gratuito da lista entra no Automático");
        assertEquals("exemplo", comLista.cadeiaAutomatico().get(0).chave().split(":")[0]);
    }

    @Test
    void modeloChinesSemListaNaoApareceEPedidoPorIdERecusadoSemChamar() {
        LugiaOpenRouterProvider openRouter = new LugiaOpenRouterProvider(propriedadesOpenRouter("deepseek/deepseek-chat-v3:free,openrouter/free"),
                new ObjectMapper(), "");
        LugiaServiceImpl comOpenRouter = new LugiaServiceImpl(repository, autorizacao, Arrays.asList(claude, openRouter), agente,
                propriedades(""), blocoAssistente, relogio, tempoReal);
        assertFalse(comOpenRouter.modelos().getModelos().stream().anyMatch(m -> m.getId().startsWith("deepseek/")));
        assertTrue(comOpenRouter.cadeiaAutomatico().stream().noneMatch(o -> o.chave().contains("deepseek")));
        LugiaChatForm pedido = chat("Oi");
        pedido.setModelo("deepseek/deepseek-chat-v3:free");
        assertThrows(EntradaInvalidaException.class, () -> comOpenRouter.conversar(pedido, saida));
        verify(repository, never()).criarConversa(anyLong(), anyString());
        assertTrue(saida.eventos.isEmpty(), "nada foi aberto nem enviado");
    }

    private static final ObjectMapper JSON = new ObjectMapper();
    private HttpServer servidorFalso;

    @AfterEach
    void pararServidorFalso() {
        if (servidorFalso != null) servidorFalso.stop(0);
    }

    private static final String UM = "[{\"id\":\"exemplo\",\"nome\":\"Exemplo IA\",\"baseUrl\":\"https://api.exemplo.test/v1/\","
            + "\"chave\":\"LUGIA_CHAVE_EXEMPLO\",\"modelos\":[\"modelo-a\",\" \",\"modelo-b\"],\"gratuito\":true,\"sede\":\"EUA\"}]";

    @Test
    void itemDaListaViraProvedorSemClasseNova() {
        LugiaProvedoresCompativeis registro = new LugiaProvedoresCompativeis(UM, v -> "LUGIA_CHAVE_EXEMPLO".equals(v) ? "sk-teste" : "", JSON);
        LugiaProvedorCompativel p = registro.provedores().get(0);
        assertEquals("exemplo", p.id());
        assertEquals("Exemplo IA", p.nome());
        assertEquals(List.of("modelo-a", "modelo-b"), p.modelos());
        assertTrue(p.disponivel());
        assertTrue(p.gratuito());
        assertFalse(p.leAnexos());
        assertEquals("EUA", p.sede());
    }

    @Test
    void semChaveNoAmbienteFicaIndisponivelEListaVaziaNaoCriaNada() {
        assertFalse(new LugiaProvedoresCompativeis(UM, v -> "", JSON).provedores().get(0).disponivel());
        assertTrue(new LugiaProvedoresCompativeis("", v -> "", JSON).provedores().isEmpty());
        assertTrue(new LugiaProvedoresCompativeis(null, v -> "", JSON).provedores().isEmpty());
    }

    @Test
    void configuracaoInvalidaDerrubaAPartidaDizendoItemECampo() {
        assertErro("item 1 (groq), campo id", UM.replace("\"exemplo\"", "\"groq\""));
        assertErro("item 2 (exemplo), campo id: repetido", "[" + UM.substring(1, UM.length() - 1) + "," + UM.substring(1));
        assertErro("campo baseUrl", UM.replace("https://api.exemplo.test", "http://api.exemplo.test"));
        assertErro("campo baseUrl", UM.replace("https://api.exemplo.test", "https://usuario@api.exemplo.test"));
        assertErro("campo chave", UM.replace("LUGIA_CHAVE_EXEMPLO", "ANTHROPIC_API_KEY"));
        assertErro("campo modelos", UM.replace("[\"modelo-a\",\" \",\"modelo-b\"]", "[]"));
        assertErro("campo nome", UM.replace("\"Exemplo IA\"", "\"\""));
        assertErro("não é um JSON válido", "[{");
        assertErro("precisa ser uma lista", "{}");
    }

    private void assertErro(String trecho, String configuracao) {
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> new LugiaProvedoresCompativeis(configuracao, v -> "", JSON));
        assertTrue(e.getMessage().contains(trecho), e.getMessage());
        assertFalse(e.getMessage().contains("sk-"), "a mensagem não leva chave");
    }

    @Test
    void conversaEmStreamingComServidorFalsoERepeteNo429() throws Exception {
        AtomicInteger pedidos = new AtomicInteger();
        List<String> corpos = Collections.synchronizedList(new ArrayList<>());
        servidorFalso = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidorFalso.createContext("/v1/chat/completions", troca -> {
            corpos.add(new String(troca.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            boolean primeiro = pedidos.incrementAndGet() == 1;
            byte[] resposta = (primeiro ? "{\"error\":\"limite\"}"
                    : "data: {\"choices\":[{\"delta\":{\"content\":\"Olá, \"}}]}\n\n"
                    + "data: {\"choices\":[{\"delta\":{\"content\":\"tudo certo.\"},\"finish_reason\":\"stop\"}]}\n\n"
                    + "data: {\"choices\":[],\"usage\":{\"prompt_tokens\":7,\"completion_tokens\":3}}\n\ndata: [DONE]\n\n").getBytes(StandardCharsets.UTF_8);
            troca.getResponseHeaders().add("Content-Type", primeiro ? "application/json" : "text/event-stream");
            if (primeiro) troca.getResponseHeaders().add("Retry-After", "1");
            troca.sendResponseHeaders(primeiro ? 429 : 200, resposta.length);
            try (OutputStream saida = troca.getResponseBody()) {
                saida.write(resposta);
            }
        });
        servidorFalso.start();
        String base = "http://127.0.0.1:" + servidorFalso.getAddress().getPort() + "/v1";
        LugiaProvedorCompativel p = new LugiaProvedorCompativel("exemplo", "Exemplo IA", base, "sk-teste", List.of("modelo-a"), false, true, "EUA", JSON);

        StringBuilder transmitido = new StringBuilder();
        LugiaResposta r = p.conversar("modelo-a", "sistema", historicoSimples(), transmitido::append);

        assertEquals(2, pedidos.get(), "o 429 é repetido");
        assertEquals("Olá, tudo certo.", transmitido.toString());
        assertEquals("Olá, tudo certo.", r.getTexto());
        assertEquals("stop", r.getMotivo());
        assertEquals("modelo-a", JSON.readTree(corpos.get(1)).path("model").asString());
        assertTrue(JSON.readTree(corpos.get(1)).path("stream").asBoolean());
    }

    @Test
    void openRouterComListaFechadaMandaOnlyESemFallback() {
        LugiaOpenRouterProvider p = new LugiaOpenRouterProvider(propriedadesOpenRouter("qwen/qwen3-coder:free,openrouter/free"), JSON,
                "{\"qwen/qwen3-coder:free\":[\"provedor-a/us\",\" \",\"provedor-b/eu\"]}");
        ObjectNode corpo = p.corpo("qwen/qwen3-coder:free", "s", historicoSimples());
        assertEquals("deny", corpo.path("provider").path("data_collection").asString());
        assertEquals("provedor-a/us", corpo.path("provider").path("only").path(0).asString());
        assertEquals(2, corpo.path("provider").path("only").size());
        assertFalse(corpo.path("provider").path("allow_fallbacks").asBoolean(true));
        assertTrue(corpo.path("provider").has("allow_fallbacks"));
        ObjectNode semLista = p.corpo("openrouter/free", "s", historicoSimples());
        assertFalse(semLista.path("provider").has("only"), "os modelos de hoje continuam como estão");
        assertFalse(semLista.path("provider").has("allow_fallbacks"));
        assertEquals(List.of("qwen/qwen3-coder:free", "openrouter/free"), p.modelos());
    }

    @Test
    void modeloChinesSemListaSomeDosModelos() {
        LugiaOpenRouterProvider p = new LugiaOpenRouterProvider(
                propriedadesOpenRouter("tngtech/DeepSeek-R1T-Chimera:free,deepseek/deepseek-chat-v3:free,qwen/qwen3-coder:free,moonshotai/kimi-k2:free,z-ai/glm-4.5-air:free,meta-llama/llama-3.3-70b-instruct:free,openrouter/free"),
                JSON, "{\"qwen/qwen3-coder:free\":[]}");
        assertEquals(List.of("meta-llama/llama-3.3-70b-instruct:free", "openrouter/free"), p.modelos(),
                "lista vazia conta como sem lista, e derivado de outra empresa também é filtrado");
    }

    @Test
    void listaDeEndpointsInvalidaDerrubaAPartida() {
        assertThrows(IllegalStateException.class, () -> new LugiaOpenRouterProvider(propriedadesOpenRouter("openrouter/free"), JSON, "[]"));
        assertThrows(IllegalStateException.class, () -> new LugiaOpenRouterProvider(propriedadesOpenRouter("openrouter/free"), JSON, "{\"m\":\"x\"}"));
        assertThrows(IllegalStateException.class, () -> new LugiaOpenRouterProvider(propriedadesOpenRouter("openrouter/free"), JSON, "{"));
    }


    // ---------- SPEC-10 E03: regra de dados por provedor ----------

    private static LugiaIaProvider semDadosPessoais(String id, String modelo) {
        LugiaIaProvider p = gratuito(id, id, false, modelo);
        when(p.aceitaDadosPessoais(any())).thenReturn(false);
        return p;
    }

    private LugiaConversaDto conversaExistente(Boolean dadoSensivel, LugiaMensagemDto... mensagens) {
        LugiaConversaDto conversa = new LugiaConversaDto();
        conversa.setId(5L);
        conversa.setTitulo("Anterior");
        conversa.setDadoSensivel(dadoSensivel);
        when(repository.buscarConversa(7L, 5L)).thenReturn(Optional.of(conversa));
        when(repository.mensagens(5L)).thenReturn(new ArrayList<>(Arrays.asList(mensagens)));
        return conversa;
    }

    private static LugiaMensagemDto comAnexo() {
        LugiaParteDto imagem = new LugiaParteDto();
        imagem.setTipo("imagem");
        imagem.setNome("print.png");
        return new LugiaMensagemDto("usuario", null, Arrays.asList(imagem, LugiaParteDto.texto("Veja")), null);
    }

    @Test
    void conversaNovaSemAnexoEForaDosCadernosUsaProvedorSemDadosPessoais() {
        LugiaIaProvider aberto = semDadosPessoais("exemplo", "modelo-a");
        responde(aberto, "Oi");
        LugiaChatForm form = chat("Bom dia");
        form.setModelo("modelo-a");

        comGratuitos("", aberto).conversar(form, saida);

        verify(aberto).conversar(eq("modelo-a"), anyString(), anyList(), any());
        verify(repository, never()).marcarDadoSensivel(anyLong());
    }

    @Test
    void anexoNaMensagemAtualRecusaProvedorSemDadosPessoaisEMarcaNada() {
        LugiaIaProvider aberto = semDadosPessoais("exemplo", "modelo-a");
        LugiaChatForm form = chat("O que é isto?");
        form.setModelo("modelo-a");
        form.getAnexos().add(anexo("image/png", "AAAA"));

        EntradaInvalidaException e = assertThrows(EntradaInvalidaException.class, () -> comGratuitos("", aberto).conversar(form, saida));
        assertTrue(e.getMessage().contains("conversa nova"));
        verify(aberto, never()).conversar(anyString(), anyString(), anyList(), any());
        verify(repository, never()).criarConversa(anyLong(), anyString());
        assertTrue(saida.eventos.isEmpty());
    }

    @Test
    void anexoEmMensagemAnteriorTiraOProvedorDaCadeiaEMarcaAConversa() {
        LugiaIaProvider aberto = semDadosPessoais("exemplo", "modelo-a");
        LugiaIaProvider groq = gratuito("groq", "Groq", false, "gpt-oss-120b");
        responde(groq, "Certo");
        conversaExistente(null, comAnexo(), new LugiaMensagemDto("assistente", "gemini", Collections.singletonList(LugiaParteDto.texto("Ok")), null));
        LugiaChatForm form = automatico("E agora?");
        form.setIdConversa(5L);
        LugiaServiceImpl comAberto = comGratuitos("", aberto, groq);

        assertEquals("exemplo", comAberto.cadeiaAutomatico().get(0).provedor.id(), "fora de conversa sensível ele vem primeiro");
        comAberto.conversar(form, saida);

        verify(aberto, never()).conversar(anyString(), anyString(), anyList(), any());
        verify(groq).conversar(eq("gpt-oss-120b"), anyString(), anyList(), any());
        verify(repository).marcarDadoSensivel(5L);
    }

    @Test
    void conversaJaMarcadaRecusaATrocaMesmoSemAnexoNaTela() {
        LugiaIaProvider aberto = semDadosPessoais("exemplo", "modelo-a");
        conversaExistente(true, new LugiaMensagemDto("usuario", null, Collections.singletonList(LugiaParteDto.texto("Oi")), null));
        LugiaChatForm form = chat("Troca de modelo");
        form.setIdConversa(5L);
        form.setModelo("modelo-a");

        assertThrows(EntradaInvalidaException.class, () -> comGratuitos("", aberto).conversar(form, saida));
        verify(repository, never()).adicionarMensagem(anyLong(), any(), any(), any(), any());
        verify(repository, never()).marcarDadoSensivel(anyLong());
    }

    @Test
    void chatDosCadernosContaComoSensivelEMarcaAConversaNova() {
        LugiaIaProvider aberto = semDadosPessoais("exemplo", "modelo-a");
        LugiaIaProvider groq = gratuito("groq", "Groq", false, "gpt-oss-120b");
        responde(groq, "Achei");
        when(blocoAssistente.contexto(anyString(), any(), any())).thenReturn("[cadernos]");
        LugiaChatForm form = automatico("O que anotei?");
        form.setContexto("cadernos");

        comGratuitos("", aberto, groq).conversar(form, saida);

        verify(aberto, never()).conversar(anyString(), anyString(), anyList(), any());
        verify(repository).marcarDadoSensivel(30L);
        LugiaChatForm explicito = chat("E isto?");
        explicito.setContexto("cadernos");
        explicito.setModelo("modelo-a");
        assertThrows(EntradaInvalidaException.class, () -> comGratuitos("", aberto, groq).conversar(explicito, new SaidaGravada()));
    }

    @Test
    void semNenhumaIaQueRecebaDadosPessoaisOAutomaticoRecusa() {
        LugiaIaProvider aberto = semDadosPessoais("exemplo", "modelo-a");
        LugiaChatForm form = automatico("Veja o print");
        form.getAnexos().add(anexo("image/png", "AAAA"));

        assertThrows(EntradaInvalidaException.class, () -> comGratuitos("", aberto).conversar(form, saida));
        verify(repository, never()).criarConversa(anyLong(), anyString());
    }

    @Test
    void modoAgenteNaoPassaPelaRegraDeDados() {
        logado(Acao.ADMIN);
        when(agente.disponivel()).thenReturn(true);
        when(agente.criarSessao(anyString())).thenReturn("sessao-1");
        when(agente.executar(anyString(), anyList(), any())).thenReturn(new LugiaResposta("feito", null, "end_turn", null, null));
        LugiaChatForm form = chat("Rode os testes");
        form.setModo("agente");
        form.getAnexos().add(anexo("image/png", "AAAA"));

        comGratuitos("", semDadosPessoais("exemplo", "modelo-a")).conversar(form, saida);

        verify(agente).executar(eq("sessao-1"), anyList(), any());
        verify(repository, never()).marcarDadoSensivel(anyLong());
    }

    @Test
    void modelosDizemQuemRecebeDadosPessoais() {
        LugiaOpenRouterProvider openRouter = new LugiaOpenRouterProvider(
                propriedadesOpenRouter("qwen/qwen3-coder:free,meta-llama/llama-3.3-70b-instruct:free,openrouter/free"), new ObjectMapper(),
                "{\"qwen/qwen3-coder:free\":[\"provedor-a/us\"]}");
        LugiaProvedoresCompativeis registro = new LugiaProvedoresCompativeis("[{\"id\":\"exemplo\",\"nome\":\"Exemplo IA\","
                + "\"baseUrl\":\"https://api.exemplo.test/v1\",\"chave\":\"LUGIA_CHAVE_EXEMPLO\",\"modelos\":[\"modelo-a\"]},"
                + "{\"id\":\"outro\",\"nome\":\"Outro\",\"baseUrl\":\"https://api.outro.test/v1\",\"chave\":\"LUGIA_CHAVE_OUTRO\","
                + "\"modelos\":[\"modelo-b\"],\"dadosPessoais\":\"sim\"}]", v -> "sk-teste", new ObjectMapper());
        LugiaServiceImpl comTodos = new LugiaServiceImpl(repository, autorizacao, Arrays.asList(claude, openRouter), registro, agente,
                propriedades(""), blocoAssistente, relogio, tempoReal);
        Map<String, Boolean> recebe = new java.util.HashMap<>();
        comTodos.modelos().getModelos().forEach(m -> recebe.put(m.getId(), m.isDadosPessoais()));

        assertEquals(Boolean.TRUE, recebe.get("claude-opus-5-5"));
        assertEquals(Boolean.FALSE, recebe.get("qwen/qwen3-coder:free"), "modelo chinês, mesmo com lista fechada");
        assertEquals(Boolean.TRUE, recebe.get("meta-llama/llama-3.3-70b-instruct:free"));
        assertEquals(Boolean.FALSE, recebe.get("openrouter/free"), "o roteador pode cair num modelo chinês");
        assertEquals(Boolean.FALSE, recebe.get("modelo-a"), "da configuração, sem a marca, não recebe");
        assertEquals(Boolean.TRUE, recebe.get("modelo-b"));
        assertThrows(IllegalStateException.class, () -> new LugiaProvedoresCompativeis(UM.replace("\"sede\"", "\"dadosPessoais\":\"talvez\",\"sede\""),
                v -> "", new ObjectMapper()));
    }
}
