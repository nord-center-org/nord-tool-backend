# Marketing: fila privada do TikTok (piloto)

Aplica a migração `DDL/93.marketing_fila_privada_ddl.sql` do repositório de scripts antes de ativar. 
A fila fica desabilitada por padrão; habilite por ambiente com `NORD_MARKETING_FILA_PRIVADA_HABILITADA=true` somente após validar a conta de teste e a configuração oficial do TikTok. A conexão precisa autorizar `video.publish`. Não ative apenas para contornar inspeção/auditoria do TikTok: clientes não auditados sofrem restrições de conta, de visibilidade e de envio. Publicação pública depende de auditoria da integração; a liberação manual depende das opções que o TikTok oferecer na própria conta.

Fluxo do compositor: consulte a conta, mostre o criador e a prévia, solicite seleção de Só eu e consentimento explícito antes do agendamento, aceite o vídeo MP4 com duração conhecida (até 20 MiB) pelo upload normal e chame a rota exclusiva da fila. O servidor verifica a permissão, a propriedade da conta, a duração e a visibilidade no agendamento e novamente antes da publicação (duração e visibilidade podem mudar). O consentimento explicitamente prestado para o item é associado ao registro na fila. A solicitação nunca publica outro modo ou conta.

A fila usa PostgreSQL; não depende de temp/volume após agendar. Máximo local de 12 itens em andamento por usuário, 6 tentativas por conta em qualquer janela de 24h e separação de 30min. O limite externo do TikTok é compartilhado entre integrações e pode ser menor. Após falha ou resultado não confirmado, o NordTool pausa tentativas dessa conta por 24 horas e não repete aquele envio. Enquanto existir o mesmo ID de upload e conta, repetir a solicitação retorna o item existente. Para agendar outro vídeo faça novo upload. Um job não deve ser refeito em novo upload sem conferir no TikTok. O botão de cancelar só vale enquanto estiver agendado; o executor não tenta republicar após interrupção. Quando já houve identificação oficial, consulta o andamento; sem confirmação, não declara que foi publicado. O vídeo fica no banco apenas até iniciar a fase de processamento, cancelar ou encerrar. O intervalo de geração não é um intervalo de publicação.

- Criador: GET `/api/v1/nord-tool/marketing/publicacoes/fila-privada/contas/{idConta}`.
- Enfileirar: POST `/api/v1/nord-tool/marketing/publicacoes/fila-privada`, corpo do compositor, com `inPublico:false` e `filaPrivada:{agendarPara: <UTC ISO>, confirmouTermos:true, marcaPropria:<boolean>, geradoPorIa:<boolean>}`.
- Consultar: GET `/api/v1/nord-tool/marketing/publicacoes`.
- Cancelar: DELETE `/api/v1/nord-tool/marketing/publicacoes/fila-privada/{id}`.

Referências: [TikTok Direct Post](https://developers.tiktok.com/docs/en/content-posting-api-reference-direct-post), [Status](https://developers.tiktok.com/docs/en/content-posting-api-reference-get-video-status) e [diretrizes](https://developers.tiktok.com/docs/en/content-sharing-guidelines).
