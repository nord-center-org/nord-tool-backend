package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.AcademicoAvaliacaoDto;
import br.com.nord_tool_backend.dto.AcademicoCursoDto;
import br.com.nord_tool_backend.dto.AcademicoMateriaDto;
import br.com.nord_tool_backend.dto.AcademicoMaterialDto;
import br.com.nord_tool_backend.dto.BlocoArquivoDto;
import br.com.nord_tool_backend.dto.BlocoCadernoDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.exception.NegocioException;
import br.com.nord_tool_backend.form.AcademicoAvaliacaoForm;
import br.com.nord_tool_backend.form.AcademicoCursoForm;
import br.com.nord_tool_backend.form.AcademicoMateriaForm;
import br.com.nord_tool_backend.form.AcademicoMaterialForm;
import br.com.nord_tool_backend.form.BlocoArquivoForm;
import br.com.nord_tool_backend.form.BlocoCadernoForm;
import br.com.nord_tool_backend.repository.AcademicoRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AcademicoService;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.BlocoArquivoService;
import br.com.nord_tool_backend.service.BlocoNotasService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * Acadêmico (FUNC-17): dado pessoal. Ver exige ACADEMICO com LEITURA e alterar, com ESCRITA; cada pessoa só vê e
 * altera os próprios cursos. O material da matéria mora no Bloco de notas (cadernos, planilhas e documentos com
 * id_materia), então criá-lo também exige BLOCO_NOTAS com ESCRITA. Cada prova/entrega/trabalho vira um item pontual
 * da categoria Acadêmica no Cronograma semanal: mudar a data lá muda aqui, e excluir aqui tira de lá.
 */
@Service
public class AcademicoServiceImpl implements AcademicoService {

    static final int MAX_CURSOS = 30;
    static final String MSG_CURSO = "Curso não encontrado.";
    static final String MSG_MATERIA = "Matéria não encontrada.";
    static final String MSG_AVALIACAO = "Avaliação não encontrada.";
    static final String CADERNO = "CADERNO";
    private static final Map<String, String> ROTULO = Map.of("PROVA", "Prova", "ENTREGA", "Entrega", "TRABALHO", "Trabalho");
    private static final int MAX_NOME_CRONOGRAMA = 200;
    private static final int MAX_TAG = 60;

    private final AcademicoRepository repository;
    private final AutorizacaoService autorizacao;
    private final BlocoNotasService cadernos;
    private final BlocoArquivoService arquivos;

    public AcademicoServiceImpl(AcademicoRepository repository, AutorizacaoService autorizacao,
                                BlocoNotasService cadernos, BlocoArquivoService arquivos) {
        this.repository = repository;
        this.autorizacao = autorizacao;
        this.cadernos = cadernos;
        this.arquivos = arquivos;
    }

    private Long dono() {
        return autorizacao.exigir(Modulo.ACADEMICO, Acao.LEITURA).getId();
    }

    private Long donoEditando() {
        return autorizacao.exigir(Modulo.ACADEMICO, Acao.ESCRITA).getId();
    }

    private static String limpo(String s) {
        return s == null || s.trim().isEmpty() ? null : s.trim();
    }

    private static String cortado(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    private static void limpar(AcademicoCursoForm f) {
        f.setNmCurso(f.getNmCurso().trim());
        f.setNmInstituicao(limpo(f.getNmInstituicao()));
        f.setTxPeriodo(limpo(f.getTxPeriodo()));
        f.setTxEmenta(limpo(f.getTxEmenta()));
    }

    private static void limpar(AcademicoMateriaForm f) {
        f.setNmMateria(f.getNmMateria().trim());
        f.setNmProfessor(limpo(f.getNmProfessor()));
    }

    private AcademicoCursoDto cursoDo(Long idDono, Long id) {
        return repository.buscarCurso(idDono, id).orElseThrow(() -> new NaoEncontradoException(MSG_CURSO));
    }

    private AcademicoMateriaDto materiaDo(Long idDono, Long id) {
        return repository.buscarMateria(idDono, id).orElseThrow(() -> new NaoEncontradoException(MSG_MATERIA));
    }

    private AcademicoAvaliacaoDto avaliacaoDo(Long idDono, Long id) {
        return repository.listarAvaliacoes(idDono, null, id).stream().findFirst()
                .orElseThrow(() -> new NaoEncontradoException(MSG_AVALIACAO));
    }

    private AcademicoCursoDto comMaterias(AcademicoCursoDto c) {
        c.setMaterias(repository.listarMaterias(c.getId()));
        c.setQtMaterias((long) c.getMaterias().size());
        return c;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AcademicoCursoDto> cursos() {
        return repository.listarCursos(dono());
    }

    @Override
    @Transactional(readOnly = true)
    public AcademicoCursoDto curso(Long id) {
        return comMaterias(cursoDo(dono(), id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AcademicoCursoDto criarCurso(AcademicoCursoForm form) {
        Long idDono = donoEditando();
        if (repository.contarCursos(idDono) >= MAX_CURSOS) {
            throw new NegocioException("Você chegou ao limite de " + MAX_CURSOS + " cursos. Exclua algum para criar outro.");
        }
        limpar(form);
        Long id = repository.inserirCurso(idDono, form);
        if (form.getMaterias() != null) {
            int ordem = 1;
            for (AcademicoMateriaForm m : form.getMaterias()) {
                limpar(m);
                Long idMateria = repository.inserirMateria(id, m, m.getNrOrdem() != null ? m.getNrOrdem() : ordem);
                ordem++;
                if (Boolean.TRUE.equals(form.getCriarCadernos())) {
                    BlocoCadernoForm c = new BlocoCadernoForm();
                    c.setNmTitulo(cortado(m.getNmMateria(), 120));
                    repository.ligarCaderno(idDono, cadernos.criar(c).getId(), idMateria);
                }
            }
        }
        return comMaterias(cursoDo(idDono, id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AcademicoCursoDto alterarCurso(Long id, AcademicoCursoForm form) {
        Long idDono = donoEditando();
        limpar(form);
        if (repository.alterarCurso(idDono, id, form) == 0) throw new NaoEncontradoException(MSG_CURSO);
        return comMaterias(cursoDo(idDono, id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void excluirCurso(Long id) {
        Long idDono = donoEditando();
        cursoDo(idDono, id);
        for (Long idCronograma : repository.cronogramaDoCurso(id)) repository.excluirCronograma(idDono, idCronograma);
        repository.excluirCurso(idDono, id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AcademicoMateriaDto criarMateria(Long idCurso, AcademicoMateriaForm form) {
        Long idDono = donoEditando();
        cursoDo(idDono, idCurso);
        limpar(form);
        int ordem = form.getNrOrdem() != null ? form.getNrOrdem() : repository.proximaOrdem(idCurso);
        Long id = repository.inserirMateria(idCurso, form, ordem);
        repository.tocarCurso(idCurso);
        return materiaComItens(idCurso, id);
    }

    private AcademicoMateriaDto materiaComItens(Long idCurso, Long id) {
        return repository.listarMaterias(idCurso).stream().filter(m -> m.getId().equals(id)).findFirst()
                .orElseThrow(() -> new NaoEncontradoException(MSG_MATERIA));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AcademicoMateriaDto alterarMateria(Long id, AcademicoMateriaForm form) {
        Long idDono = donoEditando();
        AcademicoMateriaDto atual = materiaDo(idDono, id);
        limpar(form);
        repository.alterarMateria(id, form, form.getNrOrdem() != null ? form.getNrOrdem() : atual.getNrOrdem());
        repository.tocarCurso(atual.getIdCurso());
        return materiaComItens(atual.getIdCurso(), id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void excluirMateria(Long id) {
        Long idDono = donoEditando();
        AcademicoMateriaDto atual = materiaDo(idDono, id);
        for (Long idCronograma : repository.cronogramaDaMateria(id)) repository.excluirCronograma(idDono, idCronograma);
        repository.excluirMateria(id);
        repository.tocarCurso(atual.getIdCurso());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AcademicoMaterialDto criarMaterial(Long idMateria, AcademicoMaterialForm form) {
        Long idDono = donoEditando();
        AcademicoMateriaDto materia = materiaDo(idDono, idMateria);
        String titulo = form.getNmTitulo().trim();
        AcademicoMaterialDto criado;
        if (CADERNO.equals(form.getCdTipo())) {
            BlocoCadernoForm c = new BlocoCadernoForm();
            c.setNmTitulo(titulo);
            BlocoCadernoDto caderno = cadernos.criar(c);
            repository.ligarCaderno(idDono, caderno.getId(), idMateria);
            criado = new AcademicoMaterialDto(CADERNO, caderno.getId(), caderno.getNmTitulo());
        } else {
            BlocoArquivoForm a = new BlocoArquivoForm();
            a.setCdTipo(form.getCdTipo());
            a.setNmTitulo(titulo);
            BlocoArquivoDto arquivo = arquivos.criar(a);
            repository.ligarArquivo(idDono, arquivo.getId(), idMateria);
            criado = new AcademicoMaterialDto(form.getCdTipo(), arquivo.getId(), arquivo.getNmTitulo());
        }
        repository.tocarCurso(materia.getIdCurso());
        return criado;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void ligarMaterial(String cdTipo, Long id, Long idMateria) {
        Long idDono = donoEditando();
        if (idMateria != null) materiaDo(idDono, idMateria);
        if (CADERNO.equals(cdTipo)) {
            cadernos.abrir(id);
            repository.ligarCaderno(idDono, id, idMateria);
        } else if ("PLANILHA".equals(cdTipo) || "DOCUMENTO".equals(cdTipo)) {
            arquivos.abrir(id);
            repository.ligarArquivo(idDono, id, idMateria);
        } else {
            throw new EntradaInvalidaException("Tipo inválido");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<AcademicoAvaliacaoDto> avaliacoes(Long idCurso) {
        return repository.listarAvaliacoes(dono(), idCurso, null);
    }

    private static String nomeNoCronograma(AcademicoAvaliacaoForm f, AcademicoMateriaDto m) {
        return cortado(ROTULO.getOrDefault(f.getCdTipo(), f.getCdTipo()) + ": " + m.getNmMateria() + " — " + f.getNmTitulo(), MAX_NOME_CRONOGRAMA);
    }

    private static void limpar(AcademicoAvaliacaoForm f) {
        f.setNmTitulo(f.getNmTitulo().trim());
        f.setNmHorario(limpo(f.getNmHorario()));
        f.setTxObservacao(limpo(f.getTxObservacao()));
    }

    private Long novoNoCronograma(Long idDono, AcademicoAvaliacaoForm f, AcademicoMateriaDto m) {
        return repository.inserirCronograma(idDono, nomeNoCronograma(f, m), f.getNmHorario(), f.getTxObservacao(),
                cortado(m.getNmMateria(), MAX_TAG), f.getDtAvaliacao());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AcademicoAvaliacaoDto criarAvaliacao(AcademicoAvaliacaoForm form) {
        Long idDono = donoEditando();
        AcademicoMateriaDto m = materiaDo(idDono, form.getIdMateria());
        limpar(form);
        Long idCronograma = Boolean.FALSE.equals(form.getInCronograma()) ? null : novoNoCronograma(idDono, form, m);
        Long id = repository.inserirAvaliacao(form, idCronograma);
        repository.tocarCurso(m.getIdCurso());
        return avaliacaoDo(idDono, id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AcademicoAvaliacaoDto alterarAvaliacao(Long id, AcademicoAvaliacaoForm form) {
        Long idDono = donoEditando();
        AcademicoAvaliacaoDto atual = avaliacaoDo(idDono, id);
        AcademicoMateriaDto m = materiaDo(idDono, form.getIdMateria());
        limpar(form);
        Long idCronograma = atual.getIdCronogramaSemanal();
        if (Boolean.FALSE.equals(form.getInCronograma())) {
            if (idCronograma != null) repository.excluirCronograma(idDono, idCronograma);
            idCronograma = null;
        } else if (idCronograma == null || repository.alterarCronograma(idDono, idCronograma, nomeNoCronograma(form, m),
                form.getNmHorario(), form.getTxObservacao(), cortado(m.getNmMateria(), MAX_TAG), form.getDtAvaliacao()) == 0) {
            idCronograma = novoNoCronograma(idDono, form, m);
        }
        repository.alterarAvaliacao(id, form, idCronograma);
        repository.tocarCurso(m.getIdCurso());
        return avaliacaoDo(idDono, id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void excluirAvaliacao(Long id) {
        Long idDono = donoEditando();
        AcademicoAvaliacaoDto atual = avaliacaoDo(idDono, id);
        if (atual.getIdCronogramaSemanal() != null) repository.excluirCronograma(idDono, atual.getIdCronogramaSemanal());
        repository.excluirAvaliacao(id);
    }
}
