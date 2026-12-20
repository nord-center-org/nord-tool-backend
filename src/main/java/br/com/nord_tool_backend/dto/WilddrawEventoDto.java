package br.com.nord_tool_backend.dto;

import lombok.Value;
import java.util.List;
import java.util.UUID;

public final class WilddrawEventoDto {
    private WilddrawEventoDto() { }

    @Value public static class Visao {
        String edicao;
        String nome;
        boolean disponivel;
        boolean jaJogou;
        List<Classificado> ranking;
        List<Premio> premios;
        List<Item> meusPremios;
    }

    @Value public static class Classificado {
        int posicao;
        String nome;
        int pontuacao;
    }

    @Value public static class Item {
        String id;
        String nome;
        String raridade;
    }

    @Value public static class Premio {
        int posicao;
        String id;
        String nome;
        String raridade;
    }

    @Value public static class Tentativa {
        UUID idTentativa;
        String modo;
        String bioma;
        long semente;
        int limite;
    }

    @Value public static class Resultado {
        int pontuacao;
    }
}
