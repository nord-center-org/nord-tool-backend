package br.com.nord_tool_backend.service.impl;

import org.springframework.transaction.annotation.Transactional;

import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.domain.PerfilPermissao;
import br.com.nord_tool_backend.exception.NaoAutenticadoException;
import br.com.nord_tool_backend.repository.UsuarioRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.PermissaoCalculator;
import br.com.nord_tool_backend.security.UsuarioAtualProvider;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class AutorizacaoServiceImpl implements AutorizacaoService {

    static final String MSG_SEM_PERMISSAO = "Você não tem permissão para esta ação";

    private final UsuarioAtualProvider usuarioAtual;
    private final UsuarioRepository usuarios;

    @Override
    @Transactional(readOnly = true)
    public UsuarioAutenticado exigir(Modulo modulo, Acao acao) {
        UsuarioAutenticado usuario = exigirAutenticado();
        Acao tem = acaoEfetiva(usuario, modulo);
        if (!tem.atende(acao)) {
            log.info("Acesso negado: {} exige {}:{} (tem {})", usuario, modulo, acao, tem);
            throw new AcessoNegadoException(MSG_SEM_PERMISSAO);
        }
        return usuario;
    }

    /**
     * Um subacesso fora do token é ambíguo: foi negado (o calculador tira do mapa o que é NENHUM) ou o token foi emitido
     * antes de o subacesso existir. Quando o módulo pai do token permitiria o subacesso, quem decide é o banco, a mesma
     * fonte do login; a ausência nunca vale como liberação.
     */
    private Acao acaoEfetiva(UsuarioAutenticado usuario, Modulo modulo) {
        Acao doToken = usuario.acao(modulo);
        if (doToken != Acao.NENHUM || !modulo.subacesso()) return doToken;
        Modulo pai = modulo.pai().orElseThrow();
        if (!usuario.acao(pai).atende(modulo.minimoDoPai())) return Acao.NENHUM;
        return usuarios.buscarPorId(usuario.getId())
                .filter(u -> Boolean.TRUE.equals(u.getInAtivo()))
                .map(u -> {
                    List<PerfilPermissao> base = new ArrayList<>(usuarios.listarPermissoesCargo(u.getIdCargo()));
                    base.addAll(usuarios.listarPermissoes(u.getIdPerfil()));
                    return PermissaoCalculator.resolver(base, usuarios.listarPermissoesUsuario(u.getId()))
                            .getOrDefault(modulo, Acao.NENHUM);
                })
                .orElse(Acao.NENHUM);
    }

    @Override
    public UsuarioAutenticado exigirAutenticado() {
        return usuarioAtual.atual().orElseThrow(() -> new NaoAutenticadoException("Autenticação necessária"));
    }
}
