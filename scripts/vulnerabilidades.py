#!/usr/bin/env python3
"""Gate de vulnerabilidades do backend (SPEC-03 E05).

Uso:
  scripts/vulnerabilidades.py osv <saida.json>   reprova se o OSV-Scanner achou HIGH ou CRITICAL com correção
  scripts/vulnerabilidades.py excecoes           reprova se uma exceção de osv-scanner.toml ou .trivyignore
                                                 não tem justificativa, não tem validade, venceu ou passa de 30 dias

Regras (SPEC-03 P3): toda exceção tem o identificador (CVE ou GHSA), a justificativa e a data de validade,
que fica a no máximo 30 dias de hoje; renovar é mudar a data com nova justificativa, uma vez só (revisão do PR).
Variável HOJE=AAAA-MM-DD troca a data de hoje (testes).
Saída: 0 passa; 1 reprova; 2 uso errado.
"""
import datetime
import json
import os
import re
import sys
import tomllib

PRAZO_MAXIMO = 30
SEVERIDADE_MINIMA = 7.0  # CVSS: 7.0 a 8.9 é HIGH, 9.0 a 10 é CRITICAL
IDENTIFICADOR = re.compile(r"^(CVE-\d{4}-\d{4,}|GHSA(-[23456789cfghjmpqrvwx]{4}){3})$")


def hoje():
    return datetime.date.fromisoformat(os.environ["HOJE"]) if os.environ.get("HOJE") else datetime.date.today()


def severidade(grupo, vulns):
    try:
        return float(grupo.get("max_severity") or 0)
    except ValueError:
        pass
    nomes = {v.get("database_specific", {}).get("severity", "").upper() for v in vulns if v["id"] in grupo["ids"]}
    return 9.0 if "CRITICAL" in nomes else 7.0 if "HIGH" in nomes else 0.0


def tem_correcao(vuln, pacote):
    for afetado in vuln.get("affected", []):
        if afetado.get("package", {}).get("name") not in (None, pacote):
            continue
        for faixa in afetado.get("ranges", []):
            if any("fixed" in evento for evento in faixa.get("events", [])):
                return True
    return False


def osv(caminho):
    with open(caminho, encoding="utf-8") as arquivo:
        dados = json.load(arquivo)
    bloqueantes = []
    for resultado in dados.get("results", []):
        for item in resultado.get("packages", []):
            pacote = item["package"]["name"]
            vulns = item.get("vulnerabilities", [])
            for grupo in item.get("groups", []):
                nota = severidade(grupo, vulns)
                corrigida = any(tem_correcao(v, pacote) for v in vulns if v["id"] in grupo["ids"])
                if nota >= SEVERIDADE_MINIMA and corrigida:
                    nomes = ", ".join(grupo.get("aliases") or grupo["ids"])
                    bloqueantes.append(f"{pacote} {item['package']['version']}: {nomes} (CVSS {nota})")
    for linha in bloqueantes:
        print(f"::error::Vulnerabilidade HIGH/CRITICAL com correção: {linha}")
    if bloqueantes:
        print(f"OSV: {len(bloqueantes)} bloqueante(s). Atualize a dependência ou registre a exceção em osv-scanner.toml.")
        return 1
    print("OSV: nenhuma vulnerabilidade HIGH/CRITICAL com correção disponível.")
    return 0


def conferir_data(origem, ident, data, erros):
    if data is None:
        erros.append(f"{origem}: {ident} sem data de validade.")
        return
    if isinstance(data, datetime.datetime):
        data = data.date()
    if isinstance(data, str):
        try:
            data = datetime.date.fromisoformat(data[:10])
        except ValueError:
            erros.append(f"{origem}: {ident} com data inválida ({data}).")
            return
    if data < hoje():
        erros.append(f"{origem}: a exceção de {ident} venceu em {data}. Corrija a dependência ou renove com nova justificativa.")
    elif (data - hoje()).days > PRAZO_MAXIMO:
        erros.append(f"{origem}: {ident} vale até {data}, mais de {PRAZO_MAXIMO} dias a partir de hoje.")


def conferir_ident(origem, ident, erros):
    if not IDENTIFICADOR.match(ident or ""):
        erros.append(f"{origem}: identificador inválido ({ident!r}); use CVE-AAAA-NNNN ou GHSA-xxxx-xxxx-xxxx.")


def excecoes_osv(caminho, erros):
    if not os.path.exists(caminho):
        return
    with open(caminho, "rb") as arquivo:
        try:
            dados = tomllib.load(arquivo)
        except tomllib.TOMLDecodeError as erro:
            erros.append(f"{caminho}: TOML inválido ({erro}).")
            return
    for regra in dados.get("IgnoredVulns", []):
        ident = regra.get("id")
        conferir_ident(caminho, ident, erros)
        if not str(regra.get("reason", "")).strip():
            erros.append(f"{caminho}: {ident} sem justificativa (reason).")
        conferir_data(caminho, ident, regra.get("ignoreUntil"), erros)


def excecoes_trivy(caminho, erros):
    if not os.path.exists(caminho):
        return
    anterior = ""
    with open(caminho, encoding="utf-8") as arquivo:
        for linha in arquivo:
            linha = linha.strip()
            if not linha:
                anterior = ""
                continue
            if linha.startswith("#"):
                anterior = linha.lstrip("#").strip()
                continue
            partes = linha.split()
            ident = partes[0]
            conferir_ident(caminho, ident, erros)
            if not anterior:
                erros.append(f"{caminho}: {ident} sem justificativa (comentário na linha de cima).")
            datas = [p[4:] for p in partes[1:] if p.startswith("exp:")]
            conferir_data(caminho, ident, datas[0] if datas else None, erros)
            anterior = ""


def excecoes():
    erros = []
    excecoes_osv("osv-scanner.toml", erros)
    excecoes_trivy(".trivyignore", erros)
    for erro in erros:
        print(f"::error::{erro}")
    if erros:
        return 1
    print("Exceções de vulnerabilidade: todas com justificativa e validade de até 30 dias.")
    return 0


def main(argumentos):
    if argumentos[:1] == ["osv"] and len(argumentos) == 2:
        return osv(argumentos[1])
    if argumentos == ["excecoes"]:
        return excecoes()
    print(__doc__, file=sys.stderr)
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
