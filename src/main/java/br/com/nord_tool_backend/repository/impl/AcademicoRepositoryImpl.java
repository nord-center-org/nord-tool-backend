package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.dto.AcademicoAvaliacaoDto;
import br.com.nord_tool_backend.dto.AcademicoCursoDto;
import br.com.nord_tool_backend.dto.AcademicoMateriaDto;
import br.com.nord_tool_backend.form.AcademicoAvaliacaoForm;
import br.com.nord_tool_backend.form.AcademicoCursoForm;
import br.com.nord_tool_backend.form.AcademicoMateriaForm;
import br.com.nord_tool_backend.repository.AcademicoRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public class AcademicoRepositoryImpl implements AcademicoRepository {

    private static final BeanPropertyRowMapper<AcademicoCursoDto> CURSO = BeanPropertyRowMapper.newInstance(AcademicoCursoDto.class);
    private static final BeanPropertyRowMapper<AcademicoMateriaDto> MATERIA = BeanPropertyRowMapper.newInstance(AcademicoMateriaDto.class);
    private static final BeanPropertyRowMapper<AcademicoAvaliacaoDto> AVALIACAO = BeanPropertyRowMapper.newInstance(AcademicoAvaliacaoDto.class);

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries queries;

    public AcademicoRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.queries = queries;
        queries.get("SPS.ACADEMICO.CURSOS");
    }

    private String q(String chave) {
        return queries.get(chave);
    }

    private static MapSqlParameterSource dono(Long idDono) {
        return new MapSqlParameterSource("idDono", idDono);
    }

    private static MapSqlParameterSource curso(MapSqlParameterSource p, AcademicoCursoForm f) {
        return p.addValue("nmCurso", f.getNmCurso()).addValue("nmInstituicao", f.getNmInstituicao())
                .addValue("txPeriodo", f.getTxPeriodo()).addValue("txEmenta", f.getTxEmenta());
    }

    private static MapSqlParameterSource materia(MapSqlParameterSource p, AcademicoMateriaForm f, int ordem) {
        return p.addValue("nmMateria", f.getNmMateria()).addValue("nmProfessor", f.getNmProfessor())
                .addValue("nrSemestre", f.getNrSemestre(), Types.SMALLINT).addValue("nrOrdem", ordem);
    }

    private static MapSqlParameterSource avaliacao(MapSqlParameterSource p, AcademicoAvaliacaoForm f, Long idCronograma) {
        return p.addValue("idMateria", f.getIdMateria()).addValue("cdTipo", f.getCdTipo()).addValue("nmTitulo", f.getNmTitulo())
                .addValue("dtAvaliacao", Date.valueOf(f.getDtAvaliacao())).addValue("nmHorario", f.getNmHorario())
                .addValue("txObservacao", f.getTxObservacao()).addValue("idCronograma", idCronograma, Types.BIGINT);
    }

    private static MapSqlParameterSource cronograma(Long idDono, String nome, String horario, String observacao, String tag, LocalDate data) {
        return dono(idDono).addValue("nome", nome).addValue("nmHorario", horario).addValue("txObservacao", observacao)
                .addValue("nmTag", tag).addValue("data", Timestamp.valueOf(data.atStartOfDay()));
    }

    @Override
    public List<AcademicoCursoDto> listarCursos(Long idDono) {
        return executor.executar("Erro ao listar os cursos", () -> jdbc.query(q("SPS.ACADEMICO.CURSOS"), dono(idDono), CURSO));
    }

    @Override
    public long contarCursos(Long idDono) {
        return executor.executar("Erro ao contar os cursos", () -> {
            Long n = jdbc.queryForObject(q("SPS.ACADEMICO.CURSOS.CONTAR"), dono(idDono), Long.class);
            return n == null ? 0L : n;
        });
    }

    @Override
    public Optional<AcademicoCursoDto> buscarCurso(Long idDono, Long id) {
        return executor.executar("Erro ao buscar o curso", () ->
                jdbc.query(q("SPS.ACADEMICO.CURSO"), dono(idDono).addValue("id", id), CURSO).stream().findFirst());
    }

    @Override
    public Long inserirCurso(Long idDono, AcademicoCursoForm form) {
        return executor.executar("Erro ao salvar o curso", () ->
                jdbc.queryForObject(q("SPI.ACADEMICO.CURSO"), curso(dono(idDono), form), Long.class));
    }

    @Override
    public int alterarCurso(Long idDono, Long id, AcademicoCursoForm form) {
        return executor.executar("Erro ao alterar o curso", () ->
                jdbc.update(q("SPU.ACADEMICO.CURSO"), curso(dono(idDono).addValue("id", id), form)));
    }

    @Override
    public void tocarCurso(Long id) {
        executor.executar("Erro ao alterar o curso", () -> jdbc.update(q("SPU.ACADEMICO.CURSO.TOCAR"), new MapSqlParameterSource("id", id)));
    }

    @Override
    public int excluirCurso(Long idDono, Long id) {
        return executor.executar("Erro ao excluir o curso", () -> jdbc.update(q("SPD.ACADEMICO.CURSO"), dono(idDono).addValue("id", id)));
    }

    @Override
    public List<AcademicoMateriaDto> listarMaterias(Long idCurso) {
        return executor.executar("Erro ao listar as matérias", () ->
                jdbc.query(q("SPS.ACADEMICO.MATERIAS"), new MapSqlParameterSource("idCurso", idCurso), MATERIA));
    }

    @Override
    public Optional<AcademicoMateriaDto> buscarMateria(Long idDono, Long id) {
        return executor.executar("Erro ao buscar a matéria", () ->
                jdbc.query(q("SPS.ACADEMICO.MATERIA"), dono(idDono).addValue("id", id), MATERIA).stream().findFirst());
    }

    @Override
    public int proximaOrdem(Long idCurso) {
        return executor.executar("Erro ao ordenar as matérias", () -> {
            Integer n = jdbc.queryForObject(q("SPS.ACADEMICO.MATERIA.PROXIMA_ORDEM"), new MapSqlParameterSource("idCurso", idCurso), Integer.class);
            return n == null ? 1 : n;
        });
    }

    @Override
    public Long inserirMateria(Long idCurso, AcademicoMateriaForm form, int ordem) {
        return executor.executar("Erro ao salvar a matéria", () ->
                jdbc.queryForObject(q("SPI.ACADEMICO.MATERIA"), materia(new MapSqlParameterSource("idCurso", idCurso), form, ordem), Long.class));
    }

    @Override
    public void alterarMateria(Long id, AcademicoMateriaForm form, int ordem) {
        executor.executar("Erro ao alterar a matéria", () ->
                jdbc.update(q("SPU.ACADEMICO.MATERIA"), materia(new MapSqlParameterSource("id", id), form, ordem)));
    }

    @Override
    public void excluirMateria(Long id) {
        executor.executar("Erro ao excluir a matéria", () -> jdbc.update(q("SPD.ACADEMICO.MATERIA"), new MapSqlParameterSource("id", id)));
    }

    @Override
    public void ligarCaderno(Long idDono, Long idCaderno, Long idMateria) {
        executor.executar("Erro ao ligar o caderno à matéria", () ->
                jdbc.update(q("SPU.ACADEMICO.MATERIA.CADERNO"), dono(idDono).addValue("id", idCaderno).addValue("idMateria", idMateria)));
    }

    @Override
    public void ligarArquivo(Long idDono, Long idArquivo, Long idMateria) {
        executor.executar("Erro ao ligar o arquivo à matéria", () ->
                jdbc.update(q("SPU.ACADEMICO.MATERIA.ARQUIVO"), dono(idDono).addValue("id", idArquivo).addValue("idMateria", idMateria)));
    }

    @Override
    public List<AcademicoAvaliacaoDto> listarAvaliacoes(Long idDono, Long idCurso, Long id) {
        return executor.executar("Erro ao listar as avaliações", () -> jdbc.query(q("SPS.ACADEMICO.AVALIACOES"),
                dono(idDono).addValue("idCurso", idCurso, Types.BIGINT).addValue("id", id, Types.BIGINT), AVALIACAO));
    }

    @Override
    public Long inserirAvaliacao(AcademicoAvaliacaoForm form, Long idCronograma) {
        return executor.executar("Erro ao salvar a avaliação", () ->
                jdbc.queryForObject(q("SPI.ACADEMICO.AVALIACAO"), avaliacao(new MapSqlParameterSource(), form, idCronograma), Long.class));
    }

    @Override
    public void alterarAvaliacao(Long id, AcademicoAvaliacaoForm form, Long idCronograma) {
        executor.executar("Erro ao alterar a avaliação", () ->
                jdbc.update(q("SPU.ACADEMICO.AVALIACAO"), avaliacao(new MapSqlParameterSource("id", id), form, idCronograma)));
    }

    @Override
    public void excluirAvaliacao(Long id) {
        executor.executar("Erro ao excluir a avaliação", () -> jdbc.update(q("SPD.ACADEMICO.AVALIACAO"), new MapSqlParameterSource("id", id)));
    }

    @Override
    public List<Long> cronogramaDoCurso(Long idCurso) {
        return executor.executar("Erro ao buscar o cronograma do curso", () ->
                jdbc.queryForList(q("SPS.ACADEMICO.CRONOGRAMA.DO_CURSO"), new MapSqlParameterSource("id", idCurso), Long.class));
    }

    @Override
    public List<Long> cronogramaDaMateria(Long idMateria) {
        return executor.executar("Erro ao buscar o cronograma da matéria", () ->
                jdbc.queryForList(q("SPS.ACADEMICO.CRONOGRAMA.DA_MATERIA"), new MapSqlParameterSource("id", idMateria), Long.class));
    }

    @Override
    public Long inserirCronograma(Long idDono, String nome, String horario, String observacao, String tag, LocalDate data) {
        return executor.executar("Erro ao colocar no cronograma", () ->
                jdbc.queryForObject(q("SPI.ACADEMICO.CRONOGRAMA"), cronograma(idDono, nome, horario, observacao, tag, data), Long.class));
    }

    @Override
    public int alterarCronograma(Long idDono, Long id, String nome, String horario, String observacao, String tag, LocalDate data) {
        return executor.executar("Erro ao alterar o cronograma", () ->
                jdbc.update(q("SPU.ACADEMICO.CRONOGRAMA"), cronograma(idDono, nome, horario, observacao, tag, data).addValue("id", id)));
    }

    @Override
    public void excluirCronograma(Long idDono, Long id) {
        executor.executar("Erro ao tirar do cronograma", () -> jdbc.update(q("SPD.ACADEMICO.CRONOGRAMA"), dono(idDono).addValue("id", id)));
    }
}
