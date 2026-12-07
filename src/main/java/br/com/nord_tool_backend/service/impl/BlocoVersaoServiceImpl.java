package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.BlocoArquivoDto;
import br.com.nord_tool_backend.dto.BlocoCadernoDto;
import br.com.nord_tool_backend.dto.BlocoDocumentoDto;
import br.com.nord_tool_backend.dto.BlocoVersaoDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.form.BlocoArquivoForm;
import br.com.nord_tool_backend.form.BlocoDocumentoForm;
import br.com.nord_tool_backend.repository.BlocoVersaoRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.BlocoArquivoService;
import br.com.nord_tool_backend.service.BlocoNotasService;
import br.com.nord_tool_backend.service.BlocoVersaoGuardaService;
import br.com.nord_tool_backend.service.BlocoVersaoService;
import br.com.nord_tool_backend.service.compartilhamento.NivelArquivo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/** O acesso é sempre o do arquivo: abrir confere Ver; restaurar confere Editar e a versão atual. */
@Service
@RequiredArgsConstructor
public class BlocoVersaoServiceImpl implements BlocoVersaoService {

    static final String MSG_SO_VER = "Você pode ver este arquivo, mas não editar. Peça para o dono liberar a edição.";
    static final int MANTER = 40;

    private final BlocoVersaoRepository repository;
    private final BlocoVersaoGuardaService guarda;
    private final BlocoArquivoService arquivos;
    private final BlocoNotasService cadernos;
    private final AutorizacaoService autorizacao;

    @Override
    @Transactional(readOnly = true)
    public List<BlocoVersaoDto> listar(String recurso, Long id) {
        String r = recurso(recurso);
        if (id == null) throw new EntradaInvalidaException("Informe o arquivo");
        atual(r, id);
        return repository.listar(r, id);
    }

    @Override
    @Transactional(readOnly = true)
    public BlocoVersaoDto abrir(Long idVersao) {
        BlocoVersaoDto v = versao(idVersao);
        atual(v.getCdRecurso(), v.getIdRecurso());
        return v;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Integer restaurar(Long idVersao, Integer nrVersaoAtual) {
        if (nrVersaoAtual == null) throw new EntradaInvalidaException("Informe a versão atual (nrVersao)");
        UsuarioAutenticado u = autorizacao.exigir(Modulo.BLOCO_NOTAS, Acao.ESCRITA);
        BlocoVersaoDto v = versao(idVersao);
        Atual a = atual(v.getCdRecurso(), v.getIdRecurso());
        if (!NivelArquivo.EDITAR.name().equals(a.nivel) && !NivelArquivo.DONO.name().equals(a.nivel)) throw new AcessoNegadoException(MSG_SO_VER);
        if (!Objects.equals(a.nrVersao, nrVersaoAtual)) {
            throw new ConflitoException("O arquivo mudou em outro aparelho. Recarregue para ver a versão mais nova.");
        }
        // A atual vira mais uma versão antes de ser substituída: restaurar também não perde nada.
        guarda.guardar(v.getCdRecurso(), v.getIdRecurso(), a.nrVersao, a.conteudo, u, MANTER);
        if (BlocoVersaoGuardaService.DOCUMENTO_CADERNO.equals(v.getCdRecurso())) {
            BlocoDocumentoForm form = new BlocoDocumentoForm();
            form.setHtml(v.getConteudo());
            form.setNrVersao(nrVersaoAtual);
            return cadernos.salvarDocumento(v.getIdRecurso(), form).getNrVersao();
        }
        BlocoArquivoForm form = new BlocoArquivoForm();
        form.setConteudo(v.getConteudo());
        form.setNrVersao(nrVersaoAtual);
        return arquivos.salvar(v.getIdRecurso(), form).getNrVersao();
    }

    // ---------- apoio ----------

    static String recurso(String codigo) {
        String c = codigo == null ? "" : codigo.trim().toUpperCase();
        if (BlocoVersaoGuardaService.DOCUMENTO_CADERNO.equals(c) || BlocoVersaoGuardaService.ARQUIVO_BLOCO.equals(c)) return c;
        throw new EntradaInvalidaException("Esse tipo de arquivo não tem versões");
    }

    private BlocoVersaoDto versao(Long idVersao) {
        return repository.buscar(idVersao).orElseThrow(() -> new NaoEncontradoException("Versão não encontrada"));
    }

    /** O conteúdo atual, a versão e o nível de quem pede; quem não pode ver recebe o 404 do arquivo. */
    private Atual atual(String recurso, Long id) {
        if (BlocoVersaoGuardaService.DOCUMENTO_CADERNO.equals(recurso)) {
            BlocoCadernoDto c = cadernos.abrir(id);
            BlocoDocumentoDto d = cadernos.documento(id);
            return new Atual(d.getHtml(), d.getNrVersao(), c.getCdNivel());
        }
        BlocoArquivoDto a = arquivos.abrir(id);
        return new Atual(a.getConteudo(), a.getNrVersao(), a.getCdNivel());
    }

    private static final class Atual {
        private final String conteudo;
        private final Integer nrVersao;
        private final String nivel;

        Atual(String conteudo, Integer nrVersao, String nivel) {
            this.conteudo = conteudo;
            this.nrVersao = nrVersao;
            this.nivel = nivel;
        }
    }
}
