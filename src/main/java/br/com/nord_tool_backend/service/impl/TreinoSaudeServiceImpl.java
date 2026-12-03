package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.DietaPratoDto;
import br.com.nord_tool_backend.dto.MedidaCorporalDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.form.DietaItemForm;
import br.com.nord_tool_backend.form.DietaPerfilForm;
import br.com.nord_tool_backend.form.DietaPratoForm;
import br.com.nord_tool_backend.form.MedidaCorporalForm;
import br.com.nord_tool_backend.repository.TreinoSaudeRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.TreinoSaudeService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Treinos v2 (FUNC-15): dado pessoal, como as fichas de treino. Ver exige TREINOS com LEITURA e alterar, com ESCRITA;
 * cada pessoa só vê e altera o que é seu. Os cálculos (taxa basal, metas, % de gordura) ficam na tela.
 */
@Service
public class TreinoSaudeServiceImpl implements TreinoSaudeService {

    static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    /** Período máximo de pratos numa consulta (o mês da faixa e um pouco mais). */
    static final int DIAS_MAXIMOS = 62;
    static final String MSG_PRATO = "Prato não encontrado.";
    static final String MSG_RECEITA = "Receita não encontrada.";
    static final String MSG_MEDIDA = "Medida não encontrada.";

    private static final TypeReference<List<DietaItemForm>> ITENS = new TypeReference<List<DietaItemForm>>() { };

    private final TreinoSaudeRepository repository;
    private final AutorizacaoService autorizacao;
    private final ObjectMapper mapper;

    public TreinoSaudeServiceImpl(TreinoSaudeRepository repository, AutorizacaoService autorizacao, ObjectMapper mapper) {
        this.repository = repository;
        this.autorizacao = autorizacao;
        this.mapper = mapper;
    }

    private Long dono() {
        return autorizacao.exigir(Modulo.TREINOS, Acao.LEITURA).getId();
    }

    private Long donoEditando() {
        return autorizacao.exigir(Modulo.TREINOS, Acao.ESCRITA).getId();
    }

    private String json(Object valor) {
        try {
            return mapper.writeValueAsString(valor);
        } catch (JsonProcessingException e) {
            throw new EntradaInvalidaException("Não foi possível ler os dados.", e);
        }
    }

    /** Converte os itens gravados; um JSON estragado vira lista vazia em vez de derrubar a tela. */
    private DietaPratoDto comItens(DietaPratoDto p) {
        try {
            List<DietaItemForm> itens = p.getTxItens() == null ? null : mapper.readValue(p.getTxItens(), ITENS);
            p.setItens(itens == null ? new ArrayList<>() : itens);
        } catch (JsonProcessingException e) {
            p.setItens(new ArrayList<>());
        }
        p.setTxItens(null);
        return p;
    }

    private static String nome(DietaPratoForm form) {
        String n = form.getNmPrato() == null ? "" : form.getNmPrato().trim();
        if (n.isEmpty()) throw new EntradaInvalidaException("Informe o nome");
        return n;
    }

    private List<DietaItemForm> itens(DietaPratoForm form) {
        List<DietaItemForm> itens = form.getItens() == null ? new ArrayList<>() : form.getItens();
        if (itens.isEmpty()) throw new EntradaInvalidaException("Informe pelo menos um alimento");
        itens.forEach(i -> i.setNmAlimento(i.getNmAlimento() == null ? null : i.getNmAlimento().trim()));
        return itens;
    }

    @Override
    @Transactional(readOnly = true)
    public DietaPerfilForm perfil() {
        Long dono = dono();
        return repository.buscarPerfil(dono).map(texto -> {
            try {
                return mapper.readValue(texto, DietaPerfilForm.class);
            } catch (JsonProcessingException e) {
                return null;
            }
        }).orElse(null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DietaPerfilForm salvarPerfil(DietaPerfilForm form) {
        Long dono = donoEditando();
        repository.salvarPerfil(dono, json(form));
        return form;
    }

    @Override
    @Transactional(readOnly = true)
    public List<DietaPratoDto> pratos(LocalDate de, LocalDate ate) {
        Long dono = dono();
        LocalDate hoje = LocalDate.now(FUSO);
        LocalDate inicio = de == null ? (ate == null ? hoje : ate) : de;
        LocalDate fim = ate == null ? inicio : ate;
        if (fim.isBefore(inicio)) throw new EntradaInvalidaException("A data final é antes da inicial.");
        if (inicio.plusDays(DIAS_MAXIMOS).isBefore(fim)) throw new EntradaInvalidaException("Consulte no máximo " + DIAS_MAXIMOS + " dias de pratos.");
        List<DietaPratoDto> pratos = repository.listarPratos(dono, inicio, fim);
        pratos.forEach(this::comItens);
        return pratos;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DietaPratoDto criarPrato(DietaPratoForm form) {
        Long dono = donoEditando();
        if (form.getDtPrato() == null) throw new EntradaInvalidaException("Informe a data");
        Long id = repository.inserirPrato(dono, form.getDtPrato(), nome(form), json(itens(form)));
        return comItens(repository.buscarPrato(dono, id).orElseThrow(() -> new NaoEncontradoException(MSG_PRATO)));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void excluirPrato(Long id) {
        if (repository.excluirPrato(donoEditando(), id) == 0) throw new NaoEncontradoException(MSG_PRATO);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DietaPratoDto> receitas() {
        List<DietaPratoDto> receitas = repository.listarReceitas(dono(), null);
        receitas.forEach(this::comItens);
        return receitas;
    }

    private DietaPratoDto receita(Long dono, Long id) {
        return repository.listarReceitas(dono, id).stream().findFirst().map(this::comItens)
                .orElseThrow(() -> new NaoEncontradoException(MSG_RECEITA));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DietaPratoDto criarReceita(DietaPratoForm form) {
        Long dono = donoEditando();
        Long id = repository.inserirReceita(dono, nome(form), json(itens(form)));
        return receita(dono, id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DietaPratoDto alterarReceita(Long id, DietaPratoForm form) {
        Long dono = donoEditando();
        if (repository.alterarReceita(dono, id, nome(form), json(itens(form))) == 0) throw new NaoEncontradoException(MSG_RECEITA);
        return receita(dono, id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void excluirReceita(Long id) {
        if (repository.excluirReceita(donoEditando(), id) == 0) throw new NaoEncontradoException(MSG_RECEITA);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MedidaCorporalDto> medidas() {
        return repository.listarMedidas(dono(), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MedidaCorporalDto salvarMedida(MedidaCorporalForm form) {
        Long dono = donoEditando();
        if (form.getDtMedida() == null) throw new EntradaInvalidaException("Informe a data");
        if (form.getDtMedida().isAfter(LocalDate.now(FUSO))) throw new EntradaInvalidaException("A data das medidas não pode ser no futuro.");
        boolean alguma = Stream.of(form.getNrPesoKg(), form.getNrPescocoCm(), form.getNrCinturaCm(), form.getNrQuadrilCm(),
                form.getNrPeitoCm(), form.getNrBracoCm(), form.getNrCoxaCm()).anyMatch(v -> v != null);
        if (!alguma) throw new EntradaInvalidaException("Informe pelo menos uma medida.");
        if (form.getTxObservacao() != null) {
            String obs = form.getTxObservacao().trim();
            form.setTxObservacao(obs.isEmpty() ? null : obs);
        }
        Long id = repository.salvarMedida(dono, form);
        return repository.listarMedidas(dono, id).stream().findFirst().orElseThrow(() -> new NaoEncontradoException(MSG_MEDIDA));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void excluirMedida(Long id) {
        if (repository.excluirMedida(donoEditando(), id) == 0) throw new NaoEncontradoException(MSG_MEDIDA);
    }
}
