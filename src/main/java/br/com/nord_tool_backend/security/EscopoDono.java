package br.com.nord_tool_backend.security;

import br.com.nord_tool_backend.exception.NaoAutenticadoException;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * De quem são os dados das telas pessoais que nasceram compartilhadas (Gestão financeira e Casamento).
 * Quem é do perfil Básico (conta criada pela própria pessoa) só enxerga os próprios dados: o dono é o seu id.
 * Os demais perfis continuam vendo os dados da equipe, como sempre foi: o dono é nulo.
 * Sem usuário logado, recusa (nunca cai no escopo da equipe por engano).
 */
@Component
public class EscopoDono {

    public static final String PERFIL_BASICO = "BASICO";

    private final UsuarioAtualProvider usuario;
    private final boolean basicoHabilitado;

    public EscopoDono(UsuarioAtualProvider usuario,
                      @Value("${nord.dados.por.dono.basico.habilitado:false}") boolean basicoHabilitado) {
        this.usuario = usuario;
        this.basicoHabilitado = basicoHabilitado;
    }

    /** Nulo = dados da equipe; preenchido = só os dados da própria conta Básica. */
    public Long dono() {
        UsuarioAutenticado u = usuario.atual().orElseThrow(() -> new NaoAutenticadoException("Sessão inválida"));
        if (!PERFIL_BASICO.equals(u.getPerfil())) return null;
        if (!basicoHabilitado) {
            throw new AcessoNegadoException("Dados pessoais indisponíveis durante a migração.");
        }
        Long id = u.getId();
        if (id == null || id <= 0) throw new NaoAutenticadoException("Sessão inválida");
        return id;
    }
}
