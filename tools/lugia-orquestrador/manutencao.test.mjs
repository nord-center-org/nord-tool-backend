import assert from 'node:assert/strict';
import test from 'node:test';
import os from 'node:os';
import path from 'node:path';
import {mkdtemp,writeFile,readFile} from 'node:fs/promises';
import {basePublica,propostaPublica,MARCADOR} from './manutencao.mjs';
import {rodada} from './bridge.mjs';
const html='<head>\n<meta name="description" content="Antiga" />\n<meta property="og:description" content="Antiga" />\n<meta name="twitter:description" content="Antiga" />\n</head>\n';
const boa=JSON.stringify({descricao:'Organize obras, acompanhe projetos e gerencie sua rotina em um só lugar com o NordTool.'});
test('só altera os três metadados e rejeita HTML, comandos e tags divergentes',()=>{
  const p=propostaPublica(basePublica(html),boa);
  assert.equal((p.diff.match(/\+<meta/g)??[]).length,3);
  assert.throws(()=>propostaPublica(basePublica(html),JSON.stringify({descricao:'NordTool <script>alert(1)</script> Uma frase suficientemente longa para passar no limite.'})));
  assert.throws(()=>propostaPublica(basePublica(html),JSON.stringify({descricao:'NordTool para organizar obras, rotina e projetos com sua equipe.',comando:'echo'})));
  assert.throws(()=>basePublica(html.replace('twitter:description" content="Antiga','twitter:description" content="Outra')));
});
test('reserva existente encaminha proposta validada, não modifica fonte e não repassa token',async()=>{
  const dir=await mkdtemp(path.join(os.tmpdir(),'nord-meta-teste-'));
  const indexPublico=path.join(dir,'index.html');await writeFile(indexPublico,html);
  const id='aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',reserva='bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb';
  const cfg={token:'nao-enviar',api:'http://127.0.0.1:8081/api/v1/nord-tool/',manutencao:{ligada:true,indexPublico},perfis:{codex:{ligado:true,perfil:dir,confirmouSemCobranca:true}}};
  let concluida=null;
  const fetcher=async(u,o)=>{if(u.pathname.endsWith('/reservar'))return Response.json({id,reserva,provedor:'codex',tarefa:MARCADOR});concluida=JSON.parse(o.body);return new Response(null,{status:204});};
  await rodada(cfg,{fetcher,executar:async(_,args,{env})=>{assert(!JSON.stringify(env).includes(cfg.token));await writeFile(args[args.indexOf('--output-last-message')+1],boa);return {codigo:0};}});
  assert.equal(concluida.estado,'CONCLUIDA');assert.equal(concluida.reserva,reserva);
  assert.equal(await readFile(indexPublico,'utf8'),html);
  await rodada({...cfg,manutencao:null},{fetcher,executar:async()=>{assert.fail('executor deveria ficar desligado')}});
  assert.equal(concluida.estado,'INDISPONIVEL');
});
