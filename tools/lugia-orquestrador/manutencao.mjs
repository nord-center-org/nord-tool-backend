import { createHash } from 'node:crypto';

export const MARCADOR='[manutencao:meta-publica-v1]';
const chaves=['name="description"','property="og:description"','name="twitter:description"'];
const escape=s=>s.replaceAll('&','&amp;').replaceAll('"','&quot;').replaceAll('<','&lt;').replaceAll('>','&gt;');
export function basePublica(html){
  const linhas=html.replace(/\r\n/g,'\n').split('\n');
  const tags=chaves.map(chave=>{
    const re=new RegExp('^(\\s*<meta '+chave+' content=")([^"]*)("\\s*/>\\s*)$');
    const matches=linhas.map((l,i)=>({i,g:l.match(re)})).filter(x=>x.g);
    if(matches.length!==1)throw Error('Marcador HTML ausente ou duplicado.');
    return matches[0];
  });
  if(!tags.every(x=>x.g[2]===tags[0].g[2]))throw Error('Descrições atuais divergentes.');
  return {linhas,tags,descricao:tags[0].g[2]};
}
export function propostaPublica(base,resposta){
  const obj=JSON.parse(resposta);
  const s=obj?.descricao;
  if(Object.keys(obj??{}).length!==1||typeof s!=='string'||s!==s.trim()||s.length<55||s.length>155||
     !/^[\p{L}\p{N}.,!?;: ()-]+$/u.test(s)||!s.includes('NordTool'))
    throw Error('Resposta fora do formato autorizado.');
  const linhas=base.linhas.slice();
  const diff=['diff --git a/index.html b/index.html','--- a/index.html','+++ b/index.html'];
  for(const {i,g} of base.tags){
    linhas[i]=g[1]+escape(s)+g[3];
    diff.push('@@ -'+(i+1)+' +'+(i+1)+' @@','-'+base.linhas[i],'+'+linhas[i]);
  }
  if(basePublica(linhas.join('\n')).descricao!==escape(s)||base.descricao===escape(s))throw Error('Sem alteração verificável.');
  const sha=createHash('sha256').update(base.linhas.join('\n')).digest('hex').slice(0,12);
  return {sha,diff:diff.join('\n')+'\n'};
}
