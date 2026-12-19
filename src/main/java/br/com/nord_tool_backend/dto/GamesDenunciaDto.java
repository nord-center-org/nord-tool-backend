package br.com.nord_tool_backend.dto;

import java.time.LocalDateTime;
import lombok.Value;

/** Denúncia aberta na fila da moderação. Quem denunciou não aparece: a revisão olha o fato, não a autoria. */
@Value
public class GamesDenunciaDto {
    Long id;
    Long idDenunciado;
    String local;
    String sala;
    String motivo;
    String detalhe;
    LocalDateTime criacao;
    /** Pessoas diferentes com denúncia aberta contra a mesma pessoa nos últimos dias. */
    int denunciantes;
    /** Sinal automático de denúncias repetidas: só prioriza a fila, a decisão continua sendo de uma pessoa. */
    boolean prioritaria;
}
