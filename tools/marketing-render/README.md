# Render promocional local — piloto do Marketing

Processa **uma peça por execução**, a partir de uma gravação de demonstração
sem dados reais, com locução brasileira offline e exportação independente.
Produz MP4 vertical (H.264/AAC), capa PNG e metadados. Um processo separado pode
chamar o worker a cada 30 min, com limite local de até 48 entregas por dia UTC.
Esse limite é de produção e **não** autoriza nem mede uploads. Nenhum token de
rede social entra no worker; a publicação pertence a outra fila.

## Executar

Build local: `docker build -t nordtool-marketing-render .`. Python 3.12, FFmpeg
com libx264/libass, fontes DejaVu e libespeak-ng também funcionam fora do Docker.
Os pesos ficam num volume somente de leitura, provisionado uma vez. Use os
[arquivos Kokoro ONNX v1.0](https://github.com/thewh1teagle/kokoro-onnx/releases/tag/model-files-v1.0)
do [modelo Apache 2.0](https://huggingface.co/hexgrad/Kokoro-82M). Preserve os
avisos de licença ao redistribuí-los.

```text
7d5df8ecf7d4b1878015a32686053fd0eebe2bc377234608764cc0ef3636a6c5  kokoro-v1.0.onnx
bca610b8308e8d99f32e6fe4197e7ec01679264efed0cac9140fe9c29f1fbf7d  voices-v1.0.bin
```

Crie `fila/entrada/<id>/` com um MP4/WebM sem locução, logo PNG opcional e
SRT opcional já alinhado à gravação e à fala. Use uma faixa vertical ou
capte o produto em proporção próxima a 9:16 para aproveitar o quadro.
Grave apenas uma demonstração isolada, sem contas de clientes. Deposite
`job.json` **por último**, de preferência movendo o diretório completo:
```json
{
  "demo_ficticia": true,
  "clip": "fluxo.mp4",
  "legendas": "legendas.srt",
  "logo": "logo.png",
  "gancho": "Ainda copia cada despesa?",
  "cta": "Solicite acesso ao NordTool",
  "roteiro": "No Nord Tool, carregue a planilha que a sua empresa já usa.",
  "voz": "pf_dora"
}
```

Monte o spool gravável pelo UID 10001 e os modelos somente para leitura.
Sem servidor HTTP e sem acesso de rede em execução:

```sh
docker run --rm --network none --read-only --tmpfs /tmp \
  --mount type=bind,src="$PWD/fila",dst=/fila \
  --mount type=bind,src="$PWD/modelos",dst=/modelos,readonly \
  nordtool-marketing-render
```

`fila/prontos/<id>/` aparece completo por renomeação atômica, com
`video.mp4`, `imagem.png` e `resultado.json`. IDs concluídos não são
reprocessados; um erro fica em `fila/falhas/` e não fica em loop. Use novo ID
para uma variante corrigida. Não exponha spool, caminhos ou artefatos em URL
pública. Mantenha retenção de saídas separada da contagem diária e execute
apenas uma instância por volume. O controle local com lock não substitui
coordenação distribuída.

## Captura automática do preset Caixinha

Em vez de `"clip"`, especifique `"preset":"caixinha"` e passe
`--frontend-dist /frontend` (montagem somente leitura do frontend compilado
com aquela funcionalidade). O serviço renderiza a UI real a partir do bundle
fornecido, mas registra uma sessão **fictícia**, preenche um modelo de Excel
fictício e bloqueia todos os pedidos externos. Não aponte para a sessão aberta
de um cliente. O worker não monta Railway nem baixa a versão de produção.
A execução com Docker não usa rede externa. O preset falha se os controles do
frontend mudarem: atualize o preset e valide antes de mudar o bundle.

## Integração proposta

A tela Marketing revisa o briefing e manda a captura de demonstração e o
roteiro para a fila de render. O backend restringe leitura/edição ao dono
da peça e usa um volume privado para o spool. Um importador vincula os
artefatos validados ao dono, sem credenciais sociais no renderizador. Só
então o usuário pode enviar o MP4 para a fila de publicação privada.

Este piloto é o renderizador e a camada de arquivos; captura apenas a Caixinha; **não** agenda um servidor, não envia mídia a redes sociais, não instala
um fluxo no Railway, e não implementa alinhamento automático das legendas.
Valide imagem, qualidade de voz e tempos no celular antes de aprovar o
vídeo. Para operação real, faça benchmark e defina retenção e armazenamento
antes de programar 48 execuções/dia.

Testes locais: `python -m unittest -v`.

### API opcional do NordTool

Habilitação no backend: `NORD_MARKETING_RENDER_HABILITADO=true` e
`NORD_MARKETING_RENDER_DIRETORIO=/caminho/privado/fila`. Desligada por
padrão. Use exatamente o mesmo volume privado para API e renderizador.
Em hospedagens onde os containers não compartilham volumes, use um host/serviço
com ambos os processos ou armazenamento compartilhado próprio; não habilite
com dois discos independentes.

A aba Gerar peça detecta `GET /marketing/renderizacoes`. Permissão MARKETING
LEITURA lista e baixa apenas artefatos próprios; ESCRITA enfileira o preset
com gancho, chamada, texto e voz. Limite de espera de 12 peças por pessoa e 120
globalmente, considerando uma única instância de API. Arquivos são servidos
por rota autenticada, sem links públicos ou cache. Não monte a fila com donos
divergentes ou com permissões de escrita para usuários finais. Em produção,
planeje limpeza das três subpastas, preservando os resultados da janela diária
usada para contagem e nunca apagando um trabalho em pronto-para-revisão sem
política de retenção definida.

Nenhuma execução associa automaticamente o vídeo ao TikTok. Revisão e
agendamento privado são passos separados.
