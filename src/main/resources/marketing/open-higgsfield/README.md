# Workflows do Open Higgsfield (Estúdio IA do Marketing)

Cópia de 4 workflows ComfyUI (formato API) do projeto **open-higgsfield-skills**, usados pelo Estúdio IA do
Marketing (feature `marketing`, v4). Os arquivos foram só compactados numa linha (`json.dumps` sem espaços); o
conteúdo é o mesmo do commit de origem.

- Origem: https://github.com/mojomast/open-higgsfield-skills
- Commit: `99697cd1f94020f95172389753d60a5d061f3f60` (2026-12-25)
- Arquivos: `skills/flux3-klein-stills/workflows/flux3_klein_distilled_t2i.api.json`,
  `flux2_klein_t2i_lean.api.json`, `ming_image_02_design_t2i.api.json` e
  `skills/ltx25-image-to-video/workflows/ltx25_t2v.api.json`.
- Os pesos dos modelos **não** estão aqui: ficam no servidor ComfyUI e têm licença própria (veja
  `MarketingReceitaIa` e `features/marketing/v4.md` na infra).

Para atualizar, copie os arquivos do novo commit, compacte do mesmo jeito e troque o commit acima.

## Licença (MIT)

MIT License

Copyright (c) 2026 Kyle Durepos (mojomast)

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
