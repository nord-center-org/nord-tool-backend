/* Approved, isolated fixture for the published NordTool UI. Never reads client data. */
'use strict';
const fs = require('node:fs');
const path = require('node:path');
const http = require('node:http');
const { chromium } = require('playwright-core');
const [, , distArg, outputArg] = process.argv;
const dist = path.resolve(distArg || '.');
const output = path.resolve(outputArg || 'caixinha.webm');
const parts = {
  '.js': 'text/javascript', '.css': 'text/css', '.png': 'image/png',
  '.svg': 'image/svg+xml', '.woff2': 'font/woff2', '.ico': 'image/x-icon',
};
const root = '/gestao/caixinha';
const user = { id: 999, nome: 'Demonstração', email: 'demo@example.invalid', perfil: 'USUARIO',
  permissoes: [{ cdModulo: 'CAIXINHA', cdAcao: 'ESCRITA' }] };
const lancamentos = [
  ['02/12/2026', 'Fita crepe', 36.90, true],
  ['03/12/2026', 'Discos de corte', 72.10, false],
  ['04/12/2026', 'Brocas', 48, true],
].map(([dtLancamento, txInsumo, vlValor, inPago], i) => ({
  idLancamento: i + 1, dtLancamento, txInsumo, vlValor, inPago,
  idResponsavel: 1, nmResponsavel: 'Equipe Demo', inLancado: true, qtComprovantes: 0, nrVersao: 1,
}));
const responsaveis = [{ idResponsavel: 1, nmResponsavel: 'Equipe Demo', inAtivo: true }];
const server = http.createServer((req, res) => {
  const requested = new URL(req.url, 'http://127.0.0.1').pathname;
  const isPage = requested === root || requested === '/';
  const ext = path.extname(requested).toLowerCase();
  if (!isPage && (!/^\/(assets|icones|fonts)\/[\w./-]+$/.test(requested) || requested.includes('..') || !parts[ext])) {
    res.writeHead(404).end(); return;
  }
  const file = path.join(dist, isPage ? 'index.html' : requested);
  try {
    const canonical = fs.realpathSync(file);
    if (!canonical.startsWith(fs.realpathSync(dist) + path.sep)) { res.writeHead(404).end(); return; }
    const data = fs.readFileSync(canonical);
    res.writeHead(200, { 'Content-Type': isPage ? 'text/html; charset=UTF-8' : parts[ext] });
    res.end(data);
  } catch { res.writeHead(404).end(); }
});
const pause = ms => new Promise(r => setTimeout(r, ms));
async function main() {
  if (!fs.existsSync(path.join(dist, 'index.html'))) throw new Error('Frontend compilado não encontrado');
  await new Promise((resolve, reject) => {
    server.once('error', reject); server.listen(0, '127.0.0.1', resolve);
  });
  const origin = 'http://127.0.0.1:' + server.address().port;
  const browser = await chromium.launch(process.env.NORD_CHROMIUM_EXECUTABLE
    ? { executablePath: process.env.NORD_CHROMIUM_EXECUTABLE } : {});
  let context;
  try {
    const viewport = { width: 702, height: 1248 };
    context = await browser.newContext({
      viewport, locale: 'pt-BR', serviceWorkers: 'block',
      acceptDownloads: false, recordVideo: { dir: path.dirname(output), size: viewport },
    });
    await context.route('**/*', async route => {
      const url = new URL(route.request().url()), p = url.pathname;
      if (url.origin === origin && !p.startsWith('/api')) return route.continue();
      if (!['xhr','fetch'].includes(route.request().resourceType())) return route.abort();
      let data = [];
      if (p.endsWith('/auth/me')) data = user;
      if (p.endsWith('/contexto/obras')) data = [{ id: 1, nmObra: 'Demonstração', fases: [] }];
      if (p.endsWith('/sac/novidades')) data = { chamados: [], abertos: null };
      if (p.endsWith('/avatares/meu')) data = null;
      if (p.endsWith('/caixinha/lancamentos')) data = { lancamentos, responsaveis };
      if (p.endsWith('/caixinha/resumo')) data = {
        total: 157, pago: 84.90, aPagar: 72.10, qtLancamentos: 3, qtPagos: 2, qtPendentes: 1,
      };
      await route.fulfill({ status: 200, json: data });
    });
    await context.addInitScript(u => {
      sessionStorage.setItem('@NordTool:sessao', JSON.stringify({
        token: 'demo-local-only', expiraEm: new Date(Date.now() + 3.6e6).toISOString(),
        sessaoExpiraEm: new Date(Date.now() + 3.6e6).toISOString(),
        inatividadeMinutos: 60, usuario: u,
      }));
    }, user);
    const page = await context.newPage();
    await page.goto(origin + root, { waitUntil: 'domcontentloaded', timeout: 15000 });
    const plan = page.getByRole('button', { name: 'Planilha modelo', exact: true });
    await plan.waitFor({ timeout: 12000 });
    await page.evaluate(() => {
      const cursor = document.createElement('div');
      cursor.style = 'position:fixed;width:20px;height:20px;border:3px solid #0ea5e9;border-radius:50%;z-index:99999;pointer-events:none;transform:translate(-50%,-50%);box-shadow:0 0 0 2px white;display:none';
      document.body.append(cursor);
      document.addEventListener('mousemove', e => {
        cursor.style.left = e.clientX+'px'; cursor.style.top = e.clientY+'px'; cursor.style.display='block';
      });
    });
    const click = async control => {
      await control.scrollIntoViewIfNeeded({ timeout: 3500 });
      const b = await control.boundingBox();
      if (b) await page.mouse.move(b.x + b.width/2, b.y + b.height/2, { steps: 16 });
      await control.click({ timeout: 3500 });
    };
    await pause(1500); await click(plan); await pause(1300);
    await page.getByLabel('Arquivo da planilha modelo').setInputFiles(path.join(__dirname, 'modelo-demo.xlsx'));
    const desc = page.getByLabel('Coluna de Descrição (insumo)', { exact: true });
    const valor = page.getByLabel('Coluna de Valor', { exact: true });
    await desc.waitFor({ timeout: 6000 }); await pause(1800);
    await desc.hover(); await desc.selectOption('B'); await pause(650);
    await valor.hover(); await valor.selectOption('C'); await pause(1300);
    await click(page.getByRole('button', { name: 'Guardar modelo', exact: true }));
    const exp = page.getByRole('button',{ name: 'Planilha modelo + PDF', exact: true });
    await exp.waitFor({ timeout: 5000 }); await pause(1600); await click(exp); await pause(2250);
    const video = page.video();
    await context.close(); context = null;
    const local = await video.path();
    fs.renameSync(local, output);
  } finally {
    if (context) await context.close();
    await browser.close();
  }
}
main().catch(err => { console.error(err.message); process.exitCode = 1; }).finally(() => server.close());
