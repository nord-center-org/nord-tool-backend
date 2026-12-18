#!/usr/bin/env bash
# Roda localmente os gates bloqueantes do CI deste repositório (SPEC-01 E09), na mesma ordem e com os
# mesmos comandos, para o PR não descobrir no GitHub o que dava para ver antes do push.
#
# Uso: scripts/verificar.sh [base]   (base padrão: origin/develop; numa parte <mãe>-NNN, passe origin/<mãe>)
#
# Gate do CI                                       Aqui
# Pipeline / Build & Testes: política de testes    scripts/verificar-politica-testes.sh e o .test.sh dele
# Pipeline / Build & Testes: build e cobertura     mvn -B clean verify
# Pipeline / Qualidade de Código                   mvn -B compile pmd:check spotbugs:check e scripts/pmd-regras.test.sh
# Pipeline / Secret Scanning                       gitleaks nos commits novos desde a base
# Limite de linhas                                 scripts/limite-linhas.sh <base>
#
# Fora daqui: OSV-Scanner e Trivy só alertam no CI (não reprovam) e precisam de rede e da imagem Docker.
# Precisa de: git, Java 11 (o mesmo do CI), Maven e gitleaks 8.19+. Falta de ferramenta reprova, como no CI.
# Saída: 0 se todos os gates passam; 1 se algum falha (todos rodam e o resumo lista os que falharam);
#        2 se a base não existe.
set -uo pipefail

raiz="$(git rev-parse --show-toplevel)"
cd "$raiz"
base="${1:-origin/develop}"
git rev-parse --verify --quiet "$base^{commit}" >/dev/null || { echo "verificar: base $base não encontrada. Rode: git fetch origin" >&2; exit 2; }

falhas=()
etapa() { # etapa <nome> <comando...>
  local nome="$1"; shift
  echo "▶ $nome"
  if "$@"; then echo "✔ $nome"; else echo "✘ $nome"; falhas+=("$nome"); fi
}
precisa() { command -v "$1" >/dev/null || { echo "  $1 não instalado: $2" >&2; return 1; }; }

politica_testes() {
  bash scripts/verificar-politica-testes.sh && bash scripts/verificar-politica-testes.test.sh
}

maven() {
  precisa mvn "instale o Maven e o Java 11" || return 1
  mvn -B "$@"
}

gitleaks_novos() {
  precisa gitleaks "https://github.com/gitleaks/gitleaks#installing" || return 1
  gitleaks git --redact --no-banner --exit-code 1 --log-opts="$base..HEAD" .
}

etapa "Política de testes e convenção de serviços" politica_testes
etapa "Build, testes e cobertura" maven clean verify
qualidade() { maven compile pmd:check spotbugs:check && bash scripts/pmd-regras.test.sh; }

etapa "Qualidade de Código (PMD e SpotBugs)" qualidade
etapa "Secret Scanning (Gitleaks)" gitleaks_novos
etapa "Limite de linhas" bash scripts/limite-linhas.sh "$base"

echo
if [ "${#falhas[@]}" -eq 0 ]; then
  echo "verificar: todos os gates passaram."
else
  echo "verificar: falharam: ${falhas[*]}"
  exit 1
fi
