#!/usr/bin/env bash
# Testa scripts/verificar-politica-testes.sh (SPEC-01 E05): um exemplo aceito de cada categoria do ADR-015
# e as categorias proibidas recusadas. Monta árvores temporárias; não toca no código do repositório.
set -euo pipefail
SCRIPT="$(cd "$(dirname "$0")" && pwd)/verificar-politica-testes.sh"
P=br/com/nord_tool_backend
falhas=0

# arvore <arquivo>... : cria uma raiz temporária com os arquivos (conteúdo após '=') e imprime o caminho.
arvore() {
  local raiz; raiz=$(mktemp -d)
  mkdir -p "$raiz/src/main/java/$P/service/impl" "$raiz/src/test/java/$P"
  printf 'public interface ExemploService {}\n' >"$raiz/src/main/java/$P/service/ExemploService.java"
  printf 'public class ExemploServiceImpl implements ExemploService {}\n' >"$raiz/src/main/java/$P/service/impl/ExemploServiceImpl.java"
  local item caminho conteudo
  for item in "$@"; do
    caminho=${item%%=*}; conteudo=${item#*=}
    [ "$caminho" = "$item" ] && conteudo="class X {}"
    mkdir -p "$raiz/$(dirname "$caminho")"
    printf '%s\n' "$conteudo" >"$raiz/$caminho"
  done
  echo "$raiz"
}

espera() { # espera <ok|falha> <descrição> <arquivos>...
  local esperado=$1 descricao=$2 raiz codigo=0; shift 2
  raiz=$(arvore "$@")
  RAIZ_POLITICA="$raiz" bash "$SCRIPT" >/dev/null 2>&1 || codigo=$?
  if { [ "$esperado" = ok ] && [ $codigo -eq 0 ]; } || { [ "$esperado" = falha ] && [ $codigo -ne 0 ]; }; then
    echo "ok   - $descricao"
  else
    echo "FALHOU - $descricao (esperado $esperado, saída $codigo)"; falhas=$((falhas + 1))
  fi
  rm -rf "$raiz"
}

T=src/test/java/$P
M=src/main/java/$P

espera ok "unitário de ServiceImpl" "$T/service/impl/ExemploServiceImplTest.java"
espera ok "guarda de segurança nova com contexto Spring" "$T/guard/NovaGuardTest.java=@SpringBootTest class NovaGuardTest {}"
espera ok "domínio com a classe correspondente" "$M/domain/Valor.java" "$T/domain/ValorTest.java"
espera ok "integração Testcontainers da classe correspondente" "$M/repository/UsuarioRepository.java" "$T/repository/UsuarioRepositoryIT.java=@Testcontainers @DataJdbcTest class UsuarioRepositoryIT {}"
espera ok "benchmark JMH da classe correspondente" "src/jmh/java/$P/service/impl/ExemploServiceImplBenchmark.java"
espera ok "apoio em support/" "$T/support/Fixtures.java"

espera falha "teste de controller" "$M/controller/ExemploController.java" "$T/controller/ExemploControllerTest.java"
espera falha "teste de DTO" "$T/dto/ExemploDtoTest.java"
espera falha "domínio sem classe correspondente" "$T/domain/InexistenteTest.java"
espera falha "*IT sem classe correspondente" "$T/repository/InexistenteRepositoryIT.java"
espera falha "contexto Spring fora de guardas e *IT" "$T/service/impl/ExemploServiceImplTest.java=@SpringBootTest class ExemploServiceImplTest {}"
espera falha "benchmark sem classe correspondente" "src/jmh/java/$P/service/InexistenteBenchmark.java"
espera falha "*IT de controller (fora de repository/)" "$M/controller/ExemploController.java" "$T/controller/ExemploControllerIT.java=@Testcontainers @SpringBootTest class ExemploControllerIT {}"
espera falha "*IT de service (fora de repository/)" "$T/service/impl/ExemploServiceImplIT.java"
espera falha "arquivo em src/jmh fora do padrão" "src/jmh/java/$P/Utilitario.java"
espera falha "ServiceImplTest sem ServiceImpl" "$T/service/impl/OutroServiceImplTest.java"

[ $falhas -eq 0 ] || { echo "$falhas caso(s) falharam."; exit 1; }
echo "Todos os casos da política de testes passaram."
