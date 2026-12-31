package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.ConflitoException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Caixa interna, opt-in e efêmera, vinculada à conta autenticada e à instância
 * da sala. Acessar apenas sob o monitor do GameSalaServiceImpl. Sem push ou diretório público. */
final class GameSalaAvisosWilddraw {
    private static final Duration VALIDADE_CODIGO = Duration.ofHours(24);
    private static final int MAX_CONTAS = 4096, MAX_AVISOS = 16, MAX_ENVIOS = 5;
    private final Map<Long, Preferencia> contas = new HashMap<>();
    private final Map<String, Long> codigos = new HashMap<>();
    private final Map<Long, Limite> limites = new HashMap<>();

    static final class Preferencia {
        final String codigo;
        Instant vence;
        final List<Aviso> avisos = new ArrayList<>();
        Preferencia(String codigo, Instant vence) { this.codigo = codigo; this.vence = vence; }
    }

    static final class Aviso {
        final String id, sala, anfitriao, token;
        final Object instancia;
        final Long remetente;
        final Instant vence;
        boolean encerrado;
        Aviso(String id, String sala, String anfitriao, String token, Object instancia, Long remetente, Instant vence) {
            this.id=id; this.sala=sala; this.anfitriao=anfitriao; this.token=token;
            this.instancia=instancia; this.remetente=remetente; this.vence=vence;
        }
    }

    private static final class Limite {
        final Instant vence;
        int envios;
        Limite(Instant vence) { this.vence=vence; }
    }

    private static String codigo(SecureRandom random) {
        byte[] bytes = new byte[16]; random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    void limpar(Instant agora) {
        for (Long conta : new ArrayList<>(contas.keySet())) {
            Preferencia p = contas.get(conta);
            if (!agora.isBefore(p.vence)) { contas.remove(conta); codigos.remove(p.codigo); }
            else p.avisos.removeIf(a -> !agora.isBefore(a.vence));
        }
        limites.entrySet().removeIf(e -> !agora.isBefore(e.getValue().vence));
    }

    Preferencia preferencia(Long conta, boolean habilitar, Instant agora, SecureRandom random) {
        limpar(agora);
        Preferencia p = contas.get(conta);
        if (!habilitar) {
            if (p != null) { contas.remove(conta); codigos.remove(p.codigo); }
            return null;
        }
        if (p == null) {
            if (contas.size() >= MAX_CONTAS) throw new ConflitoException("Avisos temporariamente indisponíveis.");
            String c;
            do { c = codigo(random); } while (codigos.containsKey(c));
            p = new Preferencia(c, agora.plus(VALIDADE_CODIGO));
            contas.put(conta,p); codigos.put(c,conta);
        } else p.vence = agora.plus(VALIDADE_CODIGO);
        return p;
    }

    Preferencia consultar(Long conta, Instant agora) {
        limpar(agora);
        return contas.get(conta);
    }

    void convidar(Long remetente, String destino, String sala, String anfitriao, String token,
                  Object instancia, Instant vence, Instant agora, SecureRandom random) {
        limpar(agora);
        if (!limites.containsKey(remetente) && limites.size() >= MAX_CONTAS) throw indisponivel();
        Limite l = limites.computeIfAbsent(remetente, k -> new Limite(agora.plusSeconds(60)));
        if (++l.envios > MAX_ENVIOS) throw indisponivel();
        if (destino == null || !destino.matches("^[A-Za-z0-9_-]{22}$") || !agora.isBefore(vence)) throw indisponivel();
        Long id = codigos.get(destino);
        if (id == null || id.equals(remetente)) throw indisponivel();
        Preferencia p = contas.get(id);
        if (p == null) throw indisponivel();
        // A mesma sala e o mesmo remetente não ressuscitam um aviso dispensado.
        int existente=-1;
        for(int i=0;i<p.avisos.size()&&existente<0;i++) {
            Aviso a=p.avisos.get(i);
            if(a.instancia==instancia&&a.remetente.equals(remetente)) existente=i;
        }
        if(existente>=0) {
            Aviso a=p.avisos.get(existente);
            if(!a.encerrado&&(!Objects.equals(a.token,token)||!a.vence.equals(vence)))
                p.avisos.set(existente,new Aviso(a.id,sala,anfitriao,token,instancia,remetente,vence));
            return;
        }
        if (p.avisos.size() >= MAX_AVISOS) throw indisponivel();
        String c;
        do { c=codigo(random); } while (existe(p,c));
        p.avisos.add(new Aviso(c,sala,anfitriao,token,instancia,remetente,vence));
    }

    private static boolean existe(Preferencia p, String id) {
        return p.avisos.stream().anyMatch(a -> a.id.equals(id));
    }

    Aviso encontrar(Long conta, String id, Instant agora) {
        Preferencia p = consultar(conta,agora);
        if (p == null || id == null || !id.matches("^[A-Za-z0-9_-]{22}$")) return null;
        return p.avisos.stream().filter(a -> !a.encerrado && Objects.equals(a.id,id)).findFirst().orElse(null);
    }

    void encerrar(Aviso a) { if (a != null) a.encerrado=true; }
    // Consome o aviso somente depois de uma conexao autenticada realmente admitida.
    void encerrarNaSala(Long conta,Object instancia,Instant agora) {
        Preferencia p=consultar(conta,agora);
        if(p!=null)p.avisos.stream().filter(a->a.instancia==instancia).forEach(this::encerrar);
    }
    private static ConflitoException indisponivel() {
        return new ConflitoException("Não foi possível entregar o convite. Confira o código ou tente depois.");
    }
}
