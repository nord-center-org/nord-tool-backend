# Reprodutibilidade dos verificadores Wilddraw

Os oito bundles preservam exatamente os bytes do candidato validado. As fontes históricas necessárias foram extraídas por dependências transitivas do motor, sem o histórico de trabalho alheio.

Fontes verificadas: [branch isolada de preservação](https://github.com/nord-center-org/nord-tool-frontend/tree/test-wilddraw-replay-fontes-20261230), commit `ba0834f57c1c3fdf81ef5ed1578b2ff7eeeb546e`. Não mesclar essa branch. Cada ZIP tem o manifesto de hashes dos arquivos-fonte.

## Comando de reprodução

Instale Three.js 0.188.0 no ambiente isolado e use Rolldown 1.5.1. Extraia cada ZIP e execute na raiz:

```sh
rolldown <entrada> --platform node --format cjs --minify --file <saida>
```

Para o evento legado use esbuild 0.25.12 em vez de Rolldown:

```sh
esbuild scripts/wilddraw-evento-replay.ts --bundle --platform=node --format=cjs --target=node20 --banner:js='"use strict";' --outfile=wilddraw-evento-replay.cjs
```

| Arquivo | Fonte histórica | Entrada | SHA-256 (LF) |
|---|---|---|---|
| wilddraw-campanha-economia-replay.cjs | `1dc0f2cf4dded79ca25344f2c16931eea54e4ecc` | `scripts/wilddraw-campanha-economia-replay.ts` | `e8dfb4cc907534e067842a57263905a03f95ba0b3c610fdb699ac5e1517e2ea5` |
| wilddraw-campanha-economia-v2-replay.cjs | `e5a612157aa1d6a1fbdea2d450e74779396ac718` | `scripts/wilddraw-campanha-economia-v2-replay.ts` | `d80c5a6024afd707600c4bdf692c4afaf7ac4eb98147fe5c55267254d01b5126` |
| wilddraw-campanha-economia-v3-replay.cjs | `46486288c6de2d7e9a3af10a7fb8468ba59f38d0` | `scripts/wilddraw-campanha-economia-v3-replay.ts` | `d707b4b686a34dc763c0581b96d88e623b956fe2d308806390f2acb4ac9d56e9` |
| wilddraw-campanha-economia-v4-replay.cjs | `22b5785277543e01a2a08ba1a7ea89779b415a72` | `scripts/wilddraw-campanha-economia-v4-replay.ts` | `ec58c3c8aa7f0c7258f6cb2bb04a5738d8268d632264a0480236084078da058a` |
| wilddraw-competicao-motor-v2.1.cjs | `0b941c620a479f859cce9a3a604607b4a6ec4d72` | `scripts/wilddraw-competicao-v2-replay.ts` | `7459e03b443ba54220ec1224332b5d7d5881c74d18d4ee94f88b73263e654b72` |
| wilddraw-competicao-motor-v2.2.cjs | `2b4e90898c2ec8f02a5624876a35064008f72bef` | `scripts/wilddraw-competicao-v22-replay.ts` | `f6ca00cf74859685dc1a35e1e0b854815be2253362dc6b4cf36a69d6ccfbf27d` |
| wilddraw-competicao-motor-v2.3.cjs | `27e418f609ab0458e471a8c9b49e72fec1820eca` | `scripts/wilddraw-competicao-v23-replay.ts` | `8139b890d4875bbb1902365098c036dee39c66454666316e23046925bc7aee4e` |
| wilddraw-evento-replay.cjs | `1776efcde861d973cbe781b1ba3c76e201df32f5` | `scripts/wilddraw-evento-replay.ts` | `2c5dadb8d37a145c8b8c33a078754447f0227d24fa9b212447a81ff68e71366c` |

Todos foram reconstruídos a partir dos ZIPs em diretório limpo, comparados byte a byte com o respectivo blob Git e escaneados. O frontend novo não substitui os verificadores históricos durante a sincronização de partidas. Não alterar os hashes para acomodar uma versão diferente.
