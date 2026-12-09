package br.com.nord_tool_backend.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Value;

import java.util.List;

/** Estado privado da carreira: a classificação contém pontos indexados por id de piloto, não ranking global. */
@Value
public class GameCarreiraDto {
    int campeonato;
    int etapa;
    int saldo;
    List<Integer> classificacao;
    Melhorias melhorias;
    long revisao;

    @JsonCreator
    public GameCarreiraDto(@JsonProperty("campeonato") int campeonato, @JsonProperty("etapa") int etapa,
                           @JsonProperty("saldo") int saldo, @JsonProperty("classificacao") List<Integer> classificacao,
                           @JsonProperty("melhorias") Melhorias melhorias, @JsonProperty("revisao") long revisao) {
        this.campeonato = campeonato;
        this.etapa = etapa;
        this.saldo = saldo;
        this.classificacao = List.copyOf(classificacao);
        this.melhorias = melhorias;
        this.revisao = revisao;
    }

    @Value
    public static class Melhorias {
        int motor;
        int aderencia;
        int turbo;

        @JsonCreator
        public Melhorias(@JsonProperty("motor") int motor, @JsonProperty("aderencia") int aderencia,
                         @JsonProperty("turbo") int turbo) {
            this.motor = motor;
            this.aderencia = aderencia;
            this.turbo = turbo;
        }
    }
}
