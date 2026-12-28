package br.com.nord_tool_backend.security;

import br.com.nord_tool_backend.domain.PerfilPermissao;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * SPEC-08 E07: custo de resolver as permissões efetivas, que roda a cada login e a cada troca de cargo.
 * Perfil com uma linha por módulo e um usuário com algumas exceções, como uma conta de obra comum.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
public class PermissaoCalculatorBenchmark {

    private List<PerfilPermissao> doPerfil;
    private List<PerfilPermissao> doUsuario;
    private List<PerfilPermissao> soCuringa;

    @Setup
    public void preparar() {
        doPerfil = new ArrayList<>();
        int i = 0;
        for (Modulo m : Modulo.values()) {
            if (m.subacesso()) continue;
            doPerfil.add(new PerfilPermissao(m.name(), i++ % 3 == 0 ? "ESCRITA" : "LEITURA"));
        }
        doUsuario = List.of(new PerfilPermissao("FINANCEIRO", "NENHUM"), new PerfilPermissao("CRONOGRAMA", "ADMIN"),
                new PerfilPermissao("GAMES_EMULACAO", "NENHUM"), new PerfilPermissao("LUGIA", "ESCRITA"));
        soCuringa = List.of(new PerfilPermissao(Modulo.CURINGA, "ADMIN"));
    }

    @Benchmark
    public Map<Modulo, Acao> perfilCompletoComExcecoes() {
        return PermissaoCalculator.resolver(doPerfil, doUsuario);
    }

    @Benchmark
    public Map<Modulo, Acao> administradorPorCuringa() {
        return PermissaoCalculator.resolver(soCuringa, List.of());
    }
}
