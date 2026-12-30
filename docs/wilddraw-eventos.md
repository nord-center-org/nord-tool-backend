# Wilddraw: eventos competitivos

O ranking de cada edição usa a melhor pontuação validada por conta. Em empate, vale a primeira obtenção da pontuação; depois, o identificador interno dá uma ordem estável. A tentativa é reservada ao abrir a partida, não ao enviar o replay: sair da partida não libera outra tentativa. A virada do dia usa America/Sao_Paulo. O mensal premia três jogadores, e cada festival, cinco. A edição das Lanternas usa o ano em que começa, inclusive nas partidas de janeiro.

## Validação local, sem publicar

1. Execute somente `DDL/140.wilddraw_evento_ddl.sql` do repositório SQL em uma base descartável com a tabela `usuario`; não aponte o runner para produção.
2. Use Node.js no PATH ou indique um binário por `WILDDRAW_NODE_BIN`. Execute a aplicação a partir da raiz do backend, onde `scripts/wilddraw-evento-replay.cjs` está disponível. Caso o diretório de execução seja outro, indique o caminho absoluto do bundle por `WILDDRAW_REPLAY_SCRIPT`.
3. Use duas sessões com a mesma conta de teste. Confira que iniciar no primeiro dispositivo impede uma nova tentativa no segundo, mas que o mesmo replay concluído pode ser reenviado sem gravar outra pontuação.
4. Em Eventos, abra o ranking mensal e sazonal. Confira o ranking vazio, o processamento e erros recuperáveis (por exemplo, remover temporariamente o bundle impede iniciar novas tentativas). O servidor ignora placar calculado no dispositivo e só grava o resultado do validador.
5. Para validar a premiação em base descartável, use fixtures de uma edição encerrada, com tentativas concluídas e empate. Uma leitura apura a edição imediatamente; consultas posteriores não duplicam itens.

Para funcionamento sem um jogador abrir a tela, habilite `WILDDRAW_EVENTOS_PREMIACAO_HABILITADA=true` **após** a migração; o scheduler verifica pendências a cada cinco minutos. Com a opção desligada, a consulta da tela também apura pendências, sem depender de scheduler. No container da aplicação, instalar Node e copiar esse mesmo bundle para caminho configurado são passos explícitos de publicação (não alterados nesta entrega local). A ausência do processo/bundle nunca aceita resultados de cliente.

## API

Prefixo `/api/v1/nord-tool/games/wilddraw-eventos`, com o envelope JSON usual `body`. A consulta exige Games leitura; registrar/finalizar exige escrita. O replay reproduz o campo 3D do jogo com a mesma semente e regras da tentativa. O replay é limitado em tamanho e duração; a API não tem operação que aceite pontuação diretamente. O processo isolado recebe apenas configuração da tentativa e comandos do jogo, sem dados da conta nem segredos do ambiente.

- `GET /{edicao}`: visão da edição, ranking (até 100 posições), tabela de prêmios e os prêmios do usuário autenticado.
- `POST /{edicao}/tentativas`: reserva diária e retorna ID, modo, bioma, semente e limite.
- `POST /tentativas/{idTentativa}/finalizar`: recebe só `{quadros}`; retorna a pontuação verificada. O ID pertence à conta autenticada.
