#!/usr/bin/env bash
# Gate da política de testes e da convenção de serviços (steering/nord-tool-backend do nord-center-infra-agent).
# Categorias permitidas (ADR-015 da infra, SPEC-01 E05, nomes da resposta P6):
#   *ServiceImplTest.java          unitário do ServiceImpl correspondente;
#   guard/*GuardTest.java          guardas de segurança (podem subir contexto Spring);
#   domain/**/*Test.java           entidades e objetos de valor do pacote domain correspondente;
#   repository/**/*IT.java         integração com Testcontainers, só em repository/ (repository, RLS, concorrência),
#                                  da classe correspondente;
#   src/jmh/java/**/*Benchmark.java benchmarks JMH, só no profile jmh, da classe correspondente de src/main;
#   support/                       apoio sem @Test.
# Falha em qualquer outro teste (inclusive *IT fora de repository/), teste ou benchmark sem classe correspondente, contexto Spring fora de guardas e *IT,
# *Service concreto ou *ServiceImpl sem interface.
# RAIZ_POLITICA troca a raiz conferida (usado por scripts/verificar-politica-testes.test.sh).
set -euo pipefail
cd "${RAIZ_POLITICA:-$(dirname "$0")/..}"

erros=0
falha() { echo "::error::$1"; erros=$((erros + 1)); }

BASE=src/test/java/br/com/nord_tool_backend
MAIN=src/main/java/br/com/nord_tool_backend

# Classe de src/main correspondente a um teste ou benchmark: mesmo pacote relativo, nome sem o sufixo.
correspondente() {
  local teste=$1 sufixo=$2 rel
  rel=${teste#src/test/java/}
  rel=${rel#src/jmh/java/}
  [ -f "src/main/java/${rel%"$sufixo"}.java" ]
}

while IFS= read -r arquivo; do
  case "$arquivo" in
    */support/*) ;;
    *ServiceImplTest.java) ;;
    "$BASE"/guard/*GuardTest.java) ;;
    "$BASE"/domain/*Test.java)
      correspondente "$arquivo" Test.java || falha "Teste de domínio sem classe correspondente em $MAIN/domain: $arquivo" ;;
    "$BASE"/repository/*IT.java)
      correspondente "$arquivo" IT.java || falha "Teste de integração sem classe correspondente em src/main (mesmo pacote): $arquivo" ;;
    *IT.java)
      falha "Teste de integração fora de repository/ (ADR-015: só repository, RLS e concorrência): $arquivo" ;;
    *)
      falha "Teste fora da política: $arquivo (só *ServiceImplTest, guard/*GuardTest, domain/*Test, repository/*IT e support/)"
      ;;
  esac
done < <(find src/test/java -name '*.java' | sort)

while IFS= read -r teste; do
  classe=$(basename "$teste" Test.java)
  find src/main/java -name "$classe.java" | grep -q . || falha "Sem classe correspondente em src/main: $teste"
done < <(find src/test/java -name '*ServiceImplTest.java' | sort)

while IFS= read -r arquivo; do
  case "$arquivo" in
    "$BASE"/guard/*GuardTest.java|"$BASE"/repository/*IT.java) ;;
    *) falha "Contexto Spring/integração fora das guardas e dos *IT de repository/: $arquivo" ;;
  esac
done < <(grep -rlE '@(SpringBootTest|WebMvcTest|JdbcTest|DataJdbcTest|Testcontainers)' src/test/java || true)

if [ -d src/jmh ]; then
  while IFS= read -r arquivo; do
    case "$arquivo" in
      src/jmh/java/*Benchmark.java)
        correspondente "$arquivo" Benchmark.java || falha "Benchmark sem classe correspondente em src/main (mesmo pacote): $arquivo" ;;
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
