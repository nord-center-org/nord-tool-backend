package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.repository.EmailFilaRepository;
import br.com.nord_tool_backend.repository.EmailFilaRepository.Envio;
import br.com.nord_tool_backend.service.CifraParametrosService;
import br.com.nord_tool_backend.service.EmailFilaService;
import br.com.nord_tool_backend.service.ModeloEmailService;
import br.com.nord_tool_backend.service.ModeloEmailService.EmailRenderizado;
import br.com.nord_tool_backend.service.ProvedorEmailService;
import br.com.nord_tool_backend.service.ProvedorEmailService.ResultadoEnvio;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Envia a fila fora de qualquer requisição. Cada passo grava na sua transação curta (no repositório), então a linha não
 * fica travada enquanto o provedor responde. Falha temporária volta com espera crescente, até {@link #MAX_TENTATIVAS};
 * falha definitiva para na hora. Ao terminar, o conteúdo cifrado é apagado.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailFilaServiceImpl implements EmailFilaService {

    static final int MAX_TENTATIVAS = 5;
    static final int LOTE = 20;
    /** Se o job cair no meio do envio, a linha volta a ser tentada depois desse tempo. */
    static final int MINUTOS_RESERVA = 10;
    /** Espera depois da 1ª, 2ª, 3ª e 4ª falha temporária. */
    static final int[] MINUTOS_ESPERA = {1, 5, 15, 60};

    private final EmailFilaRepository fila;
    private final ProvedorEmailService provedor;
    private final CifraParametrosService cifra;
    private final ModeloEmailService modelos;
    private final ObjectMapper mapper;
    private final Clock clock;

    @Override
    @Scheduled(fixedDelayString = "${nord-tool.email.fila-intervalo-ms:15000}", initialDelay = 30_000L)
    public int processar() {
        List<Envio> lote;
        try {
            LocalDateTime agora = LocalDateTime.now(clock);
            lote = fila.reservar(agora, agora.plusMinutes(MINUTOS_RESERVA), LOTE);
        } catch (RuntimeException e) {
            log.warn("Fila de e-mail: lote não reservado: {}", e.getClass().getSimpleName());
            return 0;
        }
        if (lote.isEmpty()) return 0;
        int enviados = 0;
        for (Envio envio : lote) {
            try {
                if (enviar(envio)) enviados++;
            } catch (RuntimeException e) {
                // A linha continua reservada e volta depois de MINUTOS_RESERVA.
                log.warn("Fila de e-mail: envio {} não concluído: {}", envio.id(), e.getClass().getSimpleName());
            }
        }
        log.info("Fila de e-mail: {} de {} enviados; {} pendentes", enviados, lote.size(), fila.pendentes());
        return enviados;
    }

    private boolean enviar(Envio envio) {
        EmailRenderizado email = montar(envio);
        if (email == null) {
            fila.marcarFalhou(envio.id(), LocalDateTime.now(clock), "ConteudoIlegivel");
            log.warn("Fila de e-mail: envio {} ({}) descartado, conteúdo ilegível", envio.id(), envio.modelo());
            return false;
        }
        ResultadoEnvio r = provedor.enviar(envio.para(), email.assunto(), email.texto(), email.html());
        LocalDateTime agora = LocalDateTime.now(clock);
        switch (r.situacao()) {
            case ENVIADO -> {
                fila.marcarEnviado(envio.id(), agora);
                return true;
            }
            case FALHA_TEMPORARIA -> {
                if (envio.tentativas() >= MAX_TENTATIVAS) {
                    fila.marcarFalhou(envio.id(), agora, r.erro());
                    log.warn("Fila de e-mail: envio {} ({}) desistido após {} tentativas: {}", envio.id(), envio.modelo(),
                            envio.tentativas(), r.erro());
                } else {
                    int espera = MINUTOS_ESPERA[Math.min(envio.tentativas(), MINUTOS_ESPERA.length) - 1];
                    fila.reagendar(envio.id(), agora.plusMinutes(espera), r.erro());
                }
            }
            default -> {
                String erro = r.erro() == null ? r.situacao().name() : r.erro();
                fila.marcarFalhou(envio.id(), agora, erro);
                log.warn("Fila de e-mail: envio {} ({}) não enviado: {}", envio.id(), envio.modelo(), erro);
            }
        }
        return false;
    }

    /** Renderiza na hora do envio. Linha no formato da E01 (assunto e texto) sai só em texto. Null se não abrir. */
    private EmailRenderizado montar(Envio envio) {
        String conteudo = cifra.decifrar(envio.parametros());
        if (conteudo == null) return null;
        int corte = conteudo.indexOf(EmailServiceImpl.SEPARADOR);
        if (corte >= 0) return new EmailRenderizado(conteudo.substring(0, corte), null, conteudo.substring(corte + 1));
        try {
            Map<String, String> parametros = mapper.readValue(conteudo, new TypeReference<Map<String, String>>() { });
            return modelos.renderizar(ModeloEmailService.Modelo.valueOf(envio.modelo()), parametros);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
