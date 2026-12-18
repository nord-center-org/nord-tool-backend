#!/usr/bin/env bash
# Testes de scripts/vulnerabilidades.py (SPEC-03 E05). Roda numa pasta temporária, sem rede.
set -uo pipefail

script="$(cd "$(dirname "$0")" && pwd)/vulnerabilidades.py"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
cd "$tmp"
export HOJE=2027-01-10
falhas=0

caso() { # caso <nome> <saída esperada> <comando...>
  local nome="$1" esperado="$2"; shift 2
  "$@" >saida.txt 2>&1
  local obtido=$?
  if [ "$obtido" = "$esperado" ]; then echo "ok   $nome"; else echo "FALHA $nome (esperado $esperado, obtido $obtido)"; cat saida.txt; falhas=$((falhas + 1)); fi
}

osv_json() { # osv_json <nota> <com correção: sim|nao>
  local eventos='[{"introduced":"0"}]'
  [ "$2" = sim ] && eventos='[{"introduced":"0"},{"fixed":"1.3.12"}]'
  cat >osv.json <<EOF
{"results":[{"packages":[{"package":{"name":"ch.qos.logback:logback-classic","version":"1.2.12"},
"groups":[{"ids":["GHSA-vmq6-5m68-f53m"],"aliases":["CVE-2023-6378","GHSA-vmq6-5m68-f53m"],"max_severity":"$1"}],
"vulnerabilities":[{"id":"GHSA-vmq6-5m68-f53m","affected":[{"package":{"name":"ch.qos.logback:logback-classic"},"ranges":[{"type":"ECOSYSTEM","events":$eventos}]}]}]}]}]}
EOF
}

osv_json 7.1 sim;  caso "HIGH com correção reprova" 1 python3 "$script" osv osv.json
osv_json 9.8 sim;  caso "CRITICAL com correção reprova" 1 python3 "$script" osv osv.json
osv_json 7.1 nao;  caso "HIGH sem correção passa" 0 python3 "$script" osv osv.json
osv_json 6.9 sim;  caso "MEDIUM com correção passa" 0 python3 "$script" osv osv.json
echo '{"results":[]}' >osv.json; caso "sem resultado passa" 0 python3 "$script" osv osv.json

caso "sem arquivos de exceção passa" 0 python3 "$script" excecoes

printf '[[IgnoredVulns]]\nid = "CVE-2026-12345"\nignoreUntil = 2027-02-01\nreason = "Sem versão corrigida compatível; a rota afetada não é exposta."\n' >osv-scanner.toml
caso "OSV dentro do prazo passa" 0 python3 "$script" excecoes
sed -i 's/2027-02-01/2027-01-09/' osv-scanner.toml; caso "OSV vencida reprova" 1 python3 "$script" excecoes
sed -i 's/2027-01-09/2027-03-01/' osv-scanner.toml; caso "OSV com mais de 30 dias reprova" 1 python3 "$script" excecoes
printf '[[IgnoredVulns]]\nid = "CVE-2026-12345"\nignoreUntil = 2027-02-01\n' >osv-scanner.toml
caso "OSV sem justificativa reprova" 1 python3 "$script" excecoes
printf '[[IgnoredVulns]]\nid = "CVE-2026-12345"\nreason = "motivo"\n' >osv-scanner.toml
caso "OSV sem validade reprova" 1 python3 "$script" excecoes
rm osv-scanner.toml

printf '# Corrigida só na imagem da próxima semana.\nCVE-2026-54321 exp:2027-01-20\n' >.trivyignore
caso "Trivy dentro do prazo passa" 0 python3 "$script" excecoes
printf 'CVE-2026-54321 exp:2027-01-20\n' >.trivyignore
caso "Trivy sem justificativa reprova" 1 python3 "$script" excecoes
printf '# motivo\nCVE-2026-54321\n' >.trivyignore
caso "Trivy sem validade reprova" 1 python3 "$script" excecoes
printf '# motivo\nCVE-2026-54321 exp:2027-01-01\n' >.trivyignore
caso "Trivy vencida reprova" 1 python3 "$script" excecoes
printf '# motivo\nqualquer-coisa exp:2027-01-20\n' >.trivyignore
caso "identificador inválido reprova" 1 python3 "$script" excecoes

if [ "$falhas" -gt 0 ]; then echo "vulnerabilidades: $falhas caso(s) falharam."; exit 1; fi
echo "vulnerabilidades: todos os casos passaram."
