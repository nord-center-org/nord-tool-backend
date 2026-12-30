package br.com.nord_tool_backend.service.impl;

import lombok.Value;
import java.time.*;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/** Rules provisioned by the server; never construct these from arbitrary client input. */
@Value
class WilddrawCompeticaoRegra {
    static final String CONTRATO = "wilddraw-competicao-v2";
    static final String PERFIL = "neutro-v1";
    private static final Pattern CODIGO = Pattern.compile("[a-zA-Z0-9][a-zA-Z0-9._-]*");
    private static final Pattern SHA256 = Pattern.compile("[a-f0-9]{64}");
    private static final Set<String> MODOS = Set.of("expedicao","surto","selo","arena","objetivos","cerco","sentinela");
    private static final Set<String> DIFICULDADES = Set.of("facil","medio","dificil");
    private static final Set<String> BIOMAS = Set.of("jardim","geada","eclipse","brejo-sinos","costa-afundada",
            "mina-ambar","desfiladeiro-sal","forja-submersa","picos-vidro","deserto-cinza","falesias-cobre",
            "biblioteca-viva","campo-esporos","bosque-invertido","bastilha-trovao","recife-madreperola",
            "salao-espelhos","pomar-celeste","vale-ossadas","cratera-rubra");
    String edicao;
    String modo;
    String dificuldade;
    String versaoRegra;
    String versaoMotor;
    String bioma;
    long semente;
    Integer limite;
    String perfil;
    String sha256Motor;
    int minimoParticipacao;
    Instant fimEdicao;

    WilddrawCompeticaoRegra(String edicao, String modo, String dificuldade, String versaoRegra,
            String versaoMotor, String bioma, long semente, Integer limite, String sha256Motor,
            int minimoParticipacao, Instant fimEdicao) {
        this.edicao = codigo(edicao, 32);
        this.modo = membro(MODOS, modo);
        this.dificuldade = membro(DIFICULDADES, dificuldade);
        this.versaoRegra = codigo(versaoRegra, 64);
        this.versaoMotor = codigo(versaoMotor, 64);
        this.bioma = membro(BIOMAS, bioma);
        if (semente < 0 || semente > 0xffffffffL || limite != null && (limite < 1 || limite > 100000)
                || sha256Motor == null || !SHA256.matcher(sha256Motor).matches()
                || minimoParticipacao <= 0 || fimEdicao == null) {
            throw new IllegalArgumentException("Regra competitiva invalida");
        }
        this.semente = semente;
        this.limite = limite;
        this.perfil = PERFIL;
        this.sha256Motor = sha256Motor;
        this.minimoParticipacao = minimoParticipacao;
        this.fimEdicao = fimEdicao;
    }

    String particao() {
        // Every string above is restricted to safe ASCII identifiers. This
        // matches JSON.stringify in competicaoWilddraw.ts exactly.
        return "[" + String.join(",", aspas(CONTRATO), aspas(edicao), aspas(modo), aspas(dificuldade),
                aspas(versaoRegra), aspas(versaoMotor), aspas(bioma), Long.toString(semente),
                limite == null ? "null" : limite.toString(), aspas(perfil)) + "]";
    }

    Instant expiraEm(Instant inicio) {
        if (!inicio.isBefore(fimEdicao)) throw new IllegalArgumentException("Edicao encerrada");
        Instant maximo = inicio.plus(Duration.ofHours(2));
        return maximo.isBefore(fimEdicao) ? maximo : fimEdicao;
    }

    static LocalDate diaBrasilia(Instant instante) {
        return instante.atZone(ZoneId.of("America/Sao_Paulo")).toLocalDate();
    }

    boolean premiacaoParticipacao(int pontosVerificados) {
        return pontosVerificados >= minimoParticipacao;
    }

    int topRanking() {
        // The only valid editions are provisioned by the calendar.
        return edicao.startsWith("mensal-") ? 3 : 5;
    }

    private static String aspas(String valor) { return "\"" + valor + "\""; }
    private static String codigo(String valor, int max) {
        if (valor == null || valor.length() > max || !CODIGO.matcher(valor).matches())
            throw new IllegalArgumentException("Codigo invalido");
        return valor;
    }
    private static String membro(Set<String> conjunto, String valor) {
        if (valor == null || !conjunto.contains(valor)) throw new IllegalArgumentException("Valor invalido");
        return valor;
    }

    @Value static class Reserva {
        UUID idTentativa;
        long idUsuario;
        WilddrawCompeticaoRegra regra;
        Instant inicio;
        Instant expiraEm;
        Integer pontosVerificados;

        String situacao(Instant agora) {
            if (pontosVerificados != null) return "finalizada";
            return agora.isBefore(expiraEm) && agora.isBefore(regra.fimEdicao) ? "ativa" : "expirada";
        }

        boolean retomavel(long usuario, String particao, Instant agora) {
            return usuario == idUsuario && !agora.isBefore(inicio)
                    && regra.particao().equals(particao) && situacao(agora).equals("ativa");
        }
    }
}
