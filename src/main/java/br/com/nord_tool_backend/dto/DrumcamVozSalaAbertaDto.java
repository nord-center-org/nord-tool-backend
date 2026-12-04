package br.com.nord_tool_backend.dto;

import lombok.Value;

/** Sala listada para usuários que já podem usar o Estúdio. Nunca inclui bilhete nem participantes. */
@Value
public class DrumcamVozSalaAbertaDto {
    String codigo;
    String titulo;
    long ocupantes;
    int capacidade;
    boolean lotada;
}
