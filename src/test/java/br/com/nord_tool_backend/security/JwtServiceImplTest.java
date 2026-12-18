package br.com.nord_tool_backend.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.EnumMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceImplTest {

    private static final String CHAVE_A = Base64.getEncoder().encodeToString(
            "chave-a-de-teste-com-mais-de-32-bytes!!".getBytes(StandardCharsets.UTF_8));
    private static final String CHAVE_B = Base64.getEncoder().encodeToString(
            "chave-b-de-teste-com-mais-de-32-bytes!!".getBytes(StandardCharsets.UTF_8));

    private static SecurityProperties props(String chaves, String ativa) {
        return new SecurityProperties(chaves, ativa, "", 15, 12, false);
    }

    private static UsuarioAutenticado usuario(Instant inicio) {
        Map<Modulo, Acao> permissoes = new EnumMap<>(Modulo.class);
        permissoes.put(Modulo.FINANCEIRO, Acao.ESCRITA);
        permissoes.put(Modulo.CASAMENTO, Acao.LEITURA);
        return new UsuarioAutenticado(5L, "a@b.com", "ADMIN", permissoes, 3, inicio);
    }

    @Test
    void emiteEValidaTokenComPermissoesVersaoEInicioDaSessao() {
        JwtService jwt = new JwtServiceImpl(props("a:" + CHAVE_A, ""));
        Instant agora = Instant.now();
        TokenEmitido emitido = jwt.emitir(usuario(agora.minusSeconds(60)), agora);

        UsuarioAutenticado u = jwt.validar(emitido.getToken()).orElseThrow(AssertionError::new);
        assertEquals(5L, u.getId());
        assertEquals(Acao.ESCRITA, u.acao(Modulo.FINANCEIRO));
        assertEquals(Acao.LEITURA, u.acao(Modulo.CASAMENTO));
        assertEquals(Acao.NENHUM, u.acao(Modulo.CAIXINHA));
        assertEquals(3, u.getVersaoSessao());
        assertEquals(agora.minusSeconds(60).getEpochSecond(), u.getInicioSessao().getEpochSecond());
        assertEquals(Duration.ofMinutes(15), Duration.between(agora, emitido.getExpiraEm()));
    }

    @Test
    void expiracaoNuncaPassaDoLimiteAbsolutoDaSessao() {
        JwtService jwt = new JwtServiceImpl(props("a:" + CHAVE_A, ""));
        Instant inicio = Instant.now().minus(Duration.ofHours(12)).plusSeconds(120);
        TokenEmitido emitido = jwt.emitir(usuario(inicio), Instant.now());
        assertEquals(inicio.plus(Duration.ofHours(12)), emitido.getExpiraEm());
    }

    @Test
    void tokenExpiradoAdulteradoOuDeOutraChaveEhRejeitado() {
        JwtService jwt = new JwtServiceImpl(props("a:" + CHAVE_A, ""));
        Instant antigo = Instant.now().minus(Duration.ofHours(1));
        assertFalse(jwt.validar(jwt.emitir(usuario(antigo), antigo).getToken()).isPresent());

        String valido = jwt.emitir(usuario(Instant.now()), Instant.now()).getToken();
        assertFalse(jwt.validar(valido + "x").isPresent());
        assertFalse(jwt.validar("lixo").isPresent());

        JwtService outra = new JwtServiceImpl(props("a:" + CHAVE_B, ""));
        assertFalse(outra.validar(valido).isPresent());
    }

    @Test
    void rotacaoAceitaTokensDaChaveAnteriorEAssinaComAAtiva() {
        JwtService antes = new JwtServiceImpl(props("a:" + CHAVE_A, ""));
        String daChaveA = antes.emitir(usuario(Instant.now()), Instant.now()).getToken();

        JwtService depois = new JwtServiceImpl(props("a:" + CHAVE_A + ";b:" + CHAVE_B, "b"));
        assertTrue(depois.validar(daChaveA).isPresent());
        String daChaveB = depois.emitir(usuario(Instant.now()), Instant.now()).getToken();

        JwtService soB = new JwtServiceImpl(props("b:" + CHAVE_B, ""));
        assertTrue(soB.validar(daChaveB).isPresent());
        assertFalse(soB.validar(daChaveA).isPresent());
    }

    @Test
    void tokenSemEmissorPublicoOuTipoCorretoEhRejeitado() {
        JwtService jwt = new JwtServiceImpl(props("a:" + CHAVE_A, ""));
        String semPublico = Jwts.builder()
                .header().keyId("a").type("at+jwt").and()
                .issuer("nord-tool-backend").subject("5")
                .claim("sv", 0).claim("auth_time", Instant.now().getEpochSecond())
                .expiration(Date.from(Instant.now().plusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(Base64.getDecoder().decode(CHAVE_A)), Jwts.SIG.HS256)
                .compact();
        assertFalse(jwt.validar(semPublico).isPresent());
    }

    /*
     * Token emitido pelo jjwt 0.11.5 (antes da SPEC-03 E02) com a CHAVE_A, kid "a", aud em texto e expiração em
     * 2099. As três partes ficam separadas para o Gitleaks não ler o token de teste como segredo.
     */
    private static final String TOKEN_JJWT_0_11 = String.join(".",
            "eyJraWQiOiJhIiwidHlwIjoiYXQrand0IiwiYWxnIjoiSFMyNTYifQ",
            "eyJpc3MiOiJub3JkLXRvb2wtYmFja2VuZCIsImF1ZCI6Im5vcmQtdG9vbC1mcm9udGVuZCIsInN1YiI6IjUiLCJqdGkiOiI4MTRmNWRhMi1lZT"
                    + "IzLTQ0ZjgtODM3OC03NzMzOTg3YzA0ZTEiLCJlbWFpbCI6ImFAYi5jb20iLCJwZXJmaWwiOiJBRE1JTiIsInBlcm1pc3NvZXMiOlsiRklOQU5D"
                    + "RUlSTzpFU0NSSVRBIl0sInN2IjozLCJhdXRoX3RpbWUiOjQwNzA5MDg4MDAsImlhdCI6NDA3MDkwODgwMCwiZXhwIjo0MDcwOTA5NzAwfQ",
            "ctA_eK7FUcD30-u5K1doDEvxdcwa13uNrJOLehbH-xQ");

    @Test
    void tokenEmitidoPeloJjwtAntigoContinuaValido() {
        JwtService jwt = new JwtServiceImpl(props("a:" + CHAVE_A, ""));
        UsuarioAutenticado u = jwt.validar(TOKEN_JJWT_0_11).orElseThrow(AssertionError::new);
        assertEquals(5L, u.getId());
        assertEquals("a@b.com", u.getEmail());
        assertEquals(Acao.ESCRITA, u.acao(Modulo.FINANCEIRO));
        assertEquals(3, u.getVersaoSessao());
        assertEquals(Instant.parse("2099-01-01T00:00:00Z"), u.getInicioSessao());

        JwtService outra = new JwtServiceImpl(props("a:" + CHAVE_B, ""));
        assertFalse(outra.validar(TOKEN_JJWT_0_11).isPresent());
    }

    @Test
    void tokenNovoContinuaHs256ComKidETipo() {
        JwtService jwt = new JwtServiceImpl(props("a:" + Base64.getEncoder().encodeToString(new byte[64]), ""));
        String token = jwt.emitir(usuario(Instant.now()), Instant.now()).getToken();
        String cabecalho = new String(Base64.getUrlDecoder().decode(token.substring(0, token.indexOf('.'))),
                StandardCharsets.UTF_8);
        assertTrue(cabecalho.contains("\"alg\":\"HS256\""), cabecalho);
        assertTrue(cabecalho.contains("\"kid\":\"a\""), cabecalho);
        assertTrue(cabecalho.contains("\"typ\":\"at+jwt\""), cabecalho);
        assertTrue(jwt.validar(token).isPresent());
    }

    @Test
    void configuracaoDeChaveInvalidaFalhaNaSubida() {
        assertThrows(IllegalStateException.class, () -> new JwtServiceImpl(props("", "")));
        assertThrows(IllegalStateException.class, () -> new JwtServiceImpl(props("a:" + Base64.getEncoder().encodeToString(new byte[16]), "")));
        assertThrows(IllegalStateException.class, () -> new JwtServiceImpl(props("a:" + CHAVE_A + ";b:" + CHAVE_B, "")));
        assertThrows(IllegalStateException.class, () -> new JwtServiceImpl(props("a:" + CHAVE_A, "x")));
        assertThrows(IllegalStateException.class, () -> new JwtServiceImpl(props("semdoispontos", "")));
        assertThrows(IllegalStateException.class, () -> new JwtServiceImpl(props("a:" + CHAVE_A + ";a:" + CHAVE_B, "a")));
        assertThrows(IllegalStateException.class, () -> new JwtServiceImpl(
                new SecurityProperties("", "", "curto", 15, 12, false)));
    }

    @Test
    void chaveTemporariaSoQuandoPermitidaESegredoLegadoContinuaAceito() {
        assertDoesNotThrow(() -> new JwtServiceImpl(new SecurityProperties("", "", "", 15, 12, true)));
        JwtService legado = new JwtServiceImpl(new SecurityProperties("", "", "segredo-legado-com-mais-de-32-bytes!!", 15, 12, false));
        assertTrue(legado.validar(legado.emitir(usuario(Instant.now()), Instant.now()).getToken()).isPresent());
    }
}
