package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.BlocoCadernoDto;
import br.com.nord_tool_backend.dto.BlocoPaginaDto;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.exception.NegocioException;
import br.com.nord_tool_backend.form.BlocoCadernoForm;
import br.com.nord_tool_backend.form.BlocoConteudoForm;
import br.com.nord_tool_backend.form.BlocoPaginaForm;
import br.com.nord_tool_backend.repository.BlocoNotasRepository;
import br.com.nord_tool_backend.repository.CompartilhamentoRepository;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.service.BlocoVersaoGuardaService;
import br.com.nord_tool_backend.service.compartilhamento.NivelArquivo;
import br.com.nord_tool_backend.service.compartilhamento.RecursoCompartilhado;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.BlocoNotasService;
import br.com.nord_tool_backend.storage.ArmazenamentoService;
import br.com.nord_tool_backend.storage.ArquivoConteudo;
import br.com.nord_tool_backend.storage.ArquivoDownload;
import br.com.nord_tool_backend.storage.ArquivoValidador;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Bloco de notas: cada pessoa vê e altera os próprios cadernos e os que foram compartilhados com ela (compartilhamento
 * v1: VER abre e exporta; EDITAR muda o conteúdo; renomear, excluir e compartilhar são só do dono). Sem acesso, 404. O desenho de cada página
 * é o JSON do editor; o servidor confere só que é um objeto com a lista "itens" e o tamanho.
 */
@Service
@RequiredArgsConstructor
public class BlocoNotasServiceImpl implements BlocoNotasService {

    static final int MAX_CADERNOS = 200;
    static final int MAX_PAGINAS = 500;
    static final int MAX_CONTEUDO = 3_000_000;
    static final int LARGURA_A4 = 794;
    static final int ALTURA_A4 = 1123;
    static final String PDF = "PDF";
    static final Set<String> FUNDOS = new HashSet<>(Arrays.asList("BRANCO", "PAUTADO", "QUADRICULADO", "PONTILHADO"));
    static final String VAZIO = "{\"itens\":[]}";
    static final String MSG_CONFLITO = "A página mudou em outro aparelho. Recarregue para ver a versão mais nova.";

    private final BlocoNotasRepository repository;
    private final AutorizacaoService autorizacao;
    private final ArmazenamentoService armazenamento;
    private final ObjectMapper mapper;
    private final CompartilhamentoRepository compartilhamentos;
    private final BlocoVersaoGuardaService versoes;

    // ---------- cadernos ----------

    @Override
    @Transactional(readOnly = true)
    public List<BlocoCadernoDto> cadernos() {
        return repository.cadernos(eu().getId());
    }

    @Override
    @Transactional(readOnly = true)
    public List<BlocoCadernoDto> cadernosCompartilhados() {
        return repository.cadernosCompartilhados(eu().getId());
    }

    @Override
    @Transactional(readOnly = true)
    public BlocoCadernoDto abrir(Long id) {
        Acesso a = acesso(id, eu(), NivelArquivo.VER);
        return comPaginas(a.caderno(), a.dono());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BlocoCadernoDto criar(BlocoCadernoForm form) {
        UsuarioAutenticado u = euEditando();
        if (repository.contarCadernos(u.getId()) >= MAX_CADERNOS) {
            throw new NegocioException("Você chegou ao limite de " + MAX_CADERNOS + " cadernos. Exclua algum para criar outro.");
        }
        Long id = repository.inserirCaderno(u.getId(), form.getNmTitulo().trim(), cor(form.getCdCor()));
        repository.inserirPagina(id, 1, fundo(form.getCdFundo()), LARGURA_A4, ALTURA_A4, null, VAZIO);
        return comPaginas(comDono(caderno(id, u.getId())), u.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BlocoCadernoDto alterar(Long id, BlocoCadernoForm form) {
        UsuarioAutenticado u = euEditando();
        if (form.getNrVersao() == null) throw new EntradaInvalidaException("Informe a versão (nrVersao)");
        acesso(id, u, NivelArquivo.DONO);
        if (repository.alterarCaderno(id, u.getId(), form.getNmTitulo().trim(), cor(form.getCdCor()), form.getNrVersao()) == 0) {
            throw new ConflitoException("O caderno mudou em outro aparelho. Recarregue e tente de novo.");
        }
        return comDono(caderno(id, u.getId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void excluir(Long id) {
        UsuarioAutenticado u = euEditando();
        acesso(id, u, NivelArquivo.DONO);
        List<Long> arquivos = repository.arquivosDoCaderno(id);
        // RN-09: excluir o arquivo apaga os compartilhamentos.
        compartilhamentos.removerDoRecurso(RecursoCompartilhado.CADERNO.name(), id);
        versoes.apagar(BlocoVersaoGuardaService.DOCUMENTO_CADERNO, id);
        repository.excluirCaderno(id, u.getId());
        arquivos.forEach(armazenamento::apagar);
    }

    // ---------- páginas ----------

    @Override
    @Transactional(readOnly = true)
    public BlocoPaginaDto pagina(Long id) {
        Long dono = acessoDaPagina(id, eu(), NivelArquivo.VER).dono();
        BlocoPaginaDto p = paginaDoDono(id, dono);
        p.setConteudo(ler(repository.conteudo(id, dono).orElse(VAZIO)));
        return p;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BlocoPaginaDto novaPagina(Long idCaderno, BlocoPaginaForm form) {
        Long dono = acesso(idCaderno, euEditando(), NivelArquivo.EDITAR).dono();
        List<BlocoPaginaDto> paginas = cabeNaoMais(idCaderno, dono);
        int ordem = posicao(form.getNrPosicao(), paginas.size());
        Long id;
        if (form.getIdCopiarDe() != null) {
            BlocoPaginaDto origem = paginaDoDono(form.getIdCopiarDe(), dono);
            if (!idCaderno.equals(origem.getIdCaderno())) throw new EntradaInvalidaException("A página copiada é de outro caderno");
            // O fundo de PDF é copiado: apagar uma das páginas não pode tirar o fundo da outra.
            Long arquivo = null;
            if (origem.getIdArquivoFundo() != null) {
                ArquivoConteudo c = armazenamento.abrir(origem.getIdArquivoFundo());
                arquivo = armazenamento.salvar(c.getNome(), c.getContentType(), c.getBytes());
            }
            id = repository.inserirPagina(idCaderno, ordem, origem.getCdFundo(), origem.getNrLargura(), origem.getNrAltura(), arquivo,
                    repository.conteudo(origem.getId(), dono).orElse(VAZIO));
            if (origem.getIdPdf() != null) repository.ligarPdf(id, origem.getIdPdf(), origem.getNrPaginaPdf());
            int giro = origem.getNrRotacao() == null ? 0 : origem.getNrRotacao();
            if (giro != 0) repository.girarPagina(id, giro, origem.getNrLargura(), origem.getNrAltura());
        } else {
            int largura = form.getNrLargura() == null ? LARGURA_A4 : form.getNrLargura();
            int altura = form.getNrAltura() == null ? ALTURA_A4 : form.getNrAltura();
            id = repository.inserirPagina(idCaderno, ordem, fundo(form.getCdFundo()), largura, altura, null, VAZIO);
        }
        repository.tocarCaderno(idCaderno);
        return paginaDoDono(id, dono);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BlocoPaginaDto paginaDePdf(Long idCaderno, Integer posicao, int largura, int altura, String nome, byte[] bytes) {
        return paginaDePdf(idCaderno, posicao, largura, altura, nome, bytes, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BlocoPaginaDto paginaDePdf(Long idCaderno, Integer posicao, int largura, int altura, String nome, byte[] bytes, Long idPdf, Integer nrPagina) {
        Long dono = acesso(idCaderno, euEditando(), NivelArquivo.EDITAR).dono();
        if (idPdf != null) {
            repository.arquivoDoPdf(idPdf, dono, idCaderno).orElseThrow(() -> new EntradaInvalidaException("O PDF não é deste caderno"));
            if (nrPagina == null || nrPagina < 1) throw new EntradaInvalidaException("Informe a página do PDF");
        }
        if (largura < 100 || largura > 4000 || altura < 100 || altura > 4000) throw new EntradaInvalidaException("Tamanho de página inválido");
        List<BlocoPaginaDto> paginas = cabeNaoMais(idCaderno, dono);
        String tipo = ArquivoValidador.validarImagem(nome, bytes);
        Long arquivo = armazenamento.salvar(nome, tipo, bytes);
        Long id = repository.inserirPagina(idCaderno, posicao(posicao, paginas.size()), PDF, largura, altura, arquivo, VAZIO);
        if (idPdf != null) repository.ligarPdf(id, idPdf, nrPagina);
        repository.tocarCaderno(idCaderno);
        return paginaDoDono(id, dono);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BlocoPaginaDto salvar(Long idPagina, BlocoConteudoForm form) {
        Long dono = acessoDaPagina(idPagina, euEditando(), NivelArquivo.EDITAR).dono();
        BlocoPaginaDto p = paginaDoDono(idPagina, dono);
        JsonNode c = form.getConteudo();
        if (c == null || !c.isObject() || !c.path("itens").isArray()) throw new EntradaInvalidaException("Conteúdo da página inválido");
        String texto;
        try {
            texto = mapper.writeValueAsString(c);
        } catch (JsonProcessingException e) {
            throw new EntradaInvalidaException("Conteúdo da página inválido", e);
        }
        if (texto.length() > MAX_CONTEUDO) {
            throw new NegocioException("A página ficou grande demais. Continue numa página nova.");
        }
        // Página de PDF continua PDF; as outras trocam entre os fundos de papel.
        String fundo = PDF;
        if (p.getIdArquivoFundo() == null) fundo = form.getCdFundo() == null ? p.getCdFundo() : fundo(form.getCdFundo());
        if (repository.salvarConteudo(idPagina, texto, fundo, form.getNrVersao()) == 0) throw new ConflitoException(MSG_CONFLITO);
        girarSePreciso(p, form.getNrRotacao());
        repository.tocarCaderno(p.getIdCaderno());
        return paginaDoDono(idPagina, dono);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BlocoCadernoDto reordenar(Long idCaderno, List<Long> ids) {
        Acesso a = acesso(idCaderno, euEditando(), NivelArquivo.EDITAR);
        BlocoCadernoDto c = a.caderno();
        Set<Long> atuais = repository.paginas(idCaderno, a.dono()).stream().map(BlocoPaginaDto::getId).collect(Collectors.toSet());
        if (ids.size() != atuais.size() || !new HashSet<>(ids).equals(atuais)) {
            throw new EntradaInvalidaException("A lista deve ter todas as páginas do caderno, uma vez cada");
        }
        repository.reordenar(idCaderno, ids);
        repository.tocarCaderno(idCaderno);
        return comPaginas(c, a.dono());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BlocoCadernoDto excluirPagina(Long idPagina) {
        Acesso a = acessoDaPagina(idPagina, euEditando(), NivelArquivo.EDITAR);
        BlocoPaginaDto p = paginaDoDono(idPagina, a.dono());
        List<BlocoPaginaDto> paginas = repository.paginas(p.getIdCaderno(), a.dono());
        if (paginas.size() <= 1) throw new NegocioException("O caderno precisa de pelo menos uma página");
        repository.excluirPagina(idPagina);
        // Renumera as que ficaram (1, 2, 3…) para as posições baterem com a tela.
        repository.reordenar(p.getIdCaderno(), paginas.stream().map(BlocoPaginaDto::getId).filter(id -> !id.equals(idPagina)).collect(Collectors.toList()));
        if (p.getIdArquivoFundo() != null) armazenamento.apagar(p.getIdArquivoFundo());
        repository.tocarCaderno(p.getIdCaderno());
        return comPaginas(a.caderno(), a.dono());
    }

    // ---------- v2: documento de texto ----------

    static final int MAX_DOCUMENTO = 2_000_000;
    /** Defesa a mais (o app já limpa o HTML): nada que execute código entra no documento. */
    /** Tags que nunca entram no documento. */
    static final java.util.regex.Pattern TAG_PROIBIDA = java.util.regex.Pattern.compile(
            "<\\s*/?\\s*(script|iframe|object|embed|link|meta|style|form|input|svg|math)\\b", java.util.regex.Pattern.CASE_INSENSITIVE);
    /** Uma tag inteira, com os atributos entre aspas (um "&gt;" dentro das aspas não fecha a tag). */
    static final java.util.regex.Pattern TAG = java.util.regex.Pattern.compile("<[a-zA-Z!/][^>\"']*(?:(?:\"[^\"]*\"|'[^']*')[^>\"']*)*>?");
    /** Dentro de uma tag: evento (onclick=) ou endereço que roda código. */
    static final java.util.regex.Pattern ATRIBUTO_PERIGOSO = java.util.regex.Pattern.compile(
            "[\\s\"'/]on[a-z]+\\s*=|javascript:|vbscript:|data:text/html", java.util.regex.Pattern.CASE_INSENSITIVE);

    /**
     * Conteúdo perigoso no HTML do documento. Eventos, {@code javascript:} e {@code data:text/html} só contam dentro de
     * uma tag: no texto (que o navegador já escapa) são palavras comuns, como "modo online = sim", e recusar o
     * salvamento por elas deixava o texto só na tela (compartilhamento v2).
     */
    static boolean perigoso(String html) {
        if (html == null || html.isEmpty()) return false;
        if (TAG_PROIBIDA.matcher(html).find()) return true;
        java.util.regex.Matcher tags = TAG.matcher(html);
        while (tags.find()) {
            if (ATRIBUTO_PERIGOSO.matcher(tags.group()).find()) return true;
        }
        return false;
    }

    @Override
    @Transactional(readOnly = true)
    public br.com.nord_tool_backend.dto.BlocoDocumentoDto documento(Long idCaderno) {
        Long dono = acesso(idCaderno, eu(), NivelArquivo.VER).dono();
        return repository.documento(idCaderno, dono).orElseThrow(() -> new NaoEncontradoException("Caderno não encontrado"));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public br.com.nord_tool_backend.dto.BlocoDocumentoDto salvarDocumento(Long idCaderno, br.com.nord_tool_backend.form.BlocoDocumentoForm form) {
        UsuarioAutenticado u = euEditando();
        Long dono = acesso(idCaderno, u, NivelArquivo.EDITAR).dono();
        String html = form.getHtml();
        if (html.length() > MAX_DOCUMENTO) throw new NegocioException("O documento ficou grande demais (até 2 MB de texto).");
        if (perigoso(html)) throw new EntradaInvalidaException("O documento tem conteúdo que não é permitido");
        // Compartilhamento v2: guarda o texto que vai ser substituído (nada se perde quando alguém salva por cima).
        repository.documento(idCaderno, dono).filter(atual -> java.util.Objects.equals(atual.getNrVersao(), form.getNrVersao()))
                .ifPresent(atual -> versoes.antesDeSalvar(BlocoVersaoGuardaService.DOCUMENTO_CADERNO, idCaderno, atual.getNrVersao(),
                        atual.getHtml(), html, u, VERSOES_DOCUMENTO));
        if (repository.salvarDocumento(idCaderno, dono, html, form.getNrVersao()) == 0) {
            throw new ConflitoException("O documento mudou em outro aparelho. Recarregue para ver a versão mais nova.");
        }
        return documento(idCaderno);
    }

    // ---------- v2: PDF original ----------

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long enviarPdf(Long idCaderno, String nome, byte[] bytes) {
        acesso(idCaderno, euEditando(), NivelArquivo.EDITAR);
        String tipo = ArquivoValidador.validarPdf(nome, bytes);
        return repository.inserirPdf(idCaderno, armazenamento.salvar(nome, tipo, bytes));
    }

    @Override
    @Transactional(readOnly = true)
    public ArquivoDownload baixarPdf(Long idPdf) {
        UsuarioAutenticado u = eu();
        Long dono = repository.arquivoDoPdf(idPdf, u.getId(), null).isPresent() ? u.getId()
                : repository.cadernoDoPdf(idPdf).map(c -> acessoOuNada(c, u)).orElse(null);
        Long arquivo = (dono == null ? Optional.<Long>empty() : repository.arquivoDoPdf(idPdf, dono, null))
                .orElseThrow(() -> new NaoEncontradoException("PDF não encontrado"));
        return new ArquivoDownload(armazenamento.abrir(arquivo), arquivo);
    }

    // ---------- imagens ----------

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long imagem(Long idCaderno, String nome, byte[] bytes) {
        acesso(idCaderno, euEditando(), NivelArquivo.EDITAR);
        String tipo = ArquivoValidador.validarImagem(nome, bytes);
        return repository.inserirImagem(idCaderno, armazenamento.salvar(nome, tipo, bytes));
    }

    @Override
    @Transactional(readOnly = true)
    public ArquivoDownload baixarImagem(Long idImagem) {
        UsuarioAutenticado u = eu();
        Long dono = repository.arquivoDaImagem(idImagem, u.getId()).isPresent() ? u.getId()
                : repository.cadernoDaImagem(idImagem).map(c -> acessoOuNada(c, u)).orElse(null);
        Long arquivo = (dono == null ? Optional.<Long>empty() : repository.arquivoDaImagem(idImagem, dono))
                .orElseThrow(() -> new NaoEncontradoException("Imagem não encontrada"));
        return new ArquivoDownload(armazenamento.abrir(arquivo), arquivo);
    }

    @Override
    @Transactional(readOnly = true)
    public ArquivoDownload baixarFundo(Long idPagina) {
        BlocoPaginaDto p = paginaDoDono(idPagina, acessoDaPagina(idPagina, eu(), NivelArquivo.VER).dono());
        if (p.getIdArquivoFundo() == null) throw new NaoEncontradoException("A página não tem fundo de PDF");
        return new ArquivoDownload(armazenamento.abrir(p.getIdArquivoFundo()), p.getIdArquivoFundo());
    }

    // ---------- apoio ----------

    /** v2: guarda o giro novo; 90° ou 270° de diferença trocam largura e altura. */
    private void girarSePreciso(BlocoPaginaDto p, Integer nova) {
        if (nova == null) return;
        if (nova != 0 && nova != 90 && nova != 180 && nova != 270) throw new EntradaInvalidaException("Giro inválido (use 0, 90, 180 ou 270)");
        int atual = p.getNrRotacao() == null ? 0 : p.getNrRotacao();
        if (nova == atual) return;
        boolean troca = Math.abs(nova - atual) % 180 == 90;
        repository.girarPagina(p.getId(), nova, troca ? p.getNrAltura() : p.getNrLargura(), troca ? p.getNrLargura() : p.getNrAltura());
    }

    /** Ver: o módulo BLOCO_NOTAS com LEITURA. */
    private UsuarioAutenticado eu() {
        return autorizacao.exigir(Modulo.BLOCO_NOTAS, Acao.LEITURA);
    }

    /** Criar, alterar e excluir: o módulo BLOCO_NOTAS com ESCRITA. */
    private UsuarioAutenticado euEditando() {
        return autorizacao.exigir(Modulo.BLOCO_NOTAS, Acao.ESCRITA);
    }

    /** Caderno acessível, o dono (as consultas filtram por ele) e o nível de quem está pedindo. */
    static final class Acesso {
        private final BlocoCadernoDto caderno;
        private final Long dono;
        private final NivelArquivo nivel;

        Acesso(BlocoCadernoDto caderno, Long dono, NivelArquivo nivel) {
            this.caderno = caderno;
            this.dono = dono;
            this.nivel = nivel;
        }

        BlocoCadernoDto caderno() { return caderno; }

        Long dono() { return dono; }

        NivelArquivo nivel() { return nivel; }
    }

    /** Compartilhamento v2: versões anteriores do documento guardadas por caderno. */
    static final int VERSOES_DOCUMENTO = 40;

    static final String MSG_SO_VER = "Você pode ver este caderno, mas não editar. Peça para o dono liberar a edição.";
    static final String MSG_SO_DONO = "Só o dono do caderno pode renomear, excluir ou compartilhar";

    /**
     * Dono: o caminho de sempre (o caderno é achado pelo dono). Outra pessoa: precisa de compartilhamento com o nível
     * exigido; sem acesso nenhum, 404 (não revela que o caderno existe); com acesso menor, 403.
     */
    private Acesso acesso(Long idCaderno, UsuarioAutenticado u, NivelArquivo exigido) {
        Optional<BlocoCadernoDto> meu = repository.caderno(idCaderno, u.getId());
        if (meu.isPresent()) return new Acesso(comDono(meu.get()), u.getId(), NivelArquivo.DONO);
        Long dono = repository.donoDoCaderno(idCaderno).orElseThrow(() -> new NaoEncontradoException("Caderno não encontrado"));
        NivelArquivo nivel = compartilhamentos.nivel(RecursoCompartilhado.CADERNO.name(), idCaderno, u.getId())
                .map(NivelArquivo::compartilhavel).orElseThrow(() -> new NaoEncontradoException("Caderno não encontrado"));
        if (!nivel.atende(exigido)) throw new AcessoNegadoException(exigido == NivelArquivo.DONO ? MSG_SO_DONO : MSG_SO_VER);
        BlocoCadernoDto c = caderno(idCaderno, dono);
        c.setFlProprio(false);
        c.setCdNivel(nivel.name());
        c.setNmDono(compartilhamentos.nomeDoUsuario(dono).orElse(null));
        return new Acesso(c, dono, nivel);
    }

    private Acesso acessoDaPagina(Long idPagina, UsuarioAutenticado u, NivelArquivo exigido) {
        Optional<BlocoPaginaDto> minha = repository.pagina(idPagina, u.getId());
        Long idCaderno = minha.map(BlocoPaginaDto::getIdCaderno)
                .orElseGet(() -> repository.cadernoDaPagina(idPagina).orElseThrow(() -> new NaoEncontradoException("Página não encontrada")));
        try {
            return acesso(idCaderno, u, exigido);
        } catch (NaoEncontradoException e) {
            throw new NaoEncontradoException("Página não encontrada");
        }
    }

    /** Dono do caderno se a pessoa pode ver; senão nulo (imagens e PDFs respondem 404). */
    private Long acessoOuNada(Long idCaderno, UsuarioAutenticado u) {
        try {
            return acesso(idCaderno, u, NivelArquivo.VER).dono();
        } catch (NaoEncontradoException | AcessoNegadoException e) {
            return null;
        }
    }

    private static BlocoCadernoDto comDono(BlocoCadernoDto c) {
        c.setFlProprio(true);
        c.setCdNivel(NivelArquivo.DONO.name());
        return c;
    }

    private BlocoCadernoDto caderno(Long id, Long dono) {
        return repository.caderno(id, dono).orElseThrow(() -> new NaoEncontradoException("Caderno não encontrado"));
    }

    private BlocoPaginaDto paginaDoDono(Long id, Long dono) {
        return repository.pagina(id, dono).orElseThrow(() -> new NaoEncontradoException("Página não encontrada"));
    }

    private BlocoCadernoDto comPaginas(BlocoCadernoDto c, Long dono) {
        c.setPaginas(repository.paginas(c.getId(), dono));
        return c;
    }

    private List<BlocoPaginaDto> cabeNaoMais(Long idCaderno, Long dono) {
        List<BlocoPaginaDto> paginas = repository.paginas(idCaderno, dono);
        if (paginas.size() >= MAX_PAGINAS) throw new NegocioException("O caderno chegou ao limite de " + MAX_PAGINAS + " páginas. Comece outro caderno.");
        return paginas;
    }

    /** Posição pedida (1 = primeira) limitada ao fim; vazia = no fim. */
    static int posicao(Integer pedida, int total) {
        return pedida == null ? total + 1 : Math.max(1, Math.min(pedida, total + 1));
    }

    static String fundo(String f) {
        if (f == null || f.trim().isEmpty()) return "PAUTADO";
        String v = f.trim().toUpperCase();
        if (!FUNDOS.contains(v)) throw new EntradaInvalidaException("Fundo de página inválido");
        return v;
    }

    static String cor(String c) {
        return c == null || c.trim().isEmpty() ? "#2563eb" : c.trim().toLowerCase();
    }

    private JsonNode ler(String texto) {
        try {
            return mapper.readTree(texto);
        } catch (JsonProcessingException e) {
            return mapper.createObjectNode().set("itens", mapper.createArrayNode());
        }
    }
}
