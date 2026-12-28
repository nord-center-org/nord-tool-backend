package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.FinanceiroPerfilInvestidor;
import br.com.nord_tool_backend.dto.FinanceiroPerfilInvestidorDto;
import br.com.nord_tool_backend.dto.FinanceiroPerguntaPerfilDto;
import br.com.nord_tool_backend.form.FinanceiroPerfilInvestidorForm;
import br.com.nord_tool_backend.repository.FinanceiroPerfilInvestidorRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.FinanceiroPerfilInvestidorService;
import br.com.nord_tool_backend.service.financeiro.perfil.QuestionarioPerfil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class FinanceiroPerfilInvestidorServiceImpl implements FinanceiroPerfilInvestidorService {

    private static final ObjectMapper JSON = new JsonMapper();
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final FinanceiroPerfilInvestidorRepository repositorio;
    private final AutorizacaoService autorizacao;

    public FinanceiroPerfilInvestidorServiceImpl(FinanceiroPerfilInvestidorRepository repositorio, AutorizacaoService autorizacao) {
        this.repositorio = repositorio;
        this.autorizacao = autorizacao;
    }

    @Override
    public List<FinanceiroPerguntaPerfilDto> questionario() {
        autorizacao.exigir(Modulo.FINANCEIRO, Acao.LEITURA);
        return QuestionarioPerfil.perguntas();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<FinanceiroPerfilInvestidorDto> obter() {
        autorizacao.exigir(Modulo.FINANCEIRO, Acao.LEITURA);
        return repositorio.obter().map(p -> QuestionarioPerfil.descrever(respostas(p.getDsRespostas()),
                p.getDhResposta() == null ? null : p.getDhResposta().format(DATA_HORA)));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FinanceiroPerfilInvestidorDto responder(FinanceiroPerfilInvestidorForm form, Long idUsuario) {
        autorizacao.exigir(Modulo.FINANCEIRO, Acao.ESCRITA);
        FinanceiroPerfilInvestidorDto d = QuestionarioPerfil.calcular(form.getRespostas());
        FinanceiroPerfilInvestidor p = new FinanceiroPerfilInvestidor();
        p.setCdPerfil(d.getCdPerfil());
        p.setNrPontos(d.getNrPontos());
        p.setDsRespostas(JSON.writeValueAsString(d.getRespostas()));
        p.setCdLiquidez(d.getCdLiquidez());
        p.setInDividendos(d.isInDividendos());
        repositorio.gravar(p, idUsuario);
        return repositorio.obter().map(g -> {
            d.setDhResposta(g.getDhResposta() == null ? null : g.getDhResposta().format(DATA_HORA));
            return d;
        }).orElse(d);
    }

    static Map<String, String> respostas(String json) {
        return json == null || json.isBlank() ? Map.of() : JSON.readValue(json, new TypeReference<Map<String, String>>() { });
    }
}
