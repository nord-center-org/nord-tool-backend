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

## Integração proposta

A tela Marketing revisa o briefing e manda a captura de demonstração e o
roteiro para a fila de render. O backend restringe leitura/edição ao dono
da peça e usa um volume privado para o spool. Um importador vincula os
artefatos validados ao dono, sem credenciais sociais no renderizador. Só
então o usuário pode enviar o MP4 para a fila de publicação privada.

Este piloto é o renderizador e a camada de arquivos; **não** cria a captura
sozinho, nem agenda um servidor, não envia mídia a redes sociais, não instala
um fluxo no Railway, e não implementa alinhamento automático das legendas.
Valide imagem, qualidade de voz e tempos no celular antes de aprovar o
vídeo. Para operação real, faça benchmark e defina retenção e armazenamento
antes de programar 48 execuções/dia.

Testes locais: `python -m unittest -v`.
