import test from 'node:test';
import assert from 'node:assert/strict';
import { rodada,opcoes } from './bridge.mjs';
import { writeFile } from 'node:fs/promises';
import { join } from 'node:path';
import { tmpdir } from 'node:os';

test('usa CLIs fixas com salvaguardas e apenas modelo gratuito explicitamente configurado',()=>{
  const cwd=tmpdir();
  assert.ok(opcoes('codex','x',cwd).args.includes('read-only'));
  assert.ok(opcoes('claude','x',cwd).args.includes('--tools'));
  assert.ok(opcoes('gemini','x',cwd).args.includes('--sandbox'));
  assert.throws(()=>opcoes('opencode','x',cwd,{modelo:'pago'}),/gratuito/);
  assert.match(opcoes('opencode','x',cwd,{modelo:'opencode/teste-free'}).env.OPENCODE_CONFIG_CONTENT,/deny/);
});
test('executa quatro provedores simulados e nunca repassa o token do NordTool',async()=>{
  const ids=['codex','claude','gemini','opencode'];
  const uuid='00000000-0000-0000-0000-000000000001';
  const retornos=[];
  const token='TOKEN-FICTICIO-TESTE';
  const perfis=Object.fromEntries(ids.map(id=>[id,{perfil:tmpdir(),ligado:true,confirmouSemCobranca:true,modelo:'opencode/teste-free'}]));
  await rodada({api:'https://app.example/api/v1/nord-tool/',token,perfis},{
    fetcher:async(url,req)=>{
      assert.equal(req.headers.Authorization,'Bearer '+token);
      const e=JSON.parse(req.body);
      if(String(url).endsWith('/reservar'))return new Response(JSON.stringify({body:{...e,id:uuid,reserva:uuid,tarefa:'Teste fictício',finalidade:'Analisar'}}));
      retornos.push(e);
      return new Response(null,{status:204});
    },
    executar:async(cli,args,opts)=>{
      assert.ok(!Object.values(opts.env).includes(token));
      if(cli==='codex')await writeFile(join(opts.cwd,'resposta.txt'),'Análise Codex');
      if(cli==='agy')return {codigo:1,saida:'',diagnostico:'quota reached',expirou:false};
      return {codigo:0,saida:'Análise revisada',diagnostico:'',expirou:false};
    },
  });
  assert.deepEqual(retornos.map(x=>x.estado),['CONCLUIDA','CONCLUIDA','INDISPONIVEL','CONCLUIDA']);
});
test('não reserva tarefa sem confirmação local de custos',async()=>{
  await assert.rejects(rodada({api:'https://app.example/api/v1/nord-tool/',token:'x',
    perfis:{codex:{ligado:true,perfil:tmpdir(),confirmouSemCobranca:false}}},{fetcher:()=>assert.fail()}),/cobrança/);
});
