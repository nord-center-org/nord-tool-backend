# Wilddraw - save continuo por conta (draft)

Decisoes do questionario: Q106 um save automatico por conta, salvando tudo; Q107
somente uma partida ativa por conta e retomada em outro aparelho; Q108 permite
campanha offline, mas economia e ranking devem ser autoritativos no servidor e
reconciliados com seguranca. Q110 amplia modos offline e limita somente competicao/trocas; sincronizacao transparente ao reconectar. Nao ativado; nao aplicar a base local (pode ser producao).

## Primeira entrega isolada

SQL 142 independente da competicao V2 141. A chave primaria de wilddraw_save e
id_usuario, nao aparelho nem slot. Revisao 0 significa inexistencia de snapshot.
Cada gravacao completa exige schema 1, revisao-base, UUID de operacao e lease atual.
A transacao inicializa/serializa a unica linha da conta, verifica idempotencia e
CAS, grava revisao+1 e a metadata da operacao no mesmo commit. Reenvio com mesmo
UUID, payload canonico, schema, base e lease recebe a revisao ja aplicada, sem
segunda escrita. UUID reutilizado com outro conteudo e recusado. Conflito retorna
a revisao/snapshot atuais sem mesclar, substituir ou descartar qualquer lado.

Lease de 90s em relogio servidor; heartbeat sugerido a cada 30s. O epoch aumenta
a cada nova sessao. Entrar normalmente nao toma sessao ocupada: o usuario deve
escolher retomada explicita. A confirmacao contem revisao-base da ultima leitura;
se mudou, recarregar e confirmar novamente. Transferir cria novo token e epoch
atomicamente. Repetir o mesmo UUID de transferencia nao cria outro epoch; uma
transferencia antiga nunca recupera lease revogado. GET e conflito nao revelam
token de outra sessao. Token antigo/expirado nao grava nem renova. Se um save antigo
ja tiver sido aplicado, a resposta idempotente reconhece a revisao mas informa
que a sessao nao e mais vigente. O cliente deve pausar a sessao online quando
perder lease. O servidor nao consegue parar fisicamente um aparelho sem internet;
pode, entretanto, impedir efeitos oficiais de uma sessao antiga.

## Schema 1: permitido no snapshot de cliente

Todos os campos possuem allowlist fechada, limites, tipos e versao. JSON canonico
ordena chaves e normaliza numeros. Campos extras (inclusive dentro de objetos)
sao rejeitados, nao descartados silenciosamente.

- preferencias.biotipo, camera zoom/cinematica, som/vibracao,
  avisos de diario: sincronizaveis, nao geram vantagem ou recompensa.
- campanhaLocal: raiz/capitulo/bioma e historico ordenado de capitulos, inclusive
  a atual. E progresso declarado pelo cliente para continuidade local, nao prova
  oficial de desbloqueio/recompensa. O servidor ainda precisa provar progressao
  para recompensas e competicoes. Capitulo suporta inteiro seguro JS; limite do
  array e de transporte, nao numero maximo de capitulos.
- descobertas: biomas/mobs/poderes somente para a colecao visual local; nunca
  concedem dinheiro, XP, itens ou ranking. Validacao de forma e limites; antes de
  conceder conquista oficial, validar IDs reais e evidencia em subsistema dedicado.
- diario: origem narrativa (sem bonus), arcos lidos, pistas e decisoes de historia
  relativos a raiz da campanha, sem efeito economico.
- checkpointLocal: prefixo de replay de campanha solo, versaoMotor, ID da partida,
  raiz/capitulo/bioma e sementes, quadros de entrada compactados. Nao armazena
  vida, atributos, XP, cartas fora do replay, inventario, saldo nem pontuacao.
  Este checkpoint permite preparar retomada de simulacao deterministica quando
  o proprio gravador/reprodutor da campanha for integrado. A prova oficial deve
  ser validada depois; salvar um prefixo nao prova vitoria. Formato V1 usa quadros
  legados de 5 campos; futuras armas/rolamento/coop requerem schema/motor versionado.

Nao incluidos nesta etapa: moedas e diamantes; receitas/loot; XP/atributos;
reforcos; itens, equipamentos/reliquias, consumiveis; titulos oficiais, contratos,
premios de evento, scores, ranking; estado completo de partida de outros modos.
Nao elevar progresso local, descobertas ou checkpoint a fonte oficial para
recompensas. Nao afirmar que todos os saves ja sincronizam: primeiro contrato
e persistencia preparados, sem UI ou migracao.

## Reconciliacao offline segura (proxima entrega)

1. Preservar dados anteriores localmente; nao apagar IndexedDB/localStorage nem
   converter saldo/inventario existente sem politica de migracao e auditoria.
2. Campanha offline continua com checkpoint local e fila de sessoes/eventos
   pendentes. Distinguir na interface recompensas pendentes das confirmadas.
   Sem rede, modos locais funcionam conforme suporte do motor, mas competicao oficial e trocas ficam indisponiveis; nenhuma tentativa de ranking e iniciada ou pontuada. Coop online nao funciona sem rede. Sincronizacao de save deve ocorrer automaticamente ao reconectar, preservando local/pendencias.
3. Antes de ficar offline quando possivel, servidor emite ticket de sessao de
   campanha com conta, seed, versao de motor, regras e loadout autorizado,
   identificador de partida e limites. No retorno, enviar ticket e prova de
   replay/inputs ou evidencia verificavel independente; servidor recalcula
   progresso, drops e custos autorizados. Nunca enviar saldo ou lista de itens
   como autoridade. Para jogo offline iniciado sem ticket valido, preservar
   progresso local, mas manter a economia pendente ate existir regra verificavel;
   nao prometer credito automatico.
4. Ledger de economia, separado do save: eventos unicos por conta e ID de
   partida/resultado, transacoes atomicamente verificadas, registro de origem
   (versao, hash, tentativa/partida e carimbo servidor). Compras conferem saldo
   e ownership no servidor; drops XP/itens calculados no replay autorizado.
   Repeticoes e replay adulterado nao duplicam premio; versoes incompatíveis
   sao recusadas ou preservadas sem efeito oficial. Reconciliacao de campanha
   nao pode virar placar oficial nem usar equipamentos da conta para ranking.
5. Depois de transferir lease, sessao antiga pode enviar fila offline somente
   ao reconciliador separado, com ticket/prova legitimamente emitido antes,
   sem sobrescrever save atual. Politica anti-duplicacao/fencing no ledger
   precisa definir o que e aceito quando ha duas sessoes offline divergentes;
   sem merge cego. Nao aceitar qualquer saldo/score/premio pela API de save.

## Adapter e cliente seguintes

- Rotas propostas (nenhuma exposta ainda): GET save (conta da sessao autenticada),
  POST lease/assumir (base/operacao/transferir), POST lease/renovar, PUT save
  (base/schema/idOperacao/token/epoch/snapshot). Usar GAMES LEITURA/ESCRITA e
  nunca receber ID de conta do cliente. Futuros endpoints de liberar lease ao
  sair e reconciliar ledger sao independentes. A leitura retorna revisao/schema/
  snapshot/timestamp/ocupada; o grant autenticado retorna token/epoch/expiracao
  somente da propria operacao. Resultado de save indica salvo, lease perdido,
  conflito de revisao ou schema incompatível e revisao aplicada.
- Adapter deve limitar corpo bruto ao tamanho de transporte, rejeitar chaves
  duplicadas e JSON trailing, mapear status de conflito e evitar cache HTTP.
  Nao gravar contas de visitante. Nao publicar API antes de revisar/aplicar SQL.
- Debounce de autosave em checkpoints/ondas e menus, nunca a cada frame; gravar
  copia local primeiro e manter fila pendente em falhas. Namespace por conta;
  desaquisicao de outro aparelho deve pausar, nao sobrescrever. Conflitos
  apresentam estado do servidor e preservam o local sem auto-merge. O usuario
  pode retomar a versao servidor confirmada; reconcilia-se economia a parte.
- Integração deve preservar configuracoes globais de gamepad e dispositivo
  (opacidade/posicao) ou definir schema proprio portavel; esta fatia nao copia
  configuracoes gerais do NordTool. Adaptar o gravador de replay do motor atual
  antes de garantir retomada real em outro aparelho.
- SQL em base descartavel aprovada: testar concorrencia real de primeira reserva,
  update CAS e reenvio duplicado; transferencia vs save antigo, expiracao,
  revogacao e isolamento por conta; apagar usuario deve remover os registros.
  Operacoes guardam apenas metadata (nao multiplos slots). Definir retencao
  limitada de metadata considerando retries offline e auditoria, sem executar
  expurgo nem excluir saves de usuarios agora.

Nenhuma base do NordTool acessada, migracao real aplicada, credencial/config alterada ou deploy.

## Evidencia QA isolada em 28/12/2026

- DDL 142 executado em PostgreSQL 17.10 nativo, cluster descartavel de QA em loopback, tabela usuario sintetica. Teste adicional PostgreSQL WASM (PGlite) confirmou reexecucao, PK/FK, checks, CAS, unicidade de metadata, fencing/expiracao, rollback e cascata.
- WilddrawSavePostgresQaGuardTest opt-in: duas conexoes JDBC concorrentes, transacao Spring real, auth sintetica. Primeira aquisicao uma ativa/uma ocupada; retry mesmo UUID uma gravacao, duas operacoes com mesma base apenas uma aplicada; transferencia revoga token anterior; conta 8 isolada; revisao final 3, tres metadatas de save e dois de lease. 1/1 integracao + 7/7 unitarios, Maven offline BUILD SUCCESS; cluster encerrado.
- Antes de repetir, iniciar somente banco de QA vazio e confirmar data_directory e database. O teste foi limitado ao cluster local de QA especifico; generalizar com marcador de isolamento antes do CI. Logs locais wd-q106-ddl142-pglite.log e wd-q106-real-jdbc-final.log. Q106/107/108/110 ainda incompletas: falta API, cliente, checkpoint completo e economia/reconciliacao.


## Adaptador HTTP V1 e transporte (28/12, draft)

- Rotas implementadas em /api/v1/nord-tool/games/wilddraw-save, condicionadas a wilddraw.save.habilitado=true (ausente por padrao, inclusive servico). Nao configurar ambiente real. GET; POST lease/assumir; POST lease/renovar; PUT snapshot. GAMES LEITURA/ESCRITA no servico, nenhuma conta no corpo. JSON tem tamanho, profundidade, numero de tokens, chaves fechadas, duplicatas e trailing tokens rejeitados. 200 e 409 estruturados, no-store, credencial de lease nunca em conflito. Instantes ISO e null explicitos para contrato client; DTO omite lease e snapshot de toString.
- Transporte exclusivo do Wilddraw evita alteracao no apiClient compartilhado. Vincula conta antes/depois da resposta, utiliza sessao NordTool atual e status 409 com snapshot atual sem tratar como sucesso, nao usa fallback vazio se rota faltar. Sem ativacao no hub. Nenhuma integracao economica oficial.

### Inventario de lacunas V1 -> save completo

A leitura dos modulos no FE atual mostra campos que V1 ainda nao representa:
- campanhaWilddraw.ts: historico guarda flags qualidadeCampoV2, objetivosBiomaV1, ondasTaticasV1, arcoNarrativoV1 em CADA capitulo. Nao omitir nem recalcular flags ao restaurar; gerador fixo e replay do capitulo anterior.
- narrativaWilddraw.ts: diario por conta e raiz inclui origem, arcosLidos, capitulosLidos, capitulosPulados, fechosLidos, pistas e decisoes. V1 omite tres listas.
- preferencias: biotipo, camera, som e avisos ja presentes no contrato; HUD (densidade/opacidade), feedback (intensidade/textoGrande), desempenho (perfil/adaptar), tutorial dispensado/completo, cosmeticos e favoritos de loja precisam tratamento explicito. Controles gerais NordTool dependem do dispositivo, nao copiar token/sessao nem chaves globais.
- colecao: descobertas por conta sao chaves individuais validadas contra catalogo; sinergias/segredos/diario de combate e titulos devem distinguir fato visual local de conquista oficial com premio. Restaurar colecao visual nao concede premio oficial.
- checkpoint: autosaveWilddraw.ts em games/comum ja grava estado nativo completo da campanha solo em IndexedDB, CAS, backup, tombstone e legados preservados. V1 aceita apenas prefixo replay de 5 campos e nao reconstitui os novos poderes/armas, rolamento, flags, formas ou fase atual. Portar envelope e estado completo com versao do motor e hash, preservar backup, validar contexto/conta/raiz/capitulo e modo. Estado de simulacao salvo pelo jogador deve ficar local/pratica, nunca servir de prova economica/ranking; validacao de replay oficial separada. Migracao V1->V2 deve ser explicita, CAS, sem perder informacao.
- economia: saldoWilddraw, reforcos/lockEconomia, inventario, evolucao, livro loja/forja/aprimoramentos/familiares/fichas, recompensas capitulo/recorrentes/pendentes e diario/contratos/titulos. Sao atualmente ledger local com recibos e invariantes. Nao transportar saldo ou recibo como autoridade, nao sobrescrever ou apagar registros locais; Q108 exige reconciliacao/ticket/replay oficial e ledger servidor. Nao publicar Q106 ate haver migracao segura e aceite integral. Contabilizar cada pergunta somente ao comprovar funcionamento no jogo.
- Politica de restauracao: nova conta nao deve criar automaticamente campanha local antes de detectar save remoto. Se local e remoto divergirem, preservar os dois; usuario confirma retomada e reconciliacao. Nunca gravar zeros por rede ausente. Application-level CAS/epoch protege contra save antigo, mas nao impede aparelho offline de simular; efeitos oficiais devem ser cercados no servidor. Apenas um save por conta, backup tecnico interno e nenhuma lista de slots.

QA HTTP: 12/12 testes em 28/12, 09:54 BRT (4 adaptador, 7 servico, 1 PostgreSQL integrado); MockMvc + transacoes JDBC reais no cluster descartavel, concorrencia, HTTP GET revisao3, 409 sem lease, transferencia epoch3, PUT revisao4 e retry idempotente, rejeita conta extra e saldo injetado, conta 8 preservada. Instantes ISO, sem token/snapshot em log toString, feature flag default off. BUILD SUCCESS Maven offline; cluster encerrado. Log wd-q106-http-jdbc-final-iso.log. Ainda nao houve browser/jogo real para Q106, nao contabilizar.


## Schema portátil 2 (draft, sem ativação)

Schema2 aceito para nova revisao (schema1 ainda reconhecido; nenhuma migracao entre versoes implicita). Flags de geracao por capitulo e historico preservadas, diario completo, HUD/feedback/desempenho/tutorial, sinergias e segredos visuais. Checkpoint nativo atual exclusivamente offline: estrutura do grafo, limite de nos/tokens/profundidade/tamanho, tags e referencias, bloqueio de chaves prototype/constructor/__proto__, checksum FNV, contexto de raiz/capitulo/bioma, configuracao solo expedicao e fase valida. Fixture sintetica gerada pelo motor verdadeiro criarLimiar, 24 passos de batalha, estado 3908 caracteres. Nao valida atos economicos, pontuacao, poderes, stats ou drops do grafo como autoridade; motor atual registrarSaldo roda ao carregar slot, portanto NAO restaurar checkpoint remoto antes de Q108 reconciliacao autoritativa. Sem publicacao. API condicionado, retorno sem cache. Limite de transporte 1MB explicito; nao truncar historico local. V1->V2 futura migracao CAS explicita.

QA: 15/15 testes (3 contrato V2, 4 API, 7 servico, 1 integracao PostgreSQL/HTTP). Conta sintetica 9 guardou fixture schema2 revisao1 e recuperou corpo identico; conta7 schema1 revisao4 e conta8 vazia preservadas. Recusou flags divergentes, saldo no topo, checksum alterado, modo arena mesmo com checksum refeito e chave de prototipo. PostgreSQL 17.10 QA encerrado. Log wd-q106-v2-native-jdbc.log. Q106 ainda 95/120 ate integracao completa e validada no jogo.

## Fila de sincronização e encerramento do lease (28/12, draft)

Implementado POST lease/liberar, expira apenas a mesma chave/epoch, mantém a revisão e o checkpoint. Repetição é idempotente até outro aparelho assumir. Clock UTC normalizado para microssegundos de TIMESTAMPTZ: QA browser encontrou liberação que parecia ocupada por arredondamento abaixo de 1 microssegundo, corrigido e revalidado. 16/16 testes Maven, incluindo JDBC real Q106/107 e liberação antiga rejeitada. QA browser IDB real + Spring/Tomcat/PostgreSQL: dois contextos mesma conta, fila offline, PUT aplicado e resposta perdida, página recarregada repete mesmo UUID/rev1, CAS rejeita aba antiga, rev2, conflito aparelho móvel sem takeover, heartbeat e release, outro aparelho assume sem PUT e conta8 isolada. Log wd-q106-browser-fila.log PASS; cluster e Java encerrados. Não autoriza restaurar economia ou checkpoint remoto no motor; Q106/107 ainda não concluídas.


## Q108 — primeira autoridade econômica verificável (draft interno, não exposto)

- Verificador usa o motor TypeScript atual (não o replay legado de ranking), contrato campanha-inicial-v1: capítulo 1 Jardim, solo, itens iniciais; regras/versão/raiz/seed de combate e idPartida emitidos no servidor. Quantiza entradas, verifica cartas oferecidas, termina no fim ou avanço do primeiro capítulo, rejeita frames após final e prefixo não paga receita. Limites 60.000 ticks/30.000 quadros, 1MB input, 45s, dois processos, ambiente mínimo e SHA do bundle. Não verifica equipamento adquirido, XP, recompensas de capítulo, loot, outras modalidades ou ranking. Sem rotas públicas; wilddraw.economia.habilitada default ausente.
- Bundle reproduzível a partir do FE correspondente: rolldown scripts/wilddraw-campanha-economia-replay.ts --format cjs --platform node --minify --file scripts/wilddraw-campanha-economia-replay.cjs (destino no backend). SHA256 232e48eefa6e908b996ed616adb625c524115dc12532893a2d82263988fc318e, 311590 bytes. Fixture sintética de partida real 27.525 ticks/1088 quadros; Typescript, bundle Node e cliente Java concordaram 742 moedas, 4 diamantes, 192 abates, derrota. CLI descarta prefixo, sem saldo cliente. Teste unitário Java 2/2.
- DDL143: carteira oficial por conta, ticket com seed emitido no servidor vinculado ao epoch/lease, um ticket aberto por conta, recibo único por tentativa e revisão. Emissão idempotente, validação de replay fora do lock, liquidação com ordem save -> ticket -> carteira, CAS, recibo e fechamento na mesma transação, retry do mesmo hash devolve recibo e nunca recredita. Prova offline aceita somente mesmo epoch mesmo após lease expirar; outro aparelho com epoch novo exige reconciliação explícita (ainda a implementar). Sem transferência/cancelamento de ticket, controller/client ou migração do inventário/saldo local. Não publicar nem ativar ainda.
- Primeira prova PostgreSQL real de economia passou: dois replays concorrentes do mesmo ticket, apenas um crédito; conta sintética 9, carteira rev1 742/4, recibo único; retry do mesmo hash e recusa de hash alternativo, conta8 isolada, epoch antigo recusado. Rodada Maven combinada falhou apenas porque os testes Q106 e Q108 usaram o mesmo banco QA e o teste Q106 esperava tabela vazia (ordem do runner). Repetir Q108 isoladamente com reset das seis tabelas somente do cluster descartável verificado (scripts QA), sem alterar a base normal. Q106 já tinha 16/16 validação exata anterior. Nenhum item Q106/107/108 contabilizado ainda.

Rodada Q108 isolada exata 28/12 10:43 BRT: 3/3 Maven BUILD SUCCESS (2 cliente, 1 PostgreSQL real), 66,991s integração, carteira/recibo único após duas provas concorrentes, 742/4, rev1; DDL143 reexecutado idempotente, cluster parado. wd-q108-economia-jdbc-exact.log. SQL local 05849a9.


## Q108 — API opt-in e ciclo de ticket (draft)

A API /games/wilddraw-economia exige AMBAS as flags wilddraw.save.habilitada e wilddraw.economia.habilitada (ausentes por padrão). GET carteira, GET partida aberta, consulta/recibo por id; POST emissão, transferência explícita, cancelamento explícito e liquidação. Todas exigem conta autenticada GAMES e no-store; chaves fechadas, UUID/epoch, profundidade/tamanho/tokens, duplicatas e trailing. Transferir exige novo lease vigente e confirmação; seeds e id do ticket preservados, epoch/token anterior deixa de liquidar mesmo sendo da mesma conta. Cancelar exige confirmação e lease próprio vigente, nunca automático em erro de rede. Repetição de transferência/cancelamento idempotente. Liquidação requer idLease/epoch correspondente ao ticket e confirmação no lock, mesmo expirado offline enquanto epoch não mudar. Recibo consultável somente pela conta, sem token/saldo declarado. Nenhuma rota para migrar moeda cliente. Primeira campanha/item base somente; não ativar produção.
QA 28/12 10:51 BRT: 6/6 Maven BUILD SUCCESS (3 controller, 2 verifier, 1 PostgreSQL integração real). Prova transferência preservou seeds, token antigo recusado; cancelamento explícito não creditou, novo ticket emitido. Recibo real rev1 moedas742 diamantes4, replay idempotente via HTTP MockMvc/JDBC; saldo/adulteração extra rejeitada. DDL143 reaplicado apenas cluster descartável; encerrado. Log wd-q108-economia-lifecycle.log.
