# Lugia v3 — executor local de orquestração (piloto)

No módulo Lugia > Orquestrar, um ADMIN prepara um pedido, escolhe entre
ChatGPT/Codex, Claude, Gemini (Antigravity) e OpenCode e aprova explicitamente
o envio. Cada executor devolve sua análise ao mesmo cartão. Não use o modo
agente antigo para tentar recriar este fluxo. Nenhuma etapa edita repositórios,
mescla PR, publica em redes ou executa deploy neste piloto.

## Servidor

Habilite apenas em testes primeiro:
- `NORD_LUGIA_ORQUESTRACAO_HABILITADA=true`.
- `NORD_LUGIA_ORQUESTRACAO_DIRETORIO=/volume-privado/lugia-fila`.
- Uma instância do backend, disco persistente privado e acesso só ao usuário
  do serviço. A fila e a reserva de etapas sobrevivem ao restart; prazo de
  reserva de 12 minutos, sem repetir automaticamente envios incertos.
- Nenhum formulário pede token de provedor. Use a sessão do mesmo
  administrador em `NORD_ORQUESTRADOR_TOKEN`; ela deve ser fornecida no
  ambiente local do runner e renovada por canal oficial. Não copie o token
  para arquivo, histórico de comandos, chat, log ou variáveis públicas.
- O limite da fila é por conta. Não é mecanismo de coordenação distribuída
  para múltiplas instâncias. Prepare política de retenção antes de ativar.

## Conectar em ordem

Configure um perfil separado do seu computador pessoal para cada CLI,
sem tokens GitHub nem chaves de API, sem diretório de trabalho de cliente,
com gasto adicional desabilitado. Faça o login oficial e verifique limites
em cada ferramenta antes de habilitar o perfil. Claude Code e uso não
interativo podem depender do plano e de uma cota própria; não são cobertos
só por existir um login web. A integração Google usa `agy` (Antigravity),
não o login pessoal do Gemini CLI antigo. Configure strict no Antigravity,
negando escrita, shell e MCP por padrão; não use permissões ignoradas.
Se o programa não estiver instalado, a sessão expirar, o limite acabar, ou
a edição instalada não suportar o modo necessário, a tarefa fica indisponível.
Não use API paga como fallback.

Copie `config.exemplo.json` a uma localização privada, corrija a URL oficial
da API e os perfis, e ligue um de cada vez. Caminho do executável nativo pode
ser informado com `executavel` (absoluto, não .cmd, .bat ou .ps1).
OpenCode exige um modelo Zen marcado gratuito e validado pelo operador.
Com Node 20+:
```sh
node bridge.mjs config.local.json
node --test bridge.test.mjs
```
O primeiro comando executa uma rodada (uma tarefa elegível por provedor).
Só agende recorrência depois de verificar as 4 conexões com prompts de teste.
Não execute no diretório de um repositório; o runner usa diretórios vazios.
O processo de cada CLI não recebe o token administrativo do NordTool.

A suíte simula os quatro provedores, inclusive indisponibilidade por cota.
Não comprova que qualquer conta real está conectada. Não habilite em produção
antes de testar aprovação, isolamento de usuário, reinício, cancelamento e
login de cada provedor em ambiente de homologação.

## Piloto: manutenção assistida de metadados

No executor de homologação, acrescente `"manutencao": {"ligada": true, "indexPublico": "<caminho absoluto>/index.html"}` à configuração privada. Use somente o HTML público local do frontend; não aponte para área autenticada, arquivo de cliente ou versão produtiva. Em Lugia > Orquestrar, um ADMIN cria uma solicitação para Codex com o conteúdo exato `[manutencao:meta-publica-v1]` e autoriza a etapa.

A rodada lê só as três descrições públicas relacionadas, solicita uma descrição em JSON, confere estrutura e consistência e devolve no mesmo cartão uma proposta comparável com a versão original. A rodada não grava HTML, não faz commit, não abre PR e não publica. Desativado por padrão. Configure opcionalmente o modelo do Codex no perfil (`"modelo"`), somente depois de verificar a conta e o limite.

Validação local: `node --test bridge.test.mjs manutencao.test.mjs`. Para conferir um diff aprovado, use `git apply --check --unidiff-zero` no frontend correto e compare a base indicada com o arquivo. Não ligue agendamento nativo antes da homologação de uma rodada real pelo cartão.
