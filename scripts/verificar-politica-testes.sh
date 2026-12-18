#!/usr/bin/env bash
# Gate da política de testes e da convenção de serviços (steering/nord-tool-backend do nord-center-infra-agent).
# Categorias permitidas (ADR-015 da infra, SPEC-01 E05, nomes da resposta P6):
#   *ServiceImplTest.java          unitário do ServiceImpl correspondente;
#   guard/*GuardTest.java          guardas de segurança (podem subir contexto Spring);
#   domain/**/*Test.java           entidades e objetos de valor do pacote domain correspondente;
#   *IT.java                       integração com Testcontainers (repository, RLS, concorrência), da classe correspondente;
#   src/jmh/java/**/*Benchmark.java benchmarks JMH, só no profile jmh;
#   support/                       apoio sem @Test.
# Falha em qualquer outro teste, teste sem classe correspondente, contexto Spring fora de guardas e *IT,
# *Service concreto ou *ServiceImpl sem interface.
# RAIZ_POLITICA troca a raiz conferida (usado por scripts/verificar-politica-testes.test.sh).
set -euo pipefail
cd "${RAIZ_POLITICA:-$(dirname "$0")/..}"

erros=0
falha() { echo "::error::$1"; erros=$((erros + 1)); }

BASE=src/test/java/br/com/nord_tool_backend
MAIN=src/main/java/br/com/nord_tool_backend

# Classe de src/main correspondente a um teste: mesmo pacote relativo, nome sem o sufixo.
correspondente() {
  local teste=$1 sufixo=$2 rel
  rel=${teste#src/test/java/}
  [ -f "src/main/java/${rel%"$sufixo"}.java" ]
}

while IFS= read -r arquivo; do
  case "$arquivo" in
    */support/*) ;;
    *ServiceImplTest.java) ;;
    "$BASE"/guard/*GuardTest.java) ;;
    "$BASE"/domain/*Test.java)
      correspondente "$arquivo" Test.java || falha "Teste de domínio sem classe correspondente em $MAIN/domain: $arquivo" ;;
    *IT.java)
      correspondente "$arquivo" IT.java || falha "Teste de integração sem classe correspondente em src/main (mesmo pacote): $arquivo" ;;
    *)
      falha "Teste fora da política: $arquivo (só *ServiceImplTest, guard/*GuardTest, domain/*Test, *IT e support/)"
      ;;
  esac
done < <(find src/test/java -name '*.java' | sort)

while IFS= read -r teste; do
  classe=$(basename "$teste" Test.java)
  find src/main/java -name "$classe.java" | grep -q . || falha "Sem classe correspondente em src/main: $teste"
done < <(find src/test/java -name '*ServiceImplTest.java' | sort)

while IFS= read -r arquivo; do
  case "$arquivo" in
    "$BASE"/guard/*GuardTest.java|*IT.java) ;;
    *) falha "Contexto Spring/integração fora das guardas e dos *IT: $arquivo" ;;
  esac
done < <(grep -rlE '@(SpringBootTest|WebMvcTest|JdbcTest|DataJdbcTest|Testcontainers)' src/test/java || true)

if [ -d src/jmh ]; then
  while IFS= read -r arquivo; do
    case "$arquivo" in
      src/jmh/java/*Benchmark.java) ;;
      *) falha "Fora do padrão de benchmark JMH (src/jmh/java/**/*Benchmark.java): $arquivo" ;;
    esac
  done < <(find src/jmh -type f -name '*.java' | sort)
fi

while IFS= read -r arquivo; do
  nome=$(basename "$arquivo" .java)
  grep -qE "interface ${nome}\b" "$arquivo" || falha "*Service deve ser interface: $arquivo"
done < <(find src/main/java -name '*Service.java' | sort)

while IFS= read -r arquivo; do
  nome=$(basename "$arquivo" .java)
  grep -qE "class ${nome} implements [A-Za-z]+Service\b" "$arquivo" || falha "*ServiceImpl deve implementar um *Service: $arquivo"
done < <(find src/main/java -name '*ServiceImpl.java' | sort)

if [ "$erros" -gt 0 ]; then
  echo "Política de testes/serviços violada ($erros problema(s))."
  exit 1
fi
echo "Política de testes e convenção de serviços OK."
