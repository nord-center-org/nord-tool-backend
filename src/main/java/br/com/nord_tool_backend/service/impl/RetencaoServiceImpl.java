package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.repository.RetencaoRepository;
import br.com.nord_tool_backend.repository.RetencaoRepository.Grupo;
import br.com.nord_tool_backend.service.RetencaoService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * SPEC-20 E08. Apaga o que passou do prazo do inventário (SPEC-20 E01), grupo a grupo, e grava um resumo sem dado
 * pessoal em {@code retencao_execucao}, que também sai no log para os alertas da SPEC-06.
 *
 * <p>Sai desligado: sem {@code NORD_RETENCAO_HABILITADA=true}, roda em simulação e só conta o que apagaria. Apagar é
 * irreversível, e os prazos valem quando o dono aprovar os textos (E01). Avisos e alterações já são apagados pelas
 * notificações (30 e 90 dias); arquivos de quem pediu exclusão saem na E05.
 */
@Slf4j
@Service
public class RetencaoServiceImpl implements RetencaoService {

    static final String MODO_SIMULACAO = "SIMULACAO";
    static final String MODO_EXPURGO = "EXPURGO";
    static final String OK = "OK";
    static final String PARCIAL = "PARCIAL";

    /** Prazo padrão de cada grupo, em dias, contado da data de cada linha (inventário da E01). */
    static final Map<Grupo, Integer> PRAZO_PADRAO = new EnumMap<>(Map.of(
            Grupo.EMAIL_CONFIRMACAO, 7,
            Grupo.SENHA_REDEFINICAO, 7,
            Grupo.APARELHO_REVOGADO, 30,
            Grupo.EMAIL_ENVIO, 90,
            Grupo.LUGIA_CONVERSA, 365,
            Grupo.ACESSO_AUDITORIA, 730,
            Grupo.COMPARTILHAMENTO_HISTORICO, 730,
            Grupo.RESUMO_RETENCAO, 365));

    private final RetencaoRepository repository;
    private final ObjectMapper json;
    private final Clock clock;
    private final boolean habilitada;
    private final Map<Grupo, Integer> prazos = new EnumMap<>(Grupo.class);

    public RetencaoServiceImpl(RetencaoRepository repository, ObjectMapper json, Clock clock, Environment ambiente,
                               @Value("${nord-tool.retencao.habilitada:false}") boolean habilitada) {
        this.repository = repository;
        this.json = json;
        this.clock = clock;
        this.habilitada = habilitada;
        for (Grupo grupo : Grupo.values()) prazos.put(grupo, prazo(ambiente, grupo));
    }

    /** {@code nord-tool.retencao.dias.<grupo>}; um valor ausente, inválido ou menor que 1 usa o padrão (0 apagaria tudo). */
    private static int prazo(Environment ambiente, Grupo grupo) {
        String chave = "nord-tool.retencao.dias." + grupo.name().toLowerCase(Locale.ROOT).replace('_', '-');
        int padrao = PRAZO_PADRAO.get(grupo);
        String valor = ambiente.getProperty(chave);
        if (valor == null || valor.isBlank()) return padrao;
        String limpo = valor.trim();
        if (limpo.matches("\\d{1,5}") && Integer.parseInt(limpo) >= 1) return Integer.parseInt(limpo);
        log.warn("Retenção: {} inválido, usando {} dias", chave, padrao);
        return padrao;
    }

    /** Sem transação aqui: cada grupo roda na sua, no repositório, e a falha de um não impede os outros. */
    @Override
    @Scheduled(cron = "${nord-tool.retencao.cron:0 47 3 * * *}", zone = "America/Sao_Paulo")
    public Resumo executar() {
        LocalDateTime inicio = LocalDateTime.now(clock);
        String modo = habilitada ? MODO_EXPURGO : MODO_SIMULACAO;
        Map<String, Integer> grupos = new LinkedHashMap<>();
        int total = 0;
        boolean falhou = false;
        for (Grupo grupo : Grupo.values()) {
            LocalDateTime antes = inicio.minusDays(prazos.get(grupo));
            try {
                int n = habilitada ? repository.apagar(grupo, antes) : repository.contar(grupo, antes);
                grupos.put(grupo.name(), n);
                total += n;
            } catch (RuntimeException e) {
                falhou = true;
                grupos.put(grupo.name(), -1);
                log.error("Retenção: grupo {} falhou ({}), tenta de novo na próxima rodada", grupo, e.getClass().getSimpleName());
            }
        }
        String situacao = falhou ? PARCIAL : OK;
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("modo", modo);
        corpo.put("grupos", grupos);
        String texto = json.writeValueAsString(corpo);
        boolean registrado = registrar(inicio, situacao, total, texto);
        // Sem o resumo gravado não há trilha da rodada: nunca anuncia OK.
        if (!registrado) situacao = PARCIAL;
        // Linha fixa para os alertas da SPEC-06 (E05), emitida só depois da gravação: PARCIAL é falha de algum grupo
        // ou do registro (registrado=false).
        log.info("retencao_resumo situacao={} registrado={} modo={} total={} grupos={}", situacao, registrado, modo, total, texto);
        return new Resumo(modo, situacao, total, grupos, registrado);
    }

    private boolean registrar(LocalDateTime inicio, String situacao, int total, String texto) {
        try {
            repository.registrar(inicio, LocalDateTime.now(clock), situacao, total, texto);
            return true;
        } catch (RuntimeException e) {
            log.error("Retenção: resumo não gravado ({})", e.getClass().getSimpleName());
            return false;
        }
    }
}
