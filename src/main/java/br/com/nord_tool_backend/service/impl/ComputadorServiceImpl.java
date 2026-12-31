package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.PresencaComputador;
import br.com.nord_tool_backend.dto.ComputadorDto;
import br.com.nord_tool_backend.dto.ComputadorListaDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.form.ComputadorPresencaForm;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.ComputadorService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Presença dos aparelhos da pessoa (SPEC-40 E014). O Exe manda um sinal a cada minuto; o site e o Apk listam.
 * A presença fica só na memória: ela vale por minutos, e um reinício do backend só esvazia o painel até o
 * próximo sinal. Assim a etapa não precisa de tabela nova enquanto o deploy de SQL está segurado.
 */
@Service
public class ComputadorServiceImpl implements ComputadorService {

    static final Duration ONLINE = Duration.ofMinutes(2);
    static final Duration ESQUECER = Duration.ofDays(30);
    static final int MAX_APARELHOS = 10;
    private static final Pattern VERSAO = Pattern.compile("^\\d{1,4}\\.\\d{1,4}\\.\\d{1,4}$");

    private final AutorizacaoService autorizacao;
    private final Clock clock;
    private final String versaoMinima;
    private final Map<Long, Map<String, PresencaComputador>> porPessoa = new ConcurrentHashMap<>();

    public ComputadorServiceImpl(AutorizacaoService autorizacao, Clock clock,
                                 @Value("${nord-tool.exe.versao-minima:0.0.0}") String versaoMinima) {
        this.autorizacao = autorizacao;
        this.clock = clock;
        this.versaoMinima = VERSAO.matcher(versaoMinima == null ? "" : versaoMinima.trim()).matches()
                ? versaoMinima.trim() : "0.0.0";
    }

    @Override
    public ComputadorDto registrarPresenca(ComputadorPresencaForm form) {
        Long eu = autorizacao.exigirAutenticado().getId();
        if (!VERSAO.matcher(form.getCdVersao() == null ? "" : form.getCdVersao()).matches()) {
            throw new EntradaInvalidaException("Versão inválida (use 1.2.3)");
        }
        Instant agora = clock.instant();
        Map<String, PresencaComputador> meus = porPessoa.computeIfAbsent(eu, k -> new ConcurrentHashMap<>());
        esquecerAntigos(meus, agora);
        if (!meus.containsKey(form.getCdAparelho()) && meus.size() >= MAX_APARELHOS) {
            throw new EntradaInvalidaException("No máximo " + MAX_APARELHOS + " computadores por pessoa");
        }
        PresencaComputador p = new PresencaComputador(form.getCdAparelho(), form.getNmAparelho().trim(),
                form.getCdVersao(), form.getCdPlataforma(), agora);
        meus.put(p.getCdAparelho(), p);
        return converter(p, agora);
    }

    @Override
    public ComputadorListaDto listar() {
        Long eu = autorizacao.exigirAutenticado().getId();
        Instant agora = clock.instant();
        List<ComputadorDto> lista = new ArrayList<>();
        Map<String, PresencaComputador> meus = porPessoa.get(eu);
        if (meus != null) {
            esquecerAntigos(meus, agora);
            for (PresencaComputador p : meus.values()) lista.add(converter(p, agora));
        }
        lista.sort(Comparator.comparing(ComputadorDto::getDhUltimaPresenca).reversed());
        return new ComputadorListaDto(versaoMinima, lista);
    }

    private ComputadorDto converter(PresencaComputador p, Instant agora) {
        boolean online = !p.getDhUltimaPresenca().isBefore(agora.minus(ONLINE));
        return ComputadorDto.de(p, online, comparar(p.getCdVersao(), versaoMinima) < 0);
    }

    private static void esquecerAntigos(Map<String, PresencaComputador> meus, Instant agora) {
        Instant limite = agora.minus(ESQUECER);
        meus.values().removeIf(p -> p.getDhUltimaPresenca().isBefore(limite));
    }

    static int comparar(String a, String b) {
        String[] x = a.split("\\.");
        String[] y = b.split("\\.");
        for (int i = 0; i < 3; i++) {
            int c = Integer.compare(Integer.parseInt(x[i]), Integer.parseInt(y[i]));
            if (c != 0) return c;
        }
        return 0;
    }
}
