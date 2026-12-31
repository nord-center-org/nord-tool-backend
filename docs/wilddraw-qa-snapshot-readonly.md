# QA opt-in do snapshot de leitura Wilddraw

O CI normal não exige PostgreSQL para esta guarda. Só é habilitada com
`WILDDRAW_PG_READONLY_QA=true`. Nunca use uma instância compartilhada ou de
produção. O teste recusa conexões diferentes de 127.0.0.1, portas fora de
49152–65535, nomes fora do padrão QA e identidade de diretório divergente.

## Preparação isolada

1. Inicialize um cluster novo em uma pasta de nome `wilddraw-qa-<identificador>/cluster`.
   Escute somente em loopback; use usuário descartável no padrão `qa_<identificador>`.
2. Em um banco novo de nome `wd_qa_readonly_<identificador>`, crie somente
   `nord_tool.usuario` sintético e aplique as migrações 140–157 do repositório SQL
   revisado. O ledger esperado é exatamente `18|140|157`. Não clone um banco real.
3. No banco novo, crie somente a tabela de prova:

   ```sql
   CREATE TABLE nord_tool.qa_readonly_probe(id int PRIMARY KEY, nr_rev int NOT NULL);
   INSERT INTO nord_tool.qa_readonly_probe VALUES (1, 0);
   ```

4. Exporte `WILDDRAW_PG_READONLY_QA=true`, `WILDDRAW_PG_READONLY_DATABASE`,
   `WILDDRAW_PG_READONLY_USER`, `WILDDRAW_PG_READONLY_PORT` e
   `WILDDRAW_PG_READONLY_DATA_DIR` (diretório absoluto retornado por
   `SHOW data_directory`, verificado antes do teste). Se o cluster de QA
   exigir senha, forneça `WILDDRAW_PG_READONLY_PASSWORD` somente ao processo.
   Execute `mvn -Dtest=WilddrawSnapshotPostgresGuardTest test` isoladamente.
   Não exponha credenciais em logs ou argumentos de linha de comando.

A guarda verifica o modo somente leitura real do PostgreSQL, isolamento
REPEATABLE READ, a visibilidade estável durante uma escrita concorrente,
recusa de SELECT FOR UPDATE (SQLSTATE 25006) e CAS posterior com um único
vencedor. O teste deixa a revisão da sua única linha em 2; uma reexecução usa
novo clone sintético, nunca restaura dados por cima de um teste anterior.
Encerre o cluster descartável ao finalizar.

## Evidência de validação anterior

Candidato v9: `947853d639572163c7cd8fd72f7ab04e7d1e60a7`
(árvore `ebd2f0c1b5dcfb9c7d8b3bd3601fc2691c5eb9ba`). Migrações 140–157
conferidas com a mescla SQL `c1db4a01693651c434655f886258955157f82352`.
A rodada sintética anterior executou 11 métodos (10 das nove classes
PostgreSQL existentes e a prova explícita de snapshot), sem falhas nem
skips. A prova explícita original usou rota de QA temporária; esta versão
portável generaliza somente os parâmetros e verifica a identidade antes da escrita.

SHA-256 dos registros originais (não contêm credenciais de produção):
- Resultado JUnit: `0f57e31f4bd6984ec8cb654e119a644178f2b49999f92826b4ac45c0a3efabab`.
- Registro PostgreSQL sintético: `8a0da0f0ffcc357883a0e3f1815b5212a46bca25e150aea1580a3cfa637e6914`.
- Fonte original de prova: `e59837bc78ebd421b61ef3954685976d66dc12dff3efeb34eb7387a06273ee86`.
- Compilação focal: `c75a5f05b30ad2ffb1897d4bd4423d545d3fa3c58df52961605778af9278ff5f`.
