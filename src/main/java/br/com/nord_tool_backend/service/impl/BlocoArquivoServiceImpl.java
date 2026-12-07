package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.BlocoArquivoDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.exception.NegocioException;
import br.com.nord_tool_backend.form.BlocoArquivoForm;
import br.com.nord_tool_backend.repository.BlocoArquivoRepository;
import br.com.nord_tool_backend.repository.CompartilhamentoRepository;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.BlocoArquivoService;
import br.com.nord_tool_backend.service.BlocoVersaoGuardaService;
import br.com.nord_tool_backend.service.compartilhamento.NivelArquivo;
import br.com.nord_tool_backend.service.compartilhamento.RecursoCompartilhado;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

/**
 * Planilhas (estilo Google Sheets) e documentos (estilo Word) avulsos do bloco de notas. Cada pessoa vê os seus e,
 * desde a v2 do compartilhamento, os que foram compartilhados com ela (Ver ou Editar). A planilha é o JSON das abas do
 * editor; o documento é HTML, limpo na tela e conferido aqui como no documento do caderno. Antes de substituir o
 * conteúdo, a versão anterior é guardada (nada se perde quando alguém salva por cima).
 */
@Service
@RequiredArgsConstructor
public class BlocoArquivoServiceImpl implements BlocoArquivoService {

    static final String PLANILHA = "PLANILHA";
    static final String DOCUMENTO = "DOCUMENTO";
    static final int MAX_ARQUIVOS = 500;
    static final int MAX_PLANILHA = 5_000_000;
    static final int MAX_DOCUMENTO = 2_000_000;
    static final String COR_PLANILHA = "#16a34a";
    static final String COR_DOCUMENTO = "#2563eb";
    /** Versões anteriores guardadas por arquivo: planilhas podem ter megabytes, então guardam menos. */
    static final int VERSOES_DOCUMENTO = 40;
    static final int VERSOES_PLANILHA = 15;
    static final String MSG_NAO_ENCONTRADO = "Arquivo não encontrado";
    static final String MSG_SO_VER = "Você pode ver este arquivo, mas não editar. Peça para o dono liberar a edição.";
    static final String MSG_SO_DONO = "Só o dono do arquivo pode renomear, mudar a cor, excluir ou compartilhar";

    private final BlocoArquivoRepository repository;
    private final AutorizacaoService autorizacao;
    private final ObjectMapper mapper;
    private final CompartilhamentoRepository compartilhamentos;
    private final BlocoVersaoGuardaService versoes;

    @Override
    @Transactional(readOnly = true)
    public List<BlocoArquivoDto> listar() {
        List<BlocoArquivoDto> lista = repository.listar(eu().getId());
        lista.forEach(BlocoArquivoServiceImpl::comoDono);
        return lista;
    }

    @Override
    @Transactional(readOnly = true)
    public List<BlocoArquivoDto> listarCompartilhados() {
        return repository.listarCompartilhados(eu().getId());
    }

    @Override
    @Transactional(readOnly = true)
    public BlocoArquivoDto abrir(Long id) {
        return acesso(id, eu(), NivelArquivo.VER);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BlocoArquivoDto criar(BlocoArquivoForm form) {
        UsuarioAutenticado u = euEditando();
        String tipo = form.getCdTipo();
        if (!PLANILHA.equals(tipo) && !DOCUMENTO.equals(tipo)) throw new EntradaInvalidaException("Tipo de arquivo inválido");
        if (repository.contar(u.getId()) >= MAX_ARQUIVOS) {
            throw new NegocioException("Você chegou ao limite de " + MAX_ARQUIVOS + " planilhas e documentos. Exclua algum para criar outro.");
        }
        String conteudo = form.getConteudo() == null ? "" : conteudo(tipo, form.getConteudo());
        String cor = form.getCdCor() != null ? form.getCdCor() : PLANILHA.equals(tipo) ? COR_PLANILHA : COR_DOCUMENTO;
        Long id = repository.inserir(u.getId(), tipo, titulo(form.getNmTitulo()), cor, conteudo);
        return comoDono(buscar(id, u.getId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BlocoArquivoDto salvar(Long id, BlocoArquivoForm form) {
        UsuarioAutenticado u = euEditando();
        if (form.getNrVersao() == null) throw new EntradaInvalidaException("Informe a versão (nrVersao)");
        BlocoArquivoDto atual = acesso(id, u, NivelArquivo.EDITAR);
        Long dono = dono(id);
        String titulo = form.getNmTitulo() == null ? atual.getNmTitulo() : titulo(form.getNmTitulo());
        String cor = form.getCdCor() == null ? atual.getCdCor() : form.getCdCor();
        // Editar muda só o conteúdo (RN-03): nome e cor continuam com o dono.
        boolean mudaNomeOuCor = !titulo.equals(atual.getNmTitulo()) || !Objects.equals(cor, atual.getCdCor());
        if (mudaNomeOuCor && !NivelArquivo.DONO.name().equals(atual.getCdNivel())) throw new AcessoNegadoException(MSG_SO_DONO);
        String conteudo = form.getConteudo() == null ? null : conteudo(atual.getCdTipo(), form.getConteudo());
        if (conteudo != null && Objects.equals(form.getNrVersao(), atual.getNrVersao())) {
            versoes.antesDeSalvar(BlocoVersaoGuardaService.ARQUIVO_BLOCO, id, atual.getNrVersao(), atual.getConteudo(), conteudo, u,
                    PLANILHA.equals(atual.getCdTipo()) ? VERSOES_PLANILHA : VERSOES_DOCUMENTO);
        }
        if (repository.alterar(id, dono, titulo, cor, conteudo, form.getNrVersao()) == 0) {
            throw new ConflitoException("O arquivo mudou em outro aparelho. Recarregue para ver a versão mais nova.");
        }
        BlocoArquivoDto salvo = buscar(id, dono);
        marcar(salvo, NivelArquivo.compartilhavel(atual.getCdNivel()), atual.getNmDono());
        // A tela já tem o conteúdo: volta só a versão nova (planilhas podem ter megabytes).
        salvo.setConteudo(null);
        return salvo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void excluir(Long id) {
        UsuarioAutenticado u = euEditando();
        acesso(id, u, NivelArquivo.DONO);
        // RN-09: excluir o arquivo apaga os compartilhamentos (e as versões guardadas dele).
        compartilhamentos.removerDoRecurso(RecursoCompartilhado.ARQUIVO_BLOCO.name(), id);
        versoes.apagar(BlocoVersaoGuardaService.ARQUIVO_BLOCO, id);
        repository.excluir(id, u.getId());
    }

    /** Ver: o módulo BLOCO_NOTAS com LEITURA. */
    private UsuarioAutenticado eu() {
        return autorizacao.exigir(Modulo.BLOCO_NOTAS, Acao.LEITURA);
    }

    /** Criar, alterar e excluir: o módulo BLOCO_NOTAS com ESCRITA. */
    private UsuarioAutenticado euEditando() {
        return autorizacao.exigir(Modulo.BLOCO_NOTAS, Acao.ESCRITA);
    }

    private BlocoArquivoDto buscar(Long id, Long dono) {
        return repository.buscar(id, dono).orElseThrow(() -> new NaoEncontradoException(MSG_NAO_ENCONTRADO));
    }

    private Long dono(Long id) {
        return repository.dono(id).orElseThrow(() -> new NaoEncontradoException(MSG_NAO_ENCONTRADO));
    }

    /**
     * Dono: o caminho de sempre. Outra pessoa: precisa de compartilhamento com o nível exigido; sem acesso nenhum, 404
     * (não revela que o arquivo existe); com acesso menor, 403.
     */
    private BlocoArquivoDto acesso(Long id, UsuarioAutenticado u, NivelArquivo exigido) {
        Long dono = dono(id);
        if (dono.equals(u.getId())) return comoDono(buscar(id, dono));
        NivelArquivo nivel = compartilhamentos.nivel(RecursoCompartilhado.ARQUIVO_BLOCO.name(), id, u.getId())
                .map(NivelArquivo::compartilhavel).orElseThrow(() -> new NaoEncontradoException(MSG_NAO_ENCONTRADO));
        if (!nivel.atende(exigido)) throw new AcessoNegadoException(exigido == NivelArquivo.DONO ? MSG_SO_DONO : MSG_SO_VER);
        BlocoArquivoDto a = buscar(id, dono);
        marcar(a, nivel, compartilhamentos.nomeDoUsuario(dono).orElse(null));
        return a;
    }

    private static BlocoArquivoDto comoDono(BlocoArquivoDto a) {
        a.setFlProprio(true);
        a.setCdNivel(NivelArquivo.DONO.name());
        return a;
    }

    private static void marcar(BlocoArquivoDto a, NivelArquivo nivel, String nmDono) {
        if (nivel == null) {
            comoDono(a);
            return;
        }
        a.setFlProprio(false);
        a.setCdNivel(nivel.name());
        a.setNmDono(nmDono);
    }

    private static String titulo(String t) {
        String s = t == null ? "" : t.trim();
        if (s.isEmpty()) throw new EntradaInvalidaException("Dê um nome ao arquivo");
        return s;
    }

    /** Planilha: JSON (lista de abas ou objeto) até 5 MB. Documento: HTML até 2 MB, sem script nem eventos. */
    String conteudo(String tipo, String conteudo) {
        int bytes = conteudo.getBytes(StandardCharsets.UTF_8).length;
        if (PLANILHA.equals(tipo)) {
            if (bytes > MAX_PLANILHA) throw new EntradaInvalidaException("A planilha passou do tamanho máximo (5 MB)");
            if (conteudo.isEmpty()) return conteudo;
            try {
                JsonNode n = mapper.readTree(conteudo);
                if (n == null || !(n.isArray() || n.isObject())) throw new EntradaInvalidaException("Planilha inválida");
            } catch (JsonProcessingException e) {
                throw new EntradaInvalidaException("Planilha inválida", e);
            }
            return conteudo;
        }
        if (bytes > MAX_DOCUMENTO) throw new EntradaInvalidaException("O documento passou do tamanho máximo (2 MB)");
        if (BlocoNotasServiceImpl.perigoso(conteudo)) throw new EntradaInvalidaException("O documento tem conteúdo que não é permitido");
        return conteudo;
    }
}
