package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.NaoEncontradoException;
import lombok.Value;
import java.time.*;
import java.util.regex.Pattern;

final class WilddrawCalendario {
    static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");
    private static final Pattern MENSAL = Pattern.compile("mensal-(20[0-9]{2})-(0[1-9]|1[012])");
    private static final Pattern FESTIVAL = Pattern.compile("festival-(junino|aboboras|lanternas)-(20[0-9]{2})");
    private static final String[][] MESES = {
        {"Pacto da Aurora","selo","geada","4"}, {"Vigília das Máscaras","surto","eclipse","4"},
        {"Despertar das Heras","selo","jardim","5"}, {"O Último Degelo","surto","geada","5"},
        {"Juramento do Arco","selo","eclipse","4"}, {"Ronda das Brasas","surto","jardim","4"},
        {"Sinetes do Inverno","selo","geada","6"}, {"Guarda dos Monólitos","surto","eclipse","6"},
        {"Retorno das Raízes","selo","jardim","3"}, {"Cerco da Primeira Geada","surto","geada","7"},
        {"Relíquia da Lua Velada","selo","eclipse","5"}, {"A Última Colheita","selo","jardim","4"}
    };
    private WilddrawCalendario() { }

    static Edicao obter(String id) {
        var mensal = MENSAL.matcher(id);
        if (mensal.matches()) {
            var mes = YearMonth.of(Integer.parseInt(mensal.group(1)), Integer.parseInt(mensal.group(2)));
            var regra = MESES[mes.getMonthValue() - 1];
            long semente = Integer.toUnsignedLong((mes.getYear() * 12 + mes.getMonthValue()) * 0x9e3779b9);
            return edicao(id, regra[0], regra[1], regra[2], mes.atDay(1), mes.plusMonths(1).atDay(1),
                    semente, Integer.parseInt(regra[3]), 3);
        }
        var festa = FESTIVAL.matcher(id);
        if (!festa.matches()) {
            throw new NaoEncontradoException("Edição de Wilddraw não encontrada");
        }
        int ano = Integer.parseInt(festa.group(2));
        long semente = Integer.toUnsignedLong(id.hashCode() * 0x9e3779b9);
        switch (festa.group(1)) {
            case "junino": return edicao(id, "Arraial das Fogueiras", "surto", "jardim",
                    LocalDate.of(ano, 6, 15), LocalDate.of(ano, 7, 1), semente, 5, 5);
            case "aboboras": return edicao(id, "Noite das Abóboras", "selo", "eclipse",
                    LocalDate.of(ano, 10, 24), LocalDate.of(ano, 11, 3), semente, 5, 5);
            default: return edicao(id, "Vigília das Lanternas", "surto", "geada",
                    LocalDate.of(ano, 12, 15), LocalDate.of(ano + 1, 1, 7), semente, 5, 5);
        }
    }

    private static Edicao edicao(String id,String nome,String modo,String bioma,LocalDate inicio,LocalDate fim,
                                  long semente,int limite,int premios) {
        return new Edicao(id,nome,modo,bioma,inicio.atStartOfDay(BRASILIA).toInstant(),
                fim.atStartOfDay(BRASILIA).toInstant(),semente,limite,premios);
    }

    @Value static class Edicao {
        String id;
        String nome;
        String modo;
        String bioma;
        Instant inicio;
        Instant fim;
        long semente;
        int limite;
        int premios;

        boolean ativa(Instant agora) {
            return !agora.isBefore(inicio) && agora.isBefore(fim);
        }
    }
}
