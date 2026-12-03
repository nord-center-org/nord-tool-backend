package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.TreinamentoDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.form.TreinamentoImportacaoForm;
import br.com.nord_tool_backend.form.TreinamentoModeloForm;
import br.com.nord_tool_backend.repository.TreinamentoRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.ContextoFaseService;
import br.com.nord_tool_backend.service.TreinamentoService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Controle de treinamentos (TRC) da obra escolhida. O modelo diz, para cada coluna da planilha, o campo de destino;
 * o frontend lê o Excel/CSV, traduz as linhas pelo modelo e manda aqui. Reimportar atualiza (chave: funcionário + treinamento).
 */
@Service
@RequiredArgsConstructor
public class TreinamentoServiceImpl implements TreinamentoService {

    /** Campos de destino aceitos nos modelos. */
    static final Set<String> DESTINOS = Set.of("funcionario", "treinamento", "funcao", "empresa", "documento", "data", "validade", "ativo", "avaliacao");
    private static final Set<String> INATIVO = Set.of("nao", "n", "inativo", "desligado", "demitido", "afastado", "false", "0");
    private static final Set<String> PENDENTE = Set.of("pendente", "sim", "s", "true", "1", "aguardando", "em aberto", "nao realizada", "nao feita");
    private static final DateTimeFormatter BR = DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter BR_CURTO = DateTimeFormatter.ofPattern("d/M/uu").withResolverStyle(ResolverStyle.STRICT);

    private final TreinamentoRepository repository;
    private final AutorizacaoService autorizacao;
    private final ContextoFaseService contexto;
    private final ObjectMapper json;

    @Override
    @Transactional(readOnly = true)
    public List<TreinamentoDto.Modelo> modelos() {
        autorizacao.exigir(Modulo.TREINAMENTOS, Acao.LEITURA);
        return repository.modelos(contexto.obraEscolhida(), null).stream().map(this::converter).collect(Collectors.toList());
    }

    @Override
    @Transactional
    public TreinamentoDto.Modelo salvarModelo(Long id, TreinamentoModeloForm form) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.TREINAMENTOS, Acao.ESCRITA);
        Long obra = contexto.obraEscolhida();
        String nome = form.getNmModelo() == null ? "" : form.getNmModelo().trim();
        if (nome.isEmpty()) throw new EntradaInvalidaException("Dê um nome ao modelo");
        List<String> colunas = new ArrayList<>(new LinkedHashSet<>(form.getColunas().stream()
                .map(c -> c == null ? "" : c.trim()).filter(c -> !c.isEmpty()).collect(Collectors.toList())));
        if (colunas.isEmpty()) throw new EntradaInvalidaException("Informe o cabeçalho da planilha");
        Map<String, String> destinos = new LinkedHashMap<>();
        Set<String> usados = new LinkedHashSet<>();
        for (Map.Entry<String, String> e : form.getDestinos().entrySet()) {
            String destino = e.getValue() == null ? "" : e.getValue().trim();
            if (destino.isEmpty()) continue;
            if (!DESTINOS.contains(destino)) throw new EntradaInvalidaException("Destino inválido: " + destino);
            if (!colunas.contains(e.getKey())) throw new EntradaInvalidaException("A coluna \"" + e.getKey() + "\" não está no cabeçalho");
            if (!usados.add(destino)) throw new EntradaInvalidaException("Duas colunas vão para o mesmo campo: " + destino);
            destinos.put(e.getKey(), destino);
        }
        if (!usados.contains("funcionario")) throw new EntradaInvalidaException("Escolha a coluna que vai para Funcionário");
        if (repository.nomeEmUso(obra, nome, id)) throw new EntradaInvalidaException("Já existe um modelo com esse nome nesta obra");
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("colunas", colunas);
        config.put("destinos", destinos);
        String texto;
        try {
            texto = json.writeValueAsString(config);
        } catch (JsonProcessingException ex) {
            throw new EntradaInvalidaException("Modelo inválido", ex);
        }
        Long salvo = id;
        if (id == null) salvo = repository.inserirModelo(obra, nome, texto, u.getId());
        else if (repository.alterarModelo(obra, id, nome, texto, u.getId()) == 0) throw new NaoEncontradoException("Modelo não encontrado");
        return repository.modelos(obra, salvo).stream().findFirst().map(this::converter).orElseThrow(() -> new NaoEncontradoException("Modelo não encontrado"));
    }

    @Override
    @Transactional
    public void excluirModelo(Long id) {
        autorizacao.exigir(Modulo.TREINAMENTOS, Acao.ESCRITA);
        if (repository.excluirModelo(contexto.obraEscolhida(), id) == 0) throw new NaoEncontradoException("Modelo não encontrado");
    }

    @Override
    @Transactional(readOnly = true)
    public List<TreinamentoDto.Registro> registros() {
        autorizacao.exigir(Modulo.TREINAMENTOS, Acao.LEITURA);
        return repository.registros(contexto.obraEscolhida());
    }

    @Override
    @Transactional
    public TreinamentoDto.Importacao importar(TreinamentoImportacaoForm form) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.TREINAMENTOS, form.isSimular() ? Acao.LEITURA : Acao.ESCRITA);
        Long obra = contexto.obraEscolhida();
        TreinamentoDto.Importacao r = new TreinamentoDto.Importacao();
        Set<String> gravadas = repository.chaves(obra);
        Map<String, TreinamentoRepository.Linha> porChave = new LinkedHashMap<>();
        Map<String, Integer> primeiraLinha = new HashMap<>();
        String padrao = limpo(form.getTreinamentoPadrao(), 150);
        int numero = form.getLinhaCabecalho() == null ? 1 : form.getLinhaCabecalho(); // as linhas vêm logo depois do cabeçalho
        for (Map<String, String> bruta : form.getLinhas()) {
            numero++;
            Map<String, String> l = bruta == null ? Map.of() : bruta;
            if (l.values().stream().allMatch(v -> v == null || v.isBlank())) { r.setIgnorados(r.getIgnorados() + 1); continue; }
            try {
                String funcionario = limpo(l.get("funcionario"), 150);
                if (funcionario == null) throw new EntradaInvalidaException("sem funcionário");
                String treinamento = limpo(l.get("treinamento"), 150);
                if (treinamento == null) treinamento = padrao;
                if (treinamento == null) throw new EntradaInvalidaException("sem treinamento");
                TreinamentoRepository.Linha linha = new TreinamentoRepository.Linha(funcionario, treinamento, limpo(l.get("funcao"), 100),
                        limpo(l.get("empresa"), 120), limpo(l.get("documento"), 40), data(l.get("data")), data(l.get("validade")),
                        !INATIVO.contains(normal(l.get("ativo"))), PENDENTE.contains(normal(l.get("avaliacao"))));
                String chave = chave(funcionario, treinamento);
                if (porChave.containsKey(chave)) {
                    r.getDuplicados().add(new TreinamentoDto.Aviso(numero, funcionario + " / " + treinamento + " repete a linha " + primeiraLinha.get(chave) + " (vale a última)"));
                } else {
                    primeiraLinha.put(chave, numero);
                }
                porChave.put(chave, linha);
            } catch (EntradaInvalidaException ex) {
                r.getErros().add(new TreinamentoDto.Aviso(numero, ex.getMessage()));
            }
        }
        for (String chave : porChave.keySet()) {
            if (gravadas.contains(chave)) r.setAtualizados(r.getAtualizados() + 1);
            else r.setNovos(r.getNovos() + 1);
        }
        if (!form.isSimular()) {
            repository.gravar(obra, new ArrayList<>(porChave.values()), u.getId());
            r.setGravado(true);
        }
        return r;
    }

    @Override
    @Transactional
    public void excluirRegistro(Long id) {
        autorizacao.exigir(Modulo.TREINAMENTOS, Acao.ESCRITA);
        if (repository.excluirRegistro(contexto.obraEscolhida(), id) == 0) throw new NaoEncontradoException("Registro não encontrado");
    }

    /** Mesma chave do índice único: minúsculas e sem espaços nas pontas. */
    static String chave(String funcionario, String treinamento) {
        return funcionario.trim().toLowerCase(Locale.ROOT) + "|" + treinamento.trim().toLowerCase(Locale.ROOT);
    }

    private static String limpo(String v, int max) {
        if (v == null) return null;
        String t = v.trim().replaceAll("\\s+", " ");
        if (t.isEmpty()) return null;
        return t.length() > max ? t.substring(0, max) : t;
    }

    private static String normal(String v) {
        if (v == null) return "";
        return Normalizer.normalize(v.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    /** Data em yyyy-MM-dd, dd/mm/aaaa, dd/mm/aa ou número de série do Excel. Vazia = null. */
    static String data(String v) {
        if (v == null || v.isBlank()) return null;
        String t = v.trim();
        try {
            if (t.matches("\\d{4}-\\d{2}-\\d{2}.*")) return LocalDate.parse(t.substring(0, 10)).toString();
            if (t.matches("\\d{1,2}/\\d{1,2}/\\d{4}")) return LocalDate.parse(t, BR).toString();
            if (t.matches("\\d{1,2}/\\d{1,2}/\\d{2}")) return LocalDate.parse(t, BR_CURTO).toString();
            if (t.matches("\\d{4,5}(\\.\\d+)?")) return LocalDate.of(1899, 12, 30).plusDays((long) Double.parseDouble(t)).toString();
        } catch (DateTimeParseException | NumberFormatException ex) {
            throw new EntradaInvalidaException("data inválida: " + t);
        }
        throw new EntradaInvalidaException("data inválida: " + t);
    }

    private TreinamentoDto.Modelo converter(TreinamentoRepository.ModeloBruto b) {
        TreinamentoDto.Modelo m = new TreinamentoDto.Modelo();
        m.setId(b.getId());
        m.setNmModelo(b.getNmModelo());
        m.setDhAtualizacao(b.getDhAtualizacao());
        try {
            Map<String, Object> c = json.readValue(b.getTxConfig(), new TypeReference<Map<String, Object>>() { });
            Object colunas = c.get("colunas");
            if (colunas instanceof List) m.setColunas(((List<?>) colunas).stream().map(String::valueOf).collect(Collectors.toList()));
            Object destinos = c.get("destinos");
            Map<String, String> d = new LinkedHashMap<>();
            if (destinos instanceof Map) ((Map<?, ?>) destinos).forEach((k, v) -> d.put(String.valueOf(k), String.valueOf(v)));
            m.setDestinos(d);
        } catch (JsonProcessingException ex) {
            m.setDestinos(new LinkedHashMap<>());
        }
        return m;
    }
}
