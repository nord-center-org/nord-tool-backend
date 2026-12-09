package br.com.nord_tool_backend.service;

import java.net.URI;
import java.util.Optional;

public interface GithubOAuthService {
    boolean disponivel();
    Optional<Conexao> conexaoAtual();
    Inicio iniciar();
    URI receber(String estado, String codigo, String erro);
    String confirmar(String estado);
    void desconectar();

    final class Inicio {
        private final String url;
        private final String state;

        public Inicio(String url, String state) { this.url = url; this.state = state; }
        public String getUrl() { return url; }
        public String getState() { return state; }
    }

    /** Só para uso entre serviços: nunca é serializada em uma resposta. */
    final class Conexao {
        private final String login;
        private final String token;
        private final String chaveCache;

        public Conexao(String login, String token, String chaveCache) {
            this.login = login; this.token = token; this.chaveCache = chaveCache;
        }
        public String login() { return login; }
        public String token() { return token; }
        public String chaveCache() { return chaveCache; }
    }
}
