package br.com.nord_tool_backend.security;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.NordHttpEnum;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

import javax.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;

/**
 * Autenticação obrigatória em todas as rotas, exceto login e health (e a documentação no perfil local).
 * A autorização por módulo/ação é decidida nos serviços ({@code AutorizacaoService}).
 */
@Configuration
public class SecurityConfig {

    private static final String API = "/api/v1/nord-tool";

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(10);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, SecurityProperties props,
                                                   JwtAuthenticationFilter jwtFilter, Environment env,
                                                   ObjectMapper mapper) throws Exception {
        boolean local = env.acceptsProfiles(Profiles.of("local"));
        if (props.isAllowEphemeralSecret() && !local) {
            throw new IllegalStateException("nord-tool.security.allow-ephemeral-secret só é permitido no perfil local");
        }

        http.csrf().disable()
                .cors().and()
                .sessionManagement().sessionCreationPolicy(SessionCreationPolicy.STATELESS).and()
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
                .exceptionHandling()
                .authenticationEntryPoint((req, res, ex) ->
                        escreverErro(mapper, res, NordHttpEnum.HTTP_401, "NAO_AUTENTICADO", "Autenticação necessária"))
                .accessDeniedHandler((req, res, ex) ->
                        escreverErro(mapper, res, NordHttpEnum.HTTP_403, "ACESSO_NEGADO", "Acesso negado"));

        http.headers()
                .frameOptions().deny()
                .referrerPolicy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER).and()
                .httpStrictTransportSecurity().includeSubDomains(true).maxAgeInSeconds(31_536_000);
        if (!local) {
            // A API só devolve JSON e arquivos: nenhuma origem pode carregar script ou embutir as respostas.
            http.headers().contentSecurityPolicy("default-src 'none'; frame-ancestors 'none'; sandbox");
        }

        http.authorizeRequests()
                .antMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .antMatchers(HttpMethod.POST, API + "/auth/login", API + "/auth/cadastro",
                        API + "/auth/esqueci-senha", API + "/auth/redefinir-senha", API + "/auth/definir-senha",
                        API + "/auth/confirmar-email", API + "/auth/reenviar-confirmacao",
                        API + "/auth/aparelho/entrar", API + "/auth/aparelho/sair").permitAll()
                .antMatchers(HttpMethod.GET, API + "/health", "/nord-tool/health").permitAll()
                .antMatchers(HttpMethod.GET, API + "/central-equipe/entregas/github/callback").permitAll()
                // Link de integração (Gemini etc.): a chave secreta na URL é a credencial, só leitura do cronograma.
                .antMatchers(HttpMethod.GET, API + "/publico/cronograma/*").permitAll()
                // Marketing: o Instagram busca o vídeo a publicar por um link com código aleatório de uso temporário
                // (vence em 2 horas ou ao terminar de publicar); só o arquivo, sem dado nenhum da conta.
                .antMatchers(HttpMethod.GET, API + "/publico/marketing/midia/*").permitAll()
                // WebSocket das salas de Games: o navegador não manda o token no handshake; o bilhete de uso único
                // (emitido em POST /games/salas, que exige login) autentica a conexão no GameSalaService.
                .antMatchers(HttpMethod.GET, API + "/games/ws").permitAll()
                .antMatchers(HttpMethod.GET, API + "/drumcam/ws").permitAll()
                // Sala de Voz do Drumcam: o bilhete vem de POST /drumcam/voz/salas (ou /entrar), que exige login.
                .antMatchers(HttpMethod.GET, API + "/drumcam/voz/ws").permitAll();
        if (local) {
            http.authorizeRequests().antMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll();
        }
        http.authorizeRequests().anyRequest().authenticated();
        return http.build();
    }

    private static void escreverErro(ObjectMapper mapper, HttpServletResponse res, NordHttpEnum tipo, String cdErro,
                                     String mensagem) throws java.io.IOException {
        res.setStatus(tipo.getStatus().value());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        res.getWriter().write(mapper.writeValueAsString(ApiResponseBody.erro(tipo, cdErro, mensagem)));
    }
}
