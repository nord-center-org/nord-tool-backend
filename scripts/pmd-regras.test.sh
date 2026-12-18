#!/usr/bin/env bash
# Testa as regras próprias do PMD (config/pmd/regras.xml, SPEC-01 E10): numa cópia de src/main, uma classe com
# @Autowired em campo reprova o `mvn pmd:check` com a regra InjecaoEmCampo, e uma com injeção pelo construtor não
# entra no relatório. Não toca no código do repositório. Uso: bash scripts/pmd-regras.test.sh
set -euo pipefail
raiz="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
P=br/com/nord_tool_backend
copia="$(mktemp -d)"
trap 'rm -rf "$copia"' EXIT
mkdir -p "$copia/src"
cp -r "$raiz/pom.xml" "$raiz/config" "$copia/"
cp -r "$raiz/src/main" "$copia/src/"
mkdir -p "$copia/src/main/java/$P/zzteste"
cat >"$copia/src/main/java/$P/zzteste/ZzInjecaoEmCampo.java" <<JAVA
package br.com.nord_tool_backend.zzteste;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;

public class ZzInjecaoEmCampo {
    @Autowired
    private Environment ambiente;

    public String perfil() {
        return ambiente.getActiveProfiles()[0];
    }
}
JAVA
cat >"$copia/src/main/java/$P/zzteste/ZzInjecaoPeloConstrutor.java" <<JAVA
package br.com.nord_tool_backend.zzteste;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;

public class ZzInjecaoPeloConstrutor {
    private final Environment ambiente;

    @Autowired
    public ZzInjecaoPeloConstrutor(Environment ambiente) {
        this.ambiente = ambiente;
    }

    public String perfil() {
        return ambiente.getActiveProfiles()[0];
    }
}
JAVA

codigo=0
(cd "$copia" && mvn -B compile pmd:check >"$copia/saida.log" 2>&1) || codigo=$?
falhas=0
confere() { # confere <descrição> <condição...>
  if "${@:2}"; then echo "ok   - $1"; else echo "FALHA - $1"; falhas=$((falhas + 1)); fi
}
violacoes() { # violacoes <arquivo>: quantas InjecaoEmCampo o relatório aponta nesse arquivo
  python3 - "$copia/target/pmd.xml" "$1" <<'PY'
import sys, xml.etree.ElementTree as ET
ns = "{http://pmd.sourceforge.net/report/2.0.0}"
total = sum(1 for f in ET.parse(sys.argv[1]).getroot().iter(ns + "file") if f.get("name").endswith(sys.argv[2])
            for v in f.iter(ns + "violation") if v.get("rule") == "InjecaoEmCampo")
print(total)
PY
}
confere "o pmd:check reprova" test "$codigo" -ne 0
confere "a mensagem cita a regra InjecaoEmCampo" grep -q "InjecaoEmCampo" "$copia/saida.log"
confere "@Autowired em campo é apontado" test "$(violacoes ZzInjecaoEmCampo.java)" = 1
confere "@Autowired no construtor não é apontado" test "$(violacoes ZzInjecaoPeloConstrutor.java)" = 0
confere "nenhuma outra classe é apontada" test "$(violacoes .java)" = 1
[ "$falhas" -eq 0 ] || { tail -20 "$copia/saida.log"; exit 1; }
echo "pmd-regras: todos os casos passaram."
