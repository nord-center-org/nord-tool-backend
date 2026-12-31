package br.com.nord_tool_backend.service.impl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.SQLException;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** QA exclusivamente opt-in: usa um banco sintético novo, verificando sua identidade antes de qualquer escrita. */
@EnabledIfEnvironmentVariable(named = "WILDDRAW_PG_READONLY_QA", matches = "true")
class WilddrawSnapshotPostgresGuardTest {
    @Test
    void snapshotReadOnlyRecusaLockEPreservaCasConcorrente() throws Exception {
        String banco = obrigatorio("WILDDRAW_PG_READONLY_DATABASE");
        String usuario = obrigatorio("WILDDRAW_PG_READONLY_USER");
        int porta = Integer.parseInt(obrigatorio("WILDDRAW_PG_READONLY_PORT"));
        String diretorio = normalizar(obrigatorio("WILDDRAW_PG_READONLY_DATA_DIR"));
        assertTrue(banco.matches("wd_qa_readonly_[a-z0-9_]{1,32}"), "nome reservado para QA descartável");
        assertTrue(usuario.matches("qa_[a-z0-9_]{1,32}"));
        assertTrue(porta >= 49152 && porta <= 65535, "porta dedicada de QA");
        assertTrue(diretorio.matches("(?i).*/wilddraw-qa-[a-z0-9_-]+/cluster"), "somente cluster descartável identificado");

        var ds = new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:" + porta
                + "/" + banco + "?currentSchema=nord_tool", usuario, System.getenv("WILDDRAW_PG_READONLY_PASSWORD"));
        var jdbc = new JdbcTemplate(ds);
        assertEquals(banco, jdbc.queryForObject("SELECT current_database()", String.class));
        assertEquals(usuario, jdbc.queryForObject("SELECT current_user", String.class));
        assertEquals("127.0.0.1", jdbc.queryForObject("SELECT host(inet_server_addr())", String.class));
        assertEquals(porta, jdbc.queryForObject("SELECT inet_server_port()", Integer.class));
        assertEquals(diretorio, normalizar(jdbc.queryForObject("SHOW data_directory", String.class)));
        assertEquals("18|140|157", jdbc.queryForObject(
                "SELECT count(*)||'|'||min(nr_migracao)||'|'||max(nr_migracao) FROM nord_tool.wilddraw_schema_migracao",
                String.class));
        assertEquals(1, jdbc.queryForObject("SELECT count(*)::integer FROM nord_tool.qa_readonly_probe", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT nr_rev FROM nord_tool.qa_readonly_probe WHERE id=1", Integer.class));

        var tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        try (var pool = Executors.newFixedThreadPool(2)) {
            WilddrawLeituraTransacional.executar(tx, () -> {
                assertEquals("on", jdbc.queryForObject("SHOW transaction_read_only", String.class));
                assertEquals("repeatable read", jdbc.queryForObject("SHOW transaction_isolation", String.class));
                assertEquals(0, jdbc.queryForObject("SELECT nr_rev FROM qa_readonly_probe WHERE id=1", Integer.class));
                try {
                    assertEquals(1, pool.submit(() -> tx.execute(st ->
                            jdbc.update("UPDATE qa_readonly_probe SET nr_rev=1 WHERE id=1 AND nr_rev=0")))
                            .get(5, TimeUnit.SECONDS));
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
                assertEquals(0, jdbc.queryForObject("SELECT nr_rev FROM qa_readonly_probe WHERE id=1", Integer.class));
                return null;
            });
            assertEquals(1, jdbc.queryForObject("SELECT nr_rev FROM qa_readonly_probe WHERE id=1", Integer.class));

            var erro = assertThrows(DataAccessException.class, () -> WilddrawLeituraTransacional.executar(tx,
                    () -> jdbc.queryForObject("SELECT nr_rev FROM qa_readonly_probe WHERE id=1 FOR UPDATE", Integer.class)));
            assertInstanceOf(SQLException.class, erro.getMostSpecificCause());
            assertEquals("25006", ((SQLException) erro.getMostSpecificCause()).getSQLState());

            var inicio = new CountDownLatch(1);
            Callable<Integer> cas = () -> {
                inicio.await();
                return tx.execute(st -> jdbc.update("UPDATE qa_readonly_probe SET nr_rev=2 WHERE id=1 AND nr_rev=1"));
            };
            var a = pool.submit(cas);
            var b = pool.submit(cas);
            inicio.countDown();
            assertEquals(1, a.get(5, TimeUnit.SECONDS) + b.get(5, TimeUnit.SECONDS));
            assertEquals(2, jdbc.queryForObject("SELECT nr_rev FROM qa_readonly_probe WHERE id=1", Integer.class));
            assertEquals("off", tx.execute(st -> jdbc.queryForObject("SHOW transaction_read_only", String.class)));
        }
    }

    private static String obrigatorio(String nome) {
        String valor = System.getenv(nome);
        assertNotNull(valor, "variável de QA obrigatória: " + nome);
        return valor;
    }

    private static String normalizar(String caminho) {
        return caminho.replace('\\', '/').replaceAll("/+$", "");
    }
}
