"use strict";

// scripts/wilddraw-evento-replay.ts
var import_node_fs = require("node:fs");

// src/react-app/utils/games/rngEstado.ts
var sementes = /* @__PURE__ */ new WeakMap();
function rng(semente) {
  let a2 = semente >>> 0;
  const proximo = () => {
    a2 = a2 + 1831565813 >>> 0;
    let t = a2;
    t = Math.imul(t ^ t >>> 15, t | 1);
    t ^= t + Math.imul(t ^ t >>> 7, t | 61);
    return ((t ^ t >>> 14) >>> 0) / 4294967296;
  };
  sementes.set(proximo, () => a2);
  return proximo;
}

// src/react-app/utils/games/bombas.ts
var PASSOS_POR_SEGUNDO = 60;
var MORTE_SUBITA_A_PARTIR = 60 * PASSOS_POR_SEGUNDO;
var RESPAWN_MOEDAS = 3 * PASSOS_POR_SEGUNDO;
var DIRECOES = { cima: [0, -1], baixo: [0, 1], esquerda: [-1, 0], direita: [1, 0] };
var LISTA_DIRECOES = Object.keys(DIRECOES);

// src/react-app/utils/games/objetivosLimiar.ts
var OBJETIVOS_LIMIAR = [
  { id: "ecos", titulo: "Ecos Perdidos", tarefa: "Junte os ecos derrotando criaturas." },
  { id: "limpar", titulo: "Limpe a Passagem", tarefa: "Derrote todos os inimigos." },
  { id: "resistir", titulo: "Resista \xE0 Horda", tarefa: "Sobreviva por 24 segundos." },
  { id: "guardiao", titulo: "O \xDAltimo Guardi\xE3o", tarefa: "Derrote o guardi\xE3o do bioma." }
];
var objetivoLimiar = (etapa) => OBJETIVOS_LIMIAR[Math.min(OBJETIVOS_LIMIAR.length - 1, Math.max(0, etapa - 1))];
var TEMPO_OBJETIVO_LIMIAR = 24 * 60;
function resumoObjetivoLimiar(e) {
  const meta = objetivoLimiar(e.andar), alvo = 2 + e.jogadores.length * 2;
  const guardi\u00E3o = e.monstros.find((m2) => m2.tipo === "colosso");
  const contador = meta.id === "ecos" ? `Ecos ${Math.min(alvo, e.favor)}/${alvo}` : meta.id === "limpar" ? `${e.monstros.length} restantes` : meta.id === "resistir" ? `${Math.ceil(e.rel\u00F3gio / 60)} s` : "Derrote o guardi\xE3o";
  const concluido = meta.id === "ecos" ? e.favor >= alvo : meta.id === "resistir" ? e.rel\u00F3gio <= 0 : meta.id === "limpar" ? e.monstros.length === 0 : !guardi\u00E3o;
  return { ...meta, contador, concluido };
}

// src/react-app/components/games/jogos/limiar/inimigosSentinela.ts
var PERFIS = {
  muda: { vida: 34, velocidade: 0.049, dano: 9, intervalo: 58 },
  vesper: { vida: 23, velocidade: 0.082, dano: 6, intervalo: 46 },
  vigia: { vida: 76, velocidade: 0.035, dano: 15, intervalo: 120 },
  colosso: { vida: 258, velocidade: 0.027, dano: 27, intervalo: 91 }
};
function inimigoSentinela(tipo, onda, jogadores) {
  const p = PERFIS[tipo], cresce = Math.min(36, Math.max(0, onda - 1));
  return {
    vida: Math.round(p.vida * (1 + 0.065 * cresce + 0.22 * Math.max(0, jogadores - 1))),
    velocidade: p.velocidade * (1 + Math.min(0.45, cresce * 0.023)),
    dano: Math.round(p.dano * (1 + 0.052 * cresce)),
    intervalo: Math.max(30, p.intervalo - Math.floor(cresce * 0.52))
  };
}

// src/react-app/components/games/jogos/limiar/biomaProceduralWilddraw.ts
var TRACADOS_WILDDRAW = ["Ilhas ligadas", "Terra\xE7os", "Tr\xEAs n\xFAcleos", "P\xE1tio aberto"];
function acasoWilddraw(semente) {
  let estado = semente >>> 0;
  return () => {
    estado = estado + 1831565813 >>> 0;
    let t = Math.imul(estado ^ estado >>> 15, 1 | estado);
    t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t;
    return ((t ^ t >>> 14) >>> 0) / 4294967296;
  };
}
function montarPlanoBioma(semente) {
  const a2 = acasoWilddraw(semente);
  const largura = 3.58 + a2() * 0.68, profundidade = 2.44 + a2() * 0.44;
  const espelho = a2() < 0.5 ? -1 : 1;
  const onda = 0.47 + a2() * 0.55, desvio = a2() * Math.PI * 2;
  const tipoTrajeto = (semente >>> 0) % TRACADOS_WILDDRAW.length;
  const rota = Array.from({ length: 7 }, (_, i) => {
    const t = i / 6;
    const curvas = [
      (t - 0.5) * 3,
      Math.sin(t * Math.PI) * 1.56 - 0.4,
      Math.sin(t * Math.PI * 2) * 1.12,
      t < 0.44 ? -1.18 + t * 0.52 : t > 0.58 ? 0.9 + (t - 0.58) * 0.57 : -1.18 + (t - 0.44) * 14.7
    ];
    return {
      z: profundidade * (0.72 - i * 0.223),
      x: espelho * (curvas[tipoTrajeto] + Math.cos(t * Math.PI + desvio * 0.31) * onda * 0.28 + (a2() - 0.5) * 0.24)
    };
  });
  const principal = 1.02 + a2() * 0.72;
  const marcos = [
    { x: espelho * principal, z: -0.63 - a2() * 0.58, variante: Math.floor(a2() * 3), porte: 0.9 + a2() * 0.28, giro: (a2() - 0.5) * 0.68 },
    { x: -espelho * (1.38 + a2() * 0.66), z: 0.07 + a2() * 0.39, variante: Math.floor(a2() * 3), porte: 0.55 + a2() * 0.32, giro: (a2() - 0.5) * 1.15 }
  ];
  if (marcos[1].variante === marcos[0].variante) marcos[1].variante = (marcos[1].variante + 1) % 3;
  if (a2() > 0.3) marcos.push({ x: -espelho * (0.21 + a2() * 0.82), z: -1.57, variante: Math.floor(a2() * 3), porte: 0.37 + a2() * 0.23, giro: (a2() - 0.5) * 1.38 });
  function distancia2(em, de, ate) {
    const dx = ate.x - de.x, dz = ate.z - de.z;
    const t = Math.min(1, Math.max(0, ((em.x - de.x) * dx + (em.z - de.z) * dz) / (dx * dx + dz * dz)));
    return Math.hypot(em.x - de.x - t * dx, em.z - de.z - t * dz);
  }
  const acentos = [];
  for (let i = 0; i < 72; i++) {
    const theta = a2() * Math.PI * 2;
    const amp = 0.18 + a2() * 0.72;
    const p = { x: Math.cos(theta) * largura * amp, z: Math.sin(theta) * profundidade * amp };
    if (marcos.some((m2) => Math.hypot(p.x - m2.x, p.z - m2.z) < m2.porte * 0.92)) continue;
    if (rota.slice(1).some((v, j) => distancia2(p, rota[j], v) < 0.35)) continue;
    acentos.push({ ...p, variante: Math.floor(a2() * 3), porte: 0.07 + a2() * 0.28, giro: a2() * Math.PI * 2 });
  }
  return { semente: semente >>> 0, tipoTrajeto, largura, profundidade, ondulacao: 0.067 + a2() * 0.09, desvio, relevo: 0.17 + a2() * 0.36, rota, marcos, acentos };
}

// src/react-app/components/games/jogos/limiar/perfisCampoWilddraw.ts
function perfil(marco, piso, tra\u00E7ados, tons, aguaTipo = "rio") {
  const [terra, musgo, pedra, mort, agua, brilho, baixo, medio, alto, luz] = tons;
  return { marco, piso, tra\u00E7ados, terra, musgo, pedra, mort, agua, brilho, folhas: [baixo, medio, alto], luz, aguaTipo };
}
var PERFIS_CAMPO_WILDDRAW = {
  jardim: perfil("arcada", "Lajes antigas e musgo", ["claustro", "riacho", "terra\xE7os"], ["#5d6533", "#808e3f", "#b5a58a", "#555040", "#146764", "#7fcfbd", "#526739", "#6f793e", "#333e2a", "#fae4a8"]),
  geada: perfil("estufa", "Vidro gelado e pedra \xFAmida", ["terra\xE7os", "riacho", "desfiladeiro"], ["#506171", "#a0b8c3", "#a1b5be", "#4f6476", "#284f72", "#a5d8ff", "#3d6271", "#638d94", "#4c657a", "#c9edff"], "gelo"),
  eclipse: perfil("obeliscos", "Pedra violeta e runas", ["claustro", "desfiladeiro", "riacho"], ["#4a3e4f", "#69607b", "#947f9f", "#3e3453", "#3b2c63", "#a17cc2", "#545069", "#706076", "#46364e", "#e6a6d9"]),
  "brejo-sinos": perfil("sinos", "Madeira antiga e brejo", ["riacho", "terra\xE7os", "riacho"], ["#464e35", "#68764a", "#8c7758", "#393e31", "#203f37", "#76b89b", "#293b2d", "#4d6946", "#6b7845", "#d9c280"]),
  "costa-afundada": perfil("nau", "Areia molhada e casco de carvalho", ["riacho", "terra\xE7os", "desfiladeiro"], ["#837a55", "#98956d", "#b2ac92", "#3e5758", "#176072", "#7accd6", "#455e57", "#50716c", "#65867c", "#ffe3ac"]),
  "mina-ambar": perfil("mina", "Cascalho e trilhos de mina", ["desfiladeiro", "terra\xE7os", "claustro"], ["#66513d", "#896747", "#bd9568", "#4d382e", "#593e2a", "#e69b42", "#6f4a30", "#885737", "#aa6a38", "#ffc35b"], "poeira"),
  "desfiladeiro-sal": perfil("arcoSal", "Lajes claras e crostas de sal", ["desfiladeiro", "terra\xE7os", "claustro"], ["#9a8279", "#b69d91", "#e2d2c0", "#65585c", "#6d6e84", "#c3d1e0", "#8d8079", "#aa968c", "#c1afa0", "#fff1d5"], "poeira"),
  "forja-submersa": perfil("caldeira", "Metal oxidado e canais", ["riacho", "terra\xE7os", "desfiladeiro"], ["#455457", "#677573", "#929787", "#363e42", "#285d64", "#6cadad", "#526565", "#667575", "#7c8575", "#ffb46e"]),
  "picos-vidro": perfil("vidro", "Gelo azul e cristal", ["desfiladeiro", "terra\xE7os", "riacho"], ["#587286", "#8cabc6", "#c2d7e7", "#43586b", "#254b71", "#8bdfef", "#476b8a", "#5893aa", "#90bfd4", "#c8fbff"], "gelo"),
  "deserto-cinza": perfil("torreCinza", "Cinzas e lajes escurecidas", ["claustro", "desfiladeiro", "terra\xE7os"], ["#68605b", "#898078", "#aca097", "#4a4146", "#442f3d", "#9b6476", "#595353", "#776d69", "#948277", "#ddbaa2"], "poeira"),
  "falesias-cobre": perfil("elevador", "Estratos de cobre e vigas de madeira", ["terra\xE7os", "desfiladeiro", "riacho"], ["#82543d", "#ac7656", "#bc8c66", "#4b342f", "#525952", "#8ae0b5", "#5b6956", "#799472", "#ad965f", "#f6bd86"]),
  "biblioteca-viva": perfil("estantes", "Piso de \xE1trio, ra\xEDzes e madeira", ["claustro", "terra\xE7os", "riacho"], ["#625844", "#82764d", "#b1a581", "#4a453c", "#43594d", "#a6b777", "#4b5743", "#626d46", "#7c7545", "#ffe09a"]),
  "campo-esporos": perfil("fungos", "Solo \xFAmido e col\xF4nias de fungos", ["claustro", "riacho", "terra\xE7os"], ["#5c4d66", "#8c6385", "#9a839b", "#47384e", "#3d486d", "#bd9ebd", "#6c5575", "#9d6b98", "#b983aa", "#ffd0e4"]),
  "bosque-invertido": perfil("raizes", "Ra\xEDzes grossas e troncos entrela\xE7ados", ["terra\xE7os", "desfiladeiro", "claustro"], ["#476355", "#6c8668", "#a0987b", "#38544b", "#2e6865", "#a0ddba", "#355449", "#58795a", "#7d9364", "#ddedaa"]),
  "bastilha-trovao": perfil("bastilha", "Basalto molhado e estruturas de ferro", ["desfiladeiro", "claustro", "terra\xE7os"], ["#414d65", "#566680", "#8189a1", "#343d58", "#303967", "#99b2f6", "#3c455e", "#4f5a78", "#64728f", "#d2e5ff"]),
  "recife-madreperola": perfil("coral", "Conchas, calc\xE1rio e corais", ["riacho", "terra\xE7os", "riacho"], ["#8c8f7c", "#a7a68d", "#ddc6b4", "#475e66", "#1c7080", "#91e1d4", "#b77c85", "#da9ea4", "#e4beb3", "#ffe3e0"]),
  "salao-espelhos": perfil("espelhos", "Piso polido e molduras douradas", ["claustro", "terra\xE7os", "desfiladeiro"], ["#686176", "#8d8295", "#c4b5b7", "#50465d", "#493d65", "#baa8e5", "#735c76", "#8b738f", "#ab8faa", "#ffdfaa"]),
  "pomar-celeste": perfil("pomar", "Terra\xE7os cultivados e cascatas", ["terra\xE7os", "riacho", "claustro"], ["#697449", "#96a372", "#b5aa80", "#4b573d", "#438184", "#c6eadf", "#53734e", "#88a66e", "#a8b87c", "#fff0ae"]),
  "vale-ossadas": perfil("ossadas", "Areia seca e ossos f\xF3sseis", ["claustro", "desfiladeiro", "terra\xE7os"], ["#927758", "#af956e", "#ccb795", "#634d3c", "#69483b", "#c68e6e", "#7b6952", "#9a8364", "#ad9376", "#fff0c7"], "poeira"),
  "cratera-rubra": perfil("cratera", "Basalto negro e lava", ["desfiladeiro", "riacho", "terra\xE7os"], ["#503e41", "#775048", "#946967", "#3d2b32", "#7a2517", "#ff9261", "#584042", "#74434b", "#906055", "#ffad76"], "magma")
};
var perfilCampoWilddraw = (bioma) => Object.prototype.hasOwnProperty.call(PERFIS_CAMPO_WILDDRAW, bioma) ? PERFIS_CAMPO_WILDDRAW[bioma] : PERFIS_CAMPO_WILDDRAW.jardim;

// src/react-app/components/games/jogos/limiar/campoPartidaWilddraw.ts
var mix = (v) => {
  v = Math.imul(v ^ v >>> 16, 2146121005);
  v = Math.imul(v ^ v >>> 15, 2221713035);
  return ((v ^ v >>> 16) >>> 0) / 4294967296;
};
var faixa = (t) => Math.max(0, Math.min(1, t));
var suave = (x) => {
  const v = faixa(x);
  return v * v * (3 - 2 * v);
};
var tipos = ["claustro", "riacho", "desfiladeiro", "terra\xE7os"];
function criarCampoPartidaWilddraw(semente, sentinela = false, bioma) {
  const acaso = (i) => mix((semente ^ Math.imul(i + 1, 2654435769)) >>> 0);
  const perfil2 = perfilCampoWilddraw(bioma ?? "jardim"), jardim = bioma === "jardim";
  const opcoes = bioma ? perfil2.tra\u00E7ados : tipos;
  const tipo = opcoes[Math.floor(acaso(0) * opcoes.length)], aberto = tipo === "claustro";
  const horizontal = tipo === "terra\xE7os" || tipo === "riacho" && ["sinos", "nau", "coral", "caldeira"].includes(perfil2.marco);
  const diagonal = tipo === "desfiladeiro" ? acaso(3) < 0.5 ? -0.46 : 0.46 : 0;
  const abertoAoMar = ["nau", "coral"].includes(perfil2.marco);
  const estreito = ["estantes", "espelhos", "caldeira"].includes(perfil2.marco);
  const cota = ["elevador", "pomar", "vidro", "raizes"].includes(perfil2.marco) ? 0.83 : ["estufa", "mina", "bastilha", "cratera", "arcoSal"].includes(perfil2.marco) ? 0.56 : 0.32;
  const margem = abertoAoMar ? 2.18 : estreito ? 1.06 : tipo === "desfiladeiro" ? 1.85 : tipo === "terra\xE7os" ? 1.45 : 1.25;
  const desvio = sentinela ? acaso(4) > 0.5 ? 4.2 : -4.2 : (acaso(4) - 0.5) * 3.4;
  const passoMax = horizontal ? 28 : 18;
  const pontes = [passoMax * (0.23 + 0.075 * acaso(5)), passoMax * (0.67 + 0.09 * acaso(9))];
  const meios = [{ x: 7.2 + acaso(10) * 2, y: 6.1 + acaso(11) * 5 }, { x: 19.4 + acaso(12) * 2, y: 7.4 + acaso(13) * 4 }];
  const centro = { x: 14, y: 9 };
  const arvoreDoPatio = { x: 4.9 + acaso(1022) * 1.1, y: 5.95 + acaso(9211) * 1.2, r: 0.76 };
  const trilhasJardim = tipo === "claustro" ? [[2.8, 13.7], [7.3, 12.9], [11.1, 9.4], [14.7, 9.1], [17.7, 11.3], [22.4, 10.3], [26.6, 7.1]] : tipo === "terra\xE7os" ? [[2.6, 14.4], [6.1, 13.6], [9.7, 10], [11.8, 8], [16.6, 7.8], [19.4, 4.5], [24.3, 3.5], [26.6, 5.7]] : [[2.3, 12.4], [5.9, 11.8], [9.4, 10.5], [13.2, 11.1], [17.4, 8.1], [21.5, 8.7], [26.1, 6.8]];
  function pertoDeTrilha(x, y) {
    for (let i = 0; i < trilhasJardim.length - 1; i++) {
      const [ax, ay] = trilhasJardim[i], [bx, by] = trilhasJardim[i + 1], dx = bx - ax, dy = by - ay;
      const t = faixa(((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy));
      if (Math.hypot(x - ax - t * dx, y - ay - t * dy) < 0.92 + Math.sin(i + t) * 0.22) return true;
    }
    return false;
  }
  const marco = sentinela ? null : aberto ? { x: 19.4, y: 5.6, tipo: "rotunda" } : tipo === "desfiladeiro" ? { x: 5.6, y: 5.2, tipo: "torre" } : null;
  const obstaculosTemplo = marco ? marco.tipo === "rotunda" ? Array.from({ length: 30 }, (_, i) => {
    const a2 = i * Math.PI / 15;
    return { x: marco.x + Math.cos(a2) * 2.03, y: marco.y + Math.sin(a2) * 2.03, r: 0.23, i };
  }).filter((c) => c.i > 2 && c.i < 27 && (c.i < 13 || c.i > 17)) : [{ x: marco.x, y: marco.y, r: 1.06, i: 0 }] : [];
  const obstaculos = jardim && aberto && !sentinela ? [...obstaculosTemplo, { ...arvoreDoPatio, i: 40 }] : obstaculosTemplo;
  function secao(x, y) {
    const t = horizontal ? x : y;
    const amplitude = jardim ? 1.03 : abertoAoMar ? 1.15 : estreito ? 0.28 : 0.61;
    const onda = amplitude * Math.sin(t * (abertoAoMar ? 0.25 : 0.46) + acaso(6) * 6) + 0.22 * Math.sin(t * 0.96);
    const banda = (horizontal ? y - 9 : x - 14) + desvio + diagonal * (t - 9) + onda;
    const ponte = Math.min(Math.abs(t - pontes[0]), Math.abs(t - pontes[1]));
    return { banda, ponte };
  }
  function borda(x, y) {
    const recuo = jardim ? 0.68 : abertoAoMar ? 0.8 : estreito ? 0.18 : 0.39;
    const lx = 0.62 + recuo * Math.sin(y * 0.47 + acaso(7) * 6), rx = 27.4 + recuo * Math.sin(y * 0.44 + 0.8);
    const ly = 0.67 + recuo * Math.sin(x * 0.43), ry = 17.34 + recuo * Math.sin(x * 0.38 + acaso(8) * 6);
    return Math.min(x - lx, rx - x, y - ly, ry - y);
  }
  function altura(x, y) {
    const ondula = 0.042 * Math.sin(x * 0.72 + y * 0.63) + 0.038 * Math.sin(y * 0.7 - x * 0.34);
    const volta = 0.82 + 0.18 * Math.sin((x - 2) / 7);
    const patamar = jardim ? (0.28 + 0.28 * Number(tipo === "terra\xE7os")) * suave((7.1 - y) / 3.4) * suave((x - 6.7) / 4.4) + 0.27 * suave((11.5 - x) / 4.1) * suave((12.4 - y) / 4.3) + 0.15 * suave((x + y - 26) / 3.8) : cota * volta * suave((y - 3.8) / 3.6) * suave((15 - x) / 6) + cota * 0.58 * suave((x + y - 27) / 5);
    if (aberto) return ondula + patamar + 0.12;
    const { banda, ponte } = secao(x, y);
    const vale = -0.14 + 0.37 * suave((Math.abs(banda) - margem) / 1.1);
    return ondula + vale + patamar + (ponte < 2.22 ? 0.05 * suave((2.22 - ponte) / 0.6) : 0);
  }
  function classe(x, y) {
    if (borda(x, y) < 0) return "borda";
    const { banda, ponte } = secao(x, y);
    if (!aberto && Math.abs(banda) < margem) return ponte < 1.9 ? "ponte" : "agua";
    if (!aberto && ponte < 1.02) return "trilha";
    if (jardim) {
      if (pertoDeTrilha(x, y)) return "trilha";
      if (marco?.tipo === "rotunda" && Math.abs(Math.hypot(x - marco.x, y - marco.y) - 2.75) < 0.59) return "trilha";
      return "terra";
    }
    if (["estantes", "espelhos", "estufa", "bastilha"].includes(perfil2.marco)) {
      const lado = Math.abs(x - centro.x), linha = Math.abs(y - centro.y);
      const galeria = Math.abs(lado - 5.8) < 0.93 || Math.abs(linha - 4.15) < 0.86;
      if (lado < 7.7 && linha < 5.6 && galeria || lado < 1.27 && linha < 6.1) return "trilha";
    } else if (["mina", "elevador", "arcoSal", "torreCinza", "ossadas", "cratera"].includes(perfil2.marco)) {
      const d = y - 7.9 - (x - 14) * 0.21 - 0.63 * Math.sin(x * 0.31 + acaso(11) * 5);
      if (Math.abs(d) < 1.14 || Math.abs(x - 6.4) < 0.74 && y < 7 || Math.abs(x - 21.9) < 0.82 && y > 10.8) return "trilha";
    } else if (abertoAoMar || ["sinos", "caldeira", "pomar"].includes(perfil2.marco)) {
      const lado = Math.abs(banda);
      if (!aberto && lado > margem + 0.38 && lado < margem + 1.52 && ponte < 5.8) return "trilha";
    } else if (aberto && Math.abs(Math.hypot((x - centro.x) * 0.79, y - centro.y) - 4.15) < 0.87) return "trilha";
    if (Math.abs(y - 9 - 0.94 * Math.sin(x * 0.28 + acaso(11) * 8)) < 0.91) return "trilha";
    if (meios.some((m2) => Math.hypot(x - m2.x, y - m2.y) < 1.74)) return "trilha";
    return "terra";
  }
  function solo(x, y, r = 0) {
    if (borda(x, y) < r) return void 0;
    if (!aberto) {
      const { banda, ponte } = secao(x, y);
      if (Math.abs(banda) < margem + r && ponte > 1.9 - r) return void 0;
    }
    if (obstaculos.some((o) => (x - o.x) ** 2 + (y - o.y) ** 2 < (o.r + r) ** 2)) return void 0;
    return altura(x, y);
  }
  if (solo(centro.x, centro.y, 1.1) === void 0) centro.x = horizontal ? 14 : 8.5;
  if (solo(centro.x, centro.y, 1.1) === void 0) centro.y = 4.8;
  return { tipo, perfil: perfil2, sentinela, semente, acaso, classe, solo, altura, secao, borda, centro, margem, pontes, horizontal, aberto, marco, obstaculos };
}
function contornoCampoWilddraw() {
  return [[{ x: 0.5, y: 0.5 }, { x: 27.5, y: 0.5 }, { x: 27.5, y: 17.5 }, { x: 0.5, y: 17.5 }]];
}

// src/react-app/components/games/jogos/limiar/terrenoWilddraw.ts
var TAU = 2 * Math.PI;
var clamp = (v, min, max) => Math.min(max, Math.max(min, v));
var lerp = (a2, b, t) => a2 + (b - a2) * t;
function gerarTerrenoWilddraw(semente, bioma) {
  const plano = montarPlanoBioma(semente), r = acasoWilddraw(semente ^ 3017232537), tipo = plano.tipoTrajeto;
  const molhado = ["brejo-sinos", "costa-afundada", "forja-submersa", "recife-madreperola", "estufas-geada", "geada"].includes(bioma);
  const dunas = bioma === "deserto-cinza" || bioma === "desfiladeiro-sal";
  const quatro = r() < 0.28;
  const layouts = [
    [[-1.6, -0.25, 1.9, 1.24, 0.11], [1.83, 0.29, 1.26, 1.14, -0.03]],
    [[-1.31, 0.83, 1.86, 1.22, 0], [1.38, -0.91, 1.16, 1.22, 0.48]],
    [[-0.52, -0.08, 1.54, 1.42, 0.12], [1.98, -0.89, 0.99, 0.92, -0.04], [-1.79, 1.98, 1.12, 0.82, 0.26], ...quatro ? [[-2.12, -1.81, 0.84, 0.78, 0.04]] : []],
    [[0, 0, 3.24, 2.16, 0.13]]
  ];
  const layout = layouts[tipo], n = layout.length;
  const eixo = (r() - 0.5) * 1.55, espelho = r() < 0.5 ? -1 : 1;
  const c = Math.cos(eixo), s = Math.sin(eixo);
  const ilhas = layout.map(([x, z, rx, rz, y], i) => {
    const px = (x + (r() - 0.5) * 0.38) * espelho, pz = z + (r() - 0.5) * 0.38;
    const maior = i === 0;
    return {
      x: px * c - pz * s,
      z: px * s + pz * c,
      y: y + (r() - 0.5) * 0.12,
      rx: rx * (0.92 + r() * 0.14),
      rz: rz * (0.94 + r() * 0.15),
      giro: eixo + (r() - 0.5) * 0.71,
      fase: r() * TAU,
      perfil: tipo,
      relevo: (molhado ? 0.085 : dunas ? 0.23 : tipo === 3 ? 0.34 : 0.2) * (0.85 + r() * 0.55),
      escarpa: (tipo === 1 && i === 1 ? 0.65 : maior ? 0.43 : 0.34) + r() * 0.14,
      borda: dunas ? 0.12 : tipo === 3 ? 0.26 : 0.15 + r() * 0.07
    };
  });
  const conectadas = /* @__PURE__ */ new Set([0]), ligacoes = [];
  while (conectadas.size < n) {
    let a2 = 0, b = 0, dist = Infinity;
    for (const i of conectadas) for (let j = 0; j < n; j++) if (!conectadas.has(j)) {
      const d = Math.hypot(ilhas[i].x - ilhas[j].x, ilhas[i].z - ilhas[j].z);
      if (d < dist) {
        dist = d;
        a2 = i;
        b = j;
      }
    }
    conectadas.add(b);
    ligacoes.push({
      a: a2,
      b,
      largura: (tipo === 0 ? 0.73 : 0.5) + r() * 0.15,
      altura: tipo === 1 ? 0.025 : 0.04 + r() * 0.07,
      curva: (r() - 0.5) * 0.43,
      rotulo: molhado ? "passarela" : tipo === 1 ? "rampa" : "ponte"
    });
  }
  return { tipo, ilhas, ligacoes };
}
function limiteIlha(ilha, a2) {
  const p = ilha.fase;
  const enseada = ilha.perfil === 3 ? 0.3 * Math.pow(Math.max(0, Math.cos(a2 - p)), 8) : 0;
  return 1 - enseada + ilha.borda * (0.57 * Math.sin(3 * a2 + p) + 0.36 * Math.cos(5 * a2 - p) + 0.22 * Math.sin(9 * a2 + p) + 0.15 * Math.cos(13 * a2 - 2 * p));
}
function pontoIlha(ilha, a2, t) {
  const r = t * limiteIlha(ilha, a2), lx = Math.cos(a2) * ilha.rx * r, lz = Math.sin(a2) * ilha.rz * r;
  const c = Math.cos(ilha.giro), s = Math.sin(ilha.giro), x = ilha.x + lx * c - lz * s, z = ilha.z + lx * s + lz * c;
  const ondas = 0.5 * Math.sin(lx * 1.85 + lz * 0.62 + ilha.fase) + 0.25 * Math.cos(lz * 2.75 - lx * 0.72 - ilha.fase) + 0.085 * Math.sin(lx * 7 + lz * 3.8 + ilha.fase);
  const crista = ilha.perfil === 3 ? 0.42 * Math.pow(Math.max(0, -Math.cos(a2 - ilha.fase)), 2) * t ** 2 * (1 - 0.25 * t) : ilha.perfil === 1 ? 0.11 * (1 + Math.sin(a2 + ilha.fase)) * t * t : 0;
  const y = ilha.y + ilha.relevo * (ondas + 0.28 * (1 - t * t)) + crista - 0.05 * t ** 6;
  return [x, y, z];
}
function coordenadaIlha(ilha, x, z) {
  const dx = x - ilha.x, dz = z - ilha.z, c = Math.cos(ilha.giro), s = Math.sin(ilha.giro);
  const u = (dx * c + dz * s) / ilha.rx, v = (-dx * s + dz * c) / ilha.rz;
  const a2 = Math.atan2(v, u);
  return { a: a2, t: Math.hypot(u, v) / limiteIlha(ilha, a2) };
}
function percursoLigacao(a2, b, l) {
  const dx = b.x - a2.x, dz = b.z - a2.z, d = Math.hypot(dx, dz), ux = dx / d, uz = dz / d;
  const bordaA = coordenadaIlha(a2, a2.x + ux, a2.z + uz), bordaB = coordenadaIlha(b, b.x - ux, b.z - uz);
  const margem = l.largura > 0.7 ? 0.62 : 0.67;
  function cabeceira(ilha, angulo) {
    let ponto = pontoIlha(ilha, angulo, margem);
    for (let raio = margem; raio > 0.24; raio -= 0.06) {
      ponto = pontoIlha(ilha, angulo, raio);
      if ([-l.largura / 2, l.largura / 2].every((lado) => coordenadaIlha(ilha, ponto[0] - uz * lado, ponto[2] + ux * lado).t < 0.92)) break;
    }
    return ponto;
  }
  const p = cabeceira(a2, bordaA.a), q = cabeceira(b, bordaB.a);
  return (t, lado = 0) => {
    const desvio = Math.sin(Math.PI * t) * l.curva;
    const x = lerp(p[0], q[0], t) - uz * (lado + desvio), z = lerp(p[2], q[2], t) + ux * (lado + desvio);
    const ia = coordenadaIlha(a2, x, z), ib = coordenadaIlha(b, x, z);
    const chaoA = pontoIlha(a2, ia.a, clamp(ia.t, 0, 1))[1];
    const chaoB = pontoIlha(b, ib.a, clamp(ib.t, 0, 1))[1];
    const suave2 = (u) => {
      const q2 = clamp(u, 0, 1);
      return q2 * q2 * (3 - 2 * q2);
    };
    const yBase = lerp(p[1] + 0.028, q[1] + 0.028, t) + Math.sin(Math.PI * t) * l.altura;
    let y = yBase + (1 - suave2(t / 0.27)) * (chaoA - p[1]) + (1 - suave2((1 - t) / 0.27)) * (chaoB - q[1]);
    y = Math.max(
      y,
      lerp(y, chaoA + 0.028, (1 - suave2((ia.t - 1) / 0.16)) * suave2((1 - t) / 0.22)),
      lerp(y, chaoB + 0.028, (1 - suave2((ib.t - 1) / 0.16)) * suave2(t / 0.22))
    );
    y = lerp(y, chaoA + 0.028, 1 - suave2(t / 0.15));
    y = lerp(y, chaoB + 0.028, 1 - suave2((1 - t) / 0.15));
    return [x, y, z];
  };
}

// src/react-app/components/games/jogos/limiar/mapaPartidaWilddraw.ts
var CENTRO_X = 14;
var CENTRO_Y = 9;
var S = 2.2;
var G = 0.31;
var COL = 91;
var LIN = 58;
var dirs = [[1, 0], [-1, 0], [0, 1], [0, -1]];
var distancia = (p, q) => Math.hypot(p.x - q.x, p.y - q.y);
var sementeDoAndarWilddraw = (raiz, andar) => raiz + Math.imul(andar - 1, 2654435769) >>> 0;
var projetarTerrenoWilddraw = ([x, , z]) => ({ x: CENTRO_X + x * S, y: CENTRO_Y + z * S });
function criarMapa(semente, bioma, campoNovo = false, sentinela = false) {
  const campo2 = campoNovo ? criarCampoPartidaWilddraw(semente, sentinela, bioma) : void 0;
  const forma = campo2 ? void 0 : gerarTerrenoWilddraw(semente, bioma);
  const travessias = forma?.ligacoes.map((l) => {
    const curva = percursoLigacao(forma.ilhas[l.a], forma.ilhas[l.b], l);
    const largura = (t) => l.largura / 2 * (l.rotulo === "passarela" ? 1 : 0.88 + 0.12 * Math.cos(t * 2 * Math.PI));
    return { curva, largura, amostras: Array.from({ length: 25 }, (_, i) => curva(i / 24)) };
  }) ?? [];
  function solo(x, y, r = 0) {
    if (campo2) return campo2.solo(x, y, r);
    const sx = (x - CENTRO_X) / S, sz = (y - CENTRO_Y) / S, folga = r / S;
    let h;
    for (const ilha of forma?.ilhas ?? []) {
      const u = coordenadaIlha(ilha, sx, sz);
      if (u.t <= 1 - folga / Math.min(ilha.rx, ilha.rz)) h = Math.max(h ?? -Infinity, pontoIlha(ilha, u.a, u.t)[1]);
    }
    for (const { largura, amostras } of travessias) {
      for (let i = 0; i < 24; i++) {
        const a2 = amostras[i], b = amostras[i + 1], dx = b[0] - a2[0], dz = b[2] - a2[2];
        const t = Math.min(1, Math.max(0, ((sx - a2[0]) * dx + (sz - a2[2]) * dz) / (dx * dx + dz * dz || 1)));
        if ((sx - a2[0] - dx * t) ** 2 + (sz - a2[2] - dz * t) ** 2 <= Math.max(0, largura((i + t) / 24) - folga) ** 2)
          h = Math.max(h ?? -Infinity, a2[1] + (b[1] - a2[1]) * t);
      }
    }
    return h;
  }
  const anda = (x, y, r = 0.29) => solo(x, y, r) !== void 0;
  const ponto = (i) => ({ x: (i % COL + 0.5) * G, y: (Math.floor(i / COL) + 0.5) * G });
  const casas = new Uint8Array(COL * LIN);
  const vivas = [];
  for (let i = 0; i < casas.length; i++) {
    const q = ponto(i);
    if (anda(q.x, q.y, 0.26)) {
      casas[i] = 1;
      vivas.push(i);
    }
  }
  const vizinhos = (i) => dirs.flatMap(([dx, dy]) => {
    const x = i % COL + dx, y = Math.floor(i / COL) + dy;
    return x >= 0 && x < COL && y >= 0 && y < LIN && casas[y * COL + x] ? [y * COL + x] : [];
  });
  function proximo(q) {
    const cx = Math.max(0, Math.min(COL - 1, Math.floor(q.x / G))), cy = Math.max(0, Math.min(LIN - 1, Math.floor(q.y / G)));
    let melhor = -1, d = Infinity;
    for (let j = Math.max(0, cy - 3); j <= Math.min(LIN - 1, cy + 3); j++) for (let i = Math.max(0, cx - 3); i <= Math.min(COL - 1, cx + 3); i++) {
      const k = j * COL + i;
      if (!casas[k]) continue;
      const m2 = distancia(q, ponto(k));
      if (m2 < d) {
        d = m2;
        melhor = k;
      }
    }
    return melhor;
  }
  const origem = forma?.ilhas[0];
  const centro = campo2?.centro ?? projetarTerrenoWilddraw([origem?.x ?? 0, 0, origem?.z ?? 0]);
  const chegaveis = [], visitados = new Uint8Array(casas.length);
  const inicial = proximo(centro);
  if (inicial >= 0) {
    visitados[inicial] = 1;
    chegaveis.push(inicial);
  }
  for (let i = 0; i < chegaveis.length; i++) for (const k of vizinhos(chegaveis[i])) if (!visitados[k]) {
    visitados[k] = 1;
    chegaveis.push(k);
  }
  for (const k of vivas) if (!visitados[k]) casas[k] = 0;
  const pontos = chegaveis.map(ponto);
  const rotas = /* @__PURE__ */ new Map();
  function reto(a2, b, r) {
    const n = Math.ceil(distancia(a2, b) / 0.45);
    for (let t = 1; t <= n; t++) if (!anda(a2.x + (b.x - a2.x) * t / n, a2.y + (b.y - a2.y) * t / n, r)) return false;
    return true;
  }
  function rumo(a2, b, r = 0.28) {
    if (reto(a2, b, r)) return b;
    const fim = proximo(b), origem2 = proximo(a2);
    if (fim < 0 || origem2 < 0 || origem2 === fim) return b;
    let rota = rotas.get(fim);
    if (!rota) {
      if (rotas.size >= 10) rotas.delete(rotas.keys().next().value);
      rota = new Int16Array(casas.length).fill(-1);
      rota[fim] = fim;
      const fila = [fim];
      for (let i = 0; i < fila.length; i++) for (const k of vizinhos(fila[i])) if (rota[k] < 0) {
        rota[k] = fila[i];
        fila.push(k);
      }
      rotas.set(fim, rota);
    }
    const seguinte = rota[origem2];
    if (seguinte < 0) return b;
    return ponto(seguinte);
  }
  const contornos = campo2 ? contornoCampoWilddraw() : forma?.ilhas.map((ilha) => Array.from({ length: 64 }, (_, i) => projetarTerrenoWilddraw(pontoIlha(ilha, i * Math.PI / 32, 1)))) ?? [];
  const pontes = campo2 ? [] : travessias.map(({ curva, largura }) => [
    ...Array.from({ length: 25 }, (_, i) => projetarTerrenoWilddraw(curva(i / 24, -largura(i / 24)))),
    ...Array.from({ length: 25 }, (_, i) => projetarTerrenoWilddraw(curva(1 - i / 24, largura(1 - i / 24))))
  ]);
  return { semente, bioma, campo: campo2, centro, solo, anda, rumo, pontos, contornos, pontes };
}
var mapas = /* @__PURE__ */ new Map();
function mapaDaPartidaWilddraw(e) {
  if (!Number.isInteger(e.sementeTerreno)) return void 0;
  const semente = sementeDoAndarWilddraw(e.sementeTerreno, e.andarCenario ?? e.andar);
  const chave = e.bioma + ":" + semente + ":" + Boolean(e.campoWilddraw) + ":" + Boolean(e.sentinela);
  let mapa = mapas.get(chave);
  if (!mapa) {
    if (mapas.size >= 8) mapas.delete(mapas.keys().next().value);
    mapa = criarMapa(semente, e.bioma, e.campoWilddraw, e.sentinela);
    mapas.set(chave, mapa);
  }
  return mapa;
}

// src/react-app/components/games/jogos/limiar/catalogoBiomasWilddraw.ts
var CATALOGO_WILDDRAW = [
  { id: "jardim", asset: "jardim-ruinas", nome: "Jardim das Ru\xEDnas", ambiente: "Pedra antiga e vegeta\xE7\xE3o", nevoa: "#799171", fundo: "#182724", detalhe: "#dbcda1" },
  { id: "geada", asset: "estufas-geada", nome: "Estufas de Geada", ambiente: "Vidro, metal e gelo", nevoa: "#759ca8", fundo: "#152934", detalhe: "#c6dce0" },
  { id: "eclipse", asset: "ruinas-eclipse", nome: "Ru\xEDnas do Eclipse", ambiente: "Penumbra e mon\xF3litos", nevoa: "#746684", fundo: "#231d32", detalhe: "#cec0dc" },
  { id: "brejo-sinos", asset: "brejo-sinos", nome: "Brejo dos Sinos", ambiente: "Passarelas de madeira sobre \xE1gua escura", nevoa: "#667e63", fundo: "#172721", detalhe: "#c2cfa0" },
  { id: "costa-afundada", asset: "costa-afundada", nome: "Costa Afundada", ambiente: "Um casco partido encalhado entre recifes e mar\xE9s", nevoa: "#658f91", fundo: "#17303a", detalhe: "#cbdfd0" },
  { id: "mina-ambar", asset: "mina-ambar", nome: "Mina de \xC2mbar", ambiente: "Trilhos entram por uma encosta de min\xE9rio \xE2mbar", nevoa: "#94744e", fundo: "#2f211e", detalhe: "#f1cd91" },
  { id: "desfiladeiro-sal", asset: "desfiladeiro-sal", nome: "Desfiladeiro de Sal", ambiente: "Lajes claras, crostas de sal e um arco erodido", nevoa: "#a59a8e", fundo: "#41363a", detalhe: "#efe3c7" },
  { id: "forja-submersa", asset: "forja-submersa", nome: "Forja Submersa", ambiente: "Caldeiras e v\xE1lvulas cortam canais alagados", nevoa: "#677f7b", fundo: "#182b2d", detalhe: "#e2bd92" },
  { id: "picos-vidro", asset: "picos-vidro", nome: "Picos de Vidro", ambiente: "Espig\xF5es azulados em ilhotas partidas", nevoa: "#7e9aa9", fundo: "#243341", detalhe: "#cce6f0" },
  { id: "deserto-cinza", asset: "deserto-cinza", nome: "Deserto de Cinza", ambiente: "Dunas de p\xF3 engolem as ru\xEDnas de uma torre", nevoa: "#857b78", fundo: "#2f2529", detalhe: "#ddc6b1" },
  { id: "falesias-cobre", asset: "falesias-cobre", nome: "Fal\xE9sias de Cobre", ambiente: "Um elevador de madeira liga patamares minerais", nevoa: "#8e7767", fundo: "#302620", detalhe: "#eac099" },
  { id: "biblioteca-viva", asset: "biblioteca-viva", nome: "Biblioteca Viva", ambiente: "Ra\xEDzes invadem estantes em torno de um \xE1trio", nevoa: "#827365", fundo: "#302720", detalhe: "#e5c7a1" },
  { id: "campo-esporos", asset: "campo-esporos", nome: "Campo de Esporos", ambiente: "Copas de fungo cobrem encostas \xFAmidas", nevoa: "#786989", fundo: "#2e2135", detalhe: "#e9b9dc" },
  { id: "bosque-invertido", asset: "bosque-invertido", nome: "Bosque Invertido", ambiente: "\xC1rvores suspensas crescem sob uma laje flutuante", nevoa: "#657b74", fundo: "#1b2c2b", detalhe: "#d0dfb3" },
  { id: "bastilha-trovao", asset: "bastilha-trovao", nome: "Bastilha do Trov\xE3o", ambiente: "Torres negras e para-raios sob um c\xE9u carregado", nevoa: "#727d9f", fundo: "#1e2537", detalhe: "#d1d7eb" },
  { id: "recife-madreperola", asset: "recife-madreperola", nome: "Recife de Madrep\xE9rola", ambiente: "Corais em leque rodeiam uma concha aberta", nevoa: "#6f9e9b", fundo: "#19363f", detalhe: "#f1d7cf" },
  { id: "salao-espelhos", asset: "salao-espelhos", nome: "Sal\xE3o dos Espelhos", ambiente: "P\xF3rticos dourados se desenham sobre um piso polido", nevoa: "#8a8797", fundo: "#30283c", detalhe: "#eddaae" },
  { id: "pomar-celeste", asset: "pomar-celeste", nome: "Pomar Celeste", ambiente: "Pomares em terra\xE7os por onde desce uma cascata", nevoa: "#819369", fundo: "#25352b", detalhe: "#e5dab4" },
  { id: "vale-ossadas", asset: "vale-ossadas", nome: "Vale das Ossadas", ambiente: "Um esqueleto colossal aflora entre areia e pedra", nevoa: "#9b8265", fundo: "#3e2f26", detalhe: "#ead5b4" },
  { id: "cratera-rubra", asset: "cratera-rubra", nome: "Cratera Rubra", ambiente: "Fendas incandescentes cortam uma caldeira de basalto", nevoa: "#9b6254", fundo: "#382126", detalhe: "#f3b095" }
];
var BIOMAS_WILDDRAW = CATALOGO_WILDDRAW.map((b) => ({ ...b, jogavel: b.id }));
var BIOMAS_JOGAVEIS = CATALOGO_WILDDRAW.map((b) => b.id);
var BIOMAS_WILDDRAW_LEGADOS = ["jardim", "geada", "eclipse"];

// src/react-app/components/games/jogos/limiar/campanhaWilddraw.ts
function proximoBiomaWilddraw(raiz, capitulo, anterior, legado = false) {
  const opcoes = (legado ? BIOMAS_WILDDRAW_LEGADOS : BIOMAS_JOGAVEIS).filter((b) => b !== anterior);
  const r = acasoWilddraw(sementeDoAndarWilddraw(raiz, capitulo) ^ 520268668);
  return opcoes[Math.floor(r() * opcoes.length)];
}

// src/react-app/utils/games/cartasLimiar.ts
var ELEMENTOS = ["brasa", "gelo", "fa\xEDsca", "n\xE9voa"];
var m = (id, nome, texto, raro, efeito) => ({ id, nome, texto, raro, efeito });
var a = (id, nome, texto, raro, a2) => m(id, nome, texto, raro, { a: a2 });
var CARTAS_LIMIAR = [
  a("quartzo", "Voto de Quartzo", "Reforce todo o seu dano.", 3, { for\u00E7a: 0.28 }),
  a("trindade", "Tr\xEAs F\xF4legos", "Ganhe vigor, pot\xEAncia e cad\xEAncia.", 3, { for\u00E7a: 0.14, vida: 0.2, cad\u00EAncia: 0.18 }),
  a("espelho", "Eco do Disparo", "Cada ataque solta uma segunda rajada.", 3, { rajada: 1, cad\u00EAncia: -0.09 }),
  a("erosao", "Limiar de Eros\xE3o", "Crie uma \xE1rea que fere e fragiliza criaturas pr\xF3ximas.", 3, { aura: 1 }),
  a("meridiano", "Meridiano Vivo", "Seu ataque carregado vira um feixe cont\xEDnuo.", 3, { feixe: 1, cad\u00EAncia: -0.18, perfurar: 2 }),
  a("raizfund", "Raiz Ancestral", "Ganhe um grande refor\xE7o de vida m\xE1xima.", 3, { vida: 0.38 }),
  a("umbral", "\xC9gide do Umbral", "Bloqueie o primeiro dano de cada est\xE1gio.", 3, { guarda: 1 }),
  a("regente", "Regente de Cristal", "Invoque um familiar que ca\xE7a com pulsos.", 3, { familiarRei: 1 }),
  a("constelacao", "Queda de Constela\xE7\xF5es", "Meteoros recorrentes criam ondas de choque.", 3, { meteoro: 1, meteoroChoque: 1 }),
  a("espectro", "Lanterna de L\xE2minas", "L\xE2minas aut\xF4nomas invocam pulsos \xE0 dist\xE2ncia.", 3, { l\u00E2mina: 1, feixe: 1 }),
  a("trama", "Trama das Luas", "\xD3rbitas deixam um rastro de energia entre si.", 3, { teia: 1, lua: 1 }),
  a("bigorna", "Bigorna Leve", "Aumente sensivelmente a pot\xEAncia.", 2, { for\u00E7a: 0.23 }),
  a("tit\xE3", "F\xF4lego de Pedra", "Pot\xEAncia e vida crescem; deslocamento e esquiva caem.", 2, { for\u00E7a: 0.21, vida: 0.24, passo: -0.12, gigante: 1 }),
  a("vinculo", "V\xEDnculo Solto", "Elimina a penalidade de cad\xEAncia em movimento, mas reduz a pot\xEAncia.", 2, { aut\u00F4nomo: 1, for\u00E7a: -0.22, cad\u00EAncia: -0.14 }),
  a("janela", "Janela Aberta", "Ganhe cad\xEAncia e velocidade.", 2, { cad\u00EAncia: 0.23, passo: 0.22 }),
  a("olho", "Semente B\xFAssola", "Seus pulsos seguem o alvo; cada um perde um pouco de impacto.", 2, { guiada: 1, arma: -0.11 }),
  a("leque", "Leque Quebrado", "Acrescente disparos nos dois lados.", 2, { diagonal: 1 }),
  a("eclipse", "Halo em Marcha", "Libere um anel que atravessa v\xE1rios alvos.", 2, { anel: 1, cad\u00EAncia: -0.16, perfurar: 4 }),
  a("fratura", "Fenda na Rocha", "Pulsos atravessam barreiras de pedra.", 2, { parede: 50 }),
  a("colibri", "Passo do Colibri", "Ande mais r\xE1pido, fique menor e esquive melhor.", 2, { passo: 0.17, pequeno: 0.25, esquiva: 0.13 }),
  a("mare", "Mar\xE9 Nascente", "Ignore o peso dos terrenos encharcados.", 2, { passo: 0.21, pequeno: 0.05 }),
  a("silencio", "C\xEDrculo Silente", "Desacelere amea\xE7as pr\xF3ximas.", 2, { lentid\u00E3o: 1 }),
  a("retorno", "Volta das Cinzas", "Retorne uma vez com a vida restaurada.", 2, { segunda: 1 }),
  m("solalto", "Sol de Vidro", "A brasa queima por mais tempo e causa mais dano.", 2, { aprimora: "brasa" }),
  m("tormenta", "Arquivo da Tormenta", "Fa\xEDscas se propagam a mais criaturas.", 2, { aprimora: "fa\xEDsca" }),
  m("fungo", "Jardim de Esporos", "N\xE9voa t\xF3xica persiste e causa mais dano.", 2, { aprimora: "n\xE9voa" }),
  m("inverno", "Lago de Inverno", "Gelo imobiliza a criatura por mais tempo.", 2, { aprimora: "gelo" }),
  m("faroleiro", "Faroleiro de Prisma", "Receba um familiar de luz concentrada.", 2, { familiar: "prisma" }),
  a("coro", "Coro dos Vigias", "Seus familiares atacam mais e melhor.", 2, { familiarForte: 0.5, familiarR\u00E1pido: 0.32 }),
  a("tresceu", "Pedras Peregrinas", "Ataques podem invocar meteoros.", 2, { meteoroAcerto: 0.22 }),
  a("chuva", "Chuva G\xEAmea", "Meteoros \xE0s vezes caem em pares.", 2, { meteoroDuplo: 1 }),
  m("orbprisma", "\xD3rbita Prism\xE1tica", "Duas luas de prisma causam dano ao dar voltas.", 2, { \u00F3rbita: "prisma" }),
  a("orbconst", "Quatro Luas", "Quatro luas neutras passam a acompanhar voc\xEA.", 2, { lua: 4 }),
  a("escrita", "Escrita Elemental", "As l\xE2minas herdam suas infus\xF5es.", 2, { l\u00E2minaElemento: 1 }),
  a("t\xEAmpera", "T\xEAmpera Estelar", "L\xE2minas ganham mais impacto.", 2, { l\u00E2minaForte: 0.55 }),
  a("duplo", "L\xE2mina Irm\xE3", "Invoque uma l\xE2mina adicional sempre que o efeito ativar.", 2, { l\u00E2minaDobro: 1 }),
  a("acordo", "Acordo na Penumbra", "Ganhe pot\xEAncia e encontre o Guia do \xD4nus ap\xF3s um guardi\xE3o.", 1, { for\u00E7a: 0.11, chamaGuia: 1 }),
  a("sequ\xEAncia", "Dan\xE7a da Ca\xE7ada", "Abates aumentam o dano por um per\xEDodo curto.", 1, { abateDano: 0.13 }),
  a("coleciona", "Ventre de \xC2mbar", "Cora\xE7\xF5es tamb\xE9m aumentam a for\xE7a.", 1, { cora\u00E7\u00E3oDano: 0.07 }),
  a("im\xF3vel", "Voto de Quietude", "Ataques consecutivos parado crescem em pot\xEAncia e cad\xEAncia.", 1, { firme: 1 }),
  a("colado", "Espiral Curta", "Aumente cad\xEAncia e dano a curta dist\xE2ncia; encurte o alcance.", 1, { perto: 0.24, cad\u00EAncia: 0.6, alcance: -2.5 }),
  a("asa", "Voo de Sal", "Ataques cr\xEDticos ficam mais frequentes.", 1, { cr\u00EDtico: 0.24 }),
  a("veloz", "Luz Estilha\xE7ada", "Mais cad\xEAncia com menos impacto por pulso.", 1, { cad\u00EAncia: 0.62, arma: -0.18 }),
  a("brisa", "Compasso da Brisa", "D\xEA mais passos e dispare mais r\xE1pido.", 1, { cad\u00EAncia: 0.11, passo: 0.13 }),
  a("frente", "Par de Pontas", "Adicione um pulso frontal com custo de dano por pulso.", 1, { frente: 1, arma: -0.13 }),
  a("cometa", "Cometa Comprimido", "Carregue um pulso grande, capaz de atravessar inimigos.", 1, { carregar: 1, perfurar: 2, cad\u00EAncia: -0.15 }),
  a("rompe", "Quartzo Perfurante", "Atravesse criaturas atingidas.", 1, { perfurar: 2 }),
  a("ramo", "Ramo Fraturado", "Ao acertar, solte fragmentos laterais.", 1, { dividir: 1 }),
  a("reflete", "Fios Saltitantes", "Ap\xF3s contato, salte para outra criatura.", 1, { ricochete: 2 }),
  a("limpa", "Faixa de Anistia", "O pr\xF3ximo elixir apaga amea\xE7as em movimento.", 1, { po\u00E7\u00E3oLimpa: 1, sorte: 0.18 }),
  a("dado", "Ficha da Fortuna", "Melhore as raridades e a esquiva.", 1, { sorte: 0.25, esquiva: 0.09 }),
  a("ventania", "Marcha de Vendaval", "Movimento mais r\xE1pido e sopros peri\xF3dicos.", 1, { passo: 0.3, vento: 1 }),
  a("nutre", "Cora\xE7\xE3o Verde", "Cora\xE7\xF5es aumentam a vida m\xE1xima.", 1, { cora\u00E7\u00E3oVida: 0.055 }),
  a("fonte", "Fonte de Orvalho", "Aumente vida m\xE1xima e cure imediatamente.", 1, { vida: 0.14, cura: 1 }),
  a("recipiente", "Vaso Vital", "Receba mais vida e cura ao pegar cora\xE7\xE3o.", 1, { vida: 0.13, cora\u00E7\u00E3oCura: 0.15 }),
  a("ref\xFAgio", "Ref\xFAgio de Seda", "Mais vida e breve prote\xE7\xE3o ap\xF3s levar dano.", 1, { vida: 0.14, breve: 1 }),
  a("frascos", "Frasco de Estase", "Elixires garantem invulnerabilidade breve.", 1, { po\u00E7\u00E3oEscudo: 1 }),
  a("pomos", "Colheita Cheia", "Recompensas de campo ficam mais frequentes.", 1, { pot\u00EAnciaPo\u00E7\u00E3o: 1 }),
  m("brasa", "Selo de Brasa", "Ataques aplicam queimadura.", 1, { infunde: "brasa" }),
  m("raio", "Selo de Fa\xEDsca", "Ataques ricocheteiam energia em criaturas pr\xF3ximas.", 1, { infunde: "fa\xEDsca" }),
  m("veneno", "Selo de N\xE9voa", "Ataques aplicam dano persistente.", 1, { infunde: "n\xE9voa" }),
  m("gelo", "Selo de Gelo", "Ataques congelam criaturas periodicamente.", 1, { infunde: "gelo" }),
  m("peteco", "Coruja de Eco", "Familiar que ataca em salvas.", 1, { familiar: "eco", a: { familiarMulti: 1 } }),
  a("ra\xE7afam", "Ordem do Guardi\xE3o", "Aumente a for\xE7a dos familiares.", 1, { familiarForte: 0.45 }),
  a("luaalta", "Lua de Ver\xE3o", "\xD3rbitas causam mais dano.", 1, { luaForte: 0.55 }),
  a("triagem", "Guarda de Entrada", "L\xE2minas aparecem no come\xE7o de um est\xE1gio.", 1, { l\u00E2minaInicial: 1 }),
  a("dan\xE7a", "Ponte de L\xE2minas", "Invoque l\xE2minas durante o combate.", 1, { l\u00E2mina: 1 }),
  a("golpebaixo", "\xDAltimo Suspiro", "Com pouca vida, dispare mais forte e mais r\xE1pido.", 1, { ferido: 0.28, cr\u00EDtico: 0.08 }),
  a("rocha", "Fragmento de For\xE7a", "Aumente a pot\xEAncia.", 0, { for\u00E7a: 0.11 }),
  a("pulso", "Ritmo de Folha", "Aumente a cad\xEAncia.", 0, { cad\u00EAncia: 0.12 }),
  a("seda", "Cal\xE7ado de Musgo", "Aumente a velocidade de deslocamento.", 0, { passo: 0.12 }),
  a("sangue", "N\xE9ctar de Vida", "Ganhe vida m\xE1xima.", 0, { vida: 0.11 }),
  a("orvalho", "Gota de Cura", "Restaure parte do f\xF4lego agora.", 0, { cura: 0.32 }),
  a("fechadura", "Pulso de Defesa", "Ao perder vida, cause mais dano por alguns segundos.", 0, { breve: 1, ferido: 0.14 }),
  a("sentinela", "Contra o Colosso", "Cause mais dano a guardi\xF5es e recupere vida no in\xEDcio da luta.", 0, { chefe: 0.24, curaChefe: 1 }),
  a("longa", "Luz do Horizonte", "Pulsos distantes ganham for\xE7a.", 0, { longe: 0.45 }),
  a("frascofuria", "Gole de \xCDmpeto", "Elixires ativam cad\xEAncia e cr\xEDtico tempor\xE1rios.", 0, { po\u00E7\u00E3oFrenesi: 1 }),
  a("quina", "Paredes Vivas", "Pulsos ricocheteiam em muros.", 0, { parede: 2 }),
  a("tras", "Reflexo de Costas", "Adicione um disparo atr\xE1s.", 0, { costas: 1 }),
  a("trilha", "Passos de Brasa", "Deixe fogo por onde passa.", 0, { trilha: 1 }),
  a("respira", "Pulm\xE3o de Musgo", "Recupere vida aos poucos quando estiver ferido.", 0, { recupera: 1 }),
  a("recolhe", "N\xE9ctar da Ca\xE7ada", "Abater uma criatura pode recuperar vida.", 0, { abateCura: 0.26 }),
  m("pbrasa", "Mariposa Rubra", "Familiar de brasa.", 0, { familiar: "brasa" }),
  m("praio", "Mariposa Dourada", "Familiar de fa\xEDsca.", 0, { familiar: "fa\xEDsca" }),
  m("pveneno", "Mariposa Violeta", "Familiar de n\xE9voa.", 0, { familiar: "n\xE9voa" }),
  m("pgelo", "Mariposa Polar", "Familiar de gelo.", 0, { familiar: "gelo" }),
  a("quedaabate", "Fragmento Cadente", "Abates podem chamar um meteoro.", 0, { meteoroAbate: 0.37 }),
  m("tbrasa", "Elixir Rubro", "Elixires conjuram um meteoro de brasa.", 0, { po\u00E7\u00E3o: "brasa" }),
  m("traio", "Elixir Dourado", "Elixires conjuram um meteoro de fa\xEDsca.", 0, { po\u00E7\u00E3o: "fa\xEDsca" }),
  m("tveneno", "Elixir Violeta", "Elixires conjuram um meteoro de n\xE9voa.", 0, { po\u00E7\u00E3o: "n\xE9voa" }),
  m("tgelo", "Elixir Polar", "Elixires conjuram um meteoro de gelo.", 0, { po\u00E7\u00E3o: "gelo" }),
  m("obrasa", "Luas de Ferrugem", "Duas luas de brasa passam a acompanhar voc\xEA.", 0, { \u00F3rbita: "brasa" }),
  m("oraio", "Luas de \xC2mbar", "Duas luas de fa\xEDsca passam a acompanhar voc\xEA.", 0, { \u00F3rbita: "fa\xEDsca" }),
  m("oveneno", "Luas de Jacarand\xE1", "Duas luas de n\xE9voa passam a acompanhar voc\xEA.", 0, { \u00F3rbita: "n\xE9voa" }),
  m("ogelo", "Luas de Geada", "Duas luas de gelo passam a acompanhar voc\xEA.", 0, { \u00F3rbita: "gelo" }),
  m("ocura", "Luas de S\xE1lvia", "Duas luas curam ao atingir criaturas.", 0, { \u00F3rbita: "cura" }),
  a("lacerto", "L\xE2mina de Fenda", "Contatos podem invocar l\xE2minas.", 0, { l\u00E2minaAcerto: 0.25 }),
  a("lpo\xE7\xE3o", "Elixir de Estilha\xE7os", "Elixires liberam l\xE2minas adicionais.", 0, { po\u00E7\u00E3oL\u00E2mina: 1 }),
  a("labate", "L\xE2mina da Colheita", "Abates podem convocar uma l\xE2mina.", 0, { l\u00E2minaAbate: 0.42 }),
  a("lferido", "Resposta da L\xE2mina", "Ao sofrer dano, invoque l\xE2minas de prote\xE7\xE3o.", 0, { l\u00E2minaResposta: 1 })
];
var CARTA_LIMIAR = Object.fromEntries(CARTAS_LIMIAR.map((c) => [c.id, c]));

// src/react-app/utils/games/limiar.ts
var LARGURA_LIMIAR = 28;
var ALTURA_LIMIAR = 18;
var perto = (a2, b) => Math.hypot(a2.x - b.x, a2.y - b.y);
var clamp2 = (x, min, max) => Math.min(max, Math.max(min, x));
var soma = (p, k) => p.a[k] ?? 0;
var viva = (j) => j.hp > 0;
function jogador(i, bot) {
  return {
    id: i,
    bot,
    x: 14 + Math.cos(i * Math.PI / 4) * 2.3,
    y: 12 + Math.sin(i * Math.PI / 4) * 1.6,
    hp: 100,
    teto: 100,
    cargasEsquiva: 2,
    cartas: [],
    a: {},
    infus\u00F5es: [],
    aumentos: [],
    familiares: [],
    \u00F3rbitas: [],
    elixires: [],
    n\u00EDvel: 1,
    xp: 0,
    pontos: 0,
    abates: 0,
    aAntes: false,
    bAntes: false,
    \u00EDndice: 0,
    fila: 0,
    ritmo: 0,
    passoParado: 0,
    est\u00E1Andando: false,
    cdPulso: 0,
    invulner\u00E1vel: 0,
    escudo: 0,
    revives: 0,
    quedouEm: 0,
    resgate: 0,
    b\u00F4nusAbate: 0,
    b\u00F4nusAt\u00E9: 0,
    golpeAt\u00E9: 0,
    frenesi: 0,
    sinal: 0,
    dashAte: 0,
    dashX: 0,
    dashY: 0,
    dashCd: 0
  };
}
function criarLimiar(op) {
  const n = clamp2(op.bots.length, 1, 8), modo = op.modo === "arena" && n === 1 ? "expedicao" : op.modo;
  const cercoInfinito = modo === "surto" && op.evento?.cercoInfinito;
  const e = {
    ...op.fluxoV2 || modo === "objetivos" ? { fluxoV2: true } : {},
    ...cercoInfinito ? { cercoInfinito: true } : {},
    ...cercoInfinito && op.evento?.sentinela ? { sentinela: true } : {},
    ...op.evento?.nome ? { tituloEvento: op.evento.nome } : {},
    ...op.terrenoProcedural ? { sementeTerreno: op.semente >>> 0, ...op.campoNovo ? { campoWilddraw: true } : {} } : {},
    passo: 0,
    fase: "preparo",
    modo,
    bioma: op.bioma,
    andar: modo === "expedicao" ? Math.max(0, (op.capituloInicial ?? 1) - 1) : 0,
    limite: modo === "objetivos" ? OBJETIVOS_LIMIAR.length : modo === "expedicao" || cercoInfinito ? 0 : op.evento?.limite ?? (modo === "selo" ? 10 : modo === "surto" ? 8 : 3),
    fimEm: 0,
    rel\u00F3gio: 0,
    chefes: 0,
    jogadores: Array.from({ length: n }, (_, i) => jogador(i, op.bots[i] ?? null)),
    monstros: [],
    pulsos: [],
    itens: [],
    barreiras: [],
    ofertas: {},
    eventos: [],
    stageTimer: 0,
    timeLimit: 0,
    sequ\u00EAncia: 0,
    rng: rng(op.semente),
    resultado: null,
    vit\u00F3ria: false,
    favor: 0,
    golpesNoAndar: 0
  };
  iniciarAndar(e, true);
  return e;
}
var pr\u00F3ximoN\u00EDvel = (j) => 4 + Math.min(10, j.n\u00EDvel * 2);
function pot\u00EAnciaLimiar(p, passo, daArma, alvo = "comum", dist = 0) {
  const for\u00E7a = 1 + soma(p, "for\xE7a") + (p.hp < p.teto * 0.5 ? soma(p, "ferido") : 0) + (p.golpeAt\u00E9 > passo ? soma(p, "breve") * 0.1 : 0) + (p.b\u00F4nusAt\u00E9 > passo ? p.b\u00F4nusAbate : 0) + Math.min(0.42, p.passoParado / 320 * soma(p, "firme"));
  const arma = daArma ? Math.max(0.24, 1 + soma(p, "arma")) : 1;
  const situa\u00E7\u00E3o = 1 + (alvo === "colosso" ? soma(p, "chefe") : 0) + soma(p, "longe") * clamp2(dist / 13, 0, 1) + (dist < 4 ? soma(p, "perto") : 0);
  return Math.max(1, 12 * for\u00E7a * arma * situa\u00E7\u00E3o);
}
function cad\u00EAnciaLimiar(p, step) {
  const n\u00EDvel = Math.floor((soma(p, "cad\xEAncia") + (p.frenesi > step ? 0.42 : 0) + Math.min(0.9, p.passoParado / 220 * soma(p, "firme"))) / 0.12);
  return Math.max(8, Math.round(32 / Math.max(0.38, 1 + n\u00EDvel * 0.12)));
}
function nota(e, p, texto, dono) {
  e.eventos.push({ tipo: "nota", x: p.x, y: p.y, texto, dono });
}
function curar(e, j, n) {
  if (!viva(j) || n <= 0) return;
  const delta = Math.min(j.teto - j.hp, n);
  j.hp += delta;
  if (delta >= 1) e.eventos.push({ tipo: "cura", x: j.x, y: j.y, dono: j.id });
}
function sorteio(e, p, fonte) {
  const m\u00EDnimo = fonte === "vigia" ? 1 : 0;
  const max = fonte === "orvalho" ? 1 : 3;
  const poss\u00EDveis = CARTAS_LIMIAR.filter((c) => c.raro >= m\u00EDnimo && c.raro <= max && (!p.cartas.includes(c.id) || [0, 1].includes(c.raro) && p.cartas.filter((k) => k === c.id).length < 2));
  const pool = poss\u00EDveis.length < 3 ? CARTAS_LIMIAR.filter((c) => c.raro <= max) : poss\u00EDveis;
  const resultado = [];
  for (let i = 0; i < 3; i++) {
    const tabela = pool.filter((c) => !resultado.includes(c.id));
    const pesos = tabela.map((c) => Math.max(0.02, [9, 4, 1.6, 0.6][c.raro] * (1 + (c.raro > 0 ? soma(p, "sorte") * c.raro : 0)) * (fonte === "\xF4nus" || fonte === "vigia" || fonte === "roleta" ? 1 + c.raro * 0.7 : 1)));
    let n = e.rng() * pesos.reduce((s, x) => s + x, 0);
    let k = 0;
    while (k < pesos.length - 1 && n >= pesos[k]) n -= pesos[k++];
    resultado.push(tabela[k].id);
  }
  return resultado;
}
function oferecer(e, j, f) {
  if (!viva(j) || e.ofertas[j.id]) return;
  e.ofertas[j.id] = { id: e.sequ\u00EAncia++, fonte: f, cartas: sorteio(e, j, f) };
  j.\u00EDndice = 0;
}
function aplicarCartaLimiar(e, j, id) {
  const c = CARTA_LIMIAR[id];
  if (!c) return false;
  const f = e.ofertas[j.id]?.fonte;
  if (f === "\xF4nus") {
    const taxa = [6, 10, 16, 23][c.raro];
    j.teto = Math.max(32, j.teto - taxa);
    j.hp = Math.max(1, Math.min(j.teto, j.hp - taxa));
  }
  const a2 = c.efeito.a ?? {};
  for (const [k, v] of Object.entries(a2)) {
    const chave = k;
    j.a[chave] = soma(j, chave) + v;
  }
  if (a2.vida) {
    const qt = Math.round(100 * a2.vida);
    j.teto += qt;
    j.hp += qt;
  }
  if (a2.cura) curar(e, j, Math.round(j.teto * a2.cura));
  if (a2.segunda) j.revives = Math.min(2, j.revives + 1);
  if (a2.guarda) j.escudo = Math.min(3, j.escudo + 1);
  if (c.efeito.infunde && !j.infus\u00F5es.includes(c.efeito.infunde)) j.infus\u00F5es.push(c.efeito.infunde);
  if (c.efeito.aprimora) {
    if (!j.aumentos.includes(c.efeito.aprimora)) j.aumentos.push(c.efeito.aprimora);
    if (!j.infus\u00F5es.includes(c.efeito.aprimora)) j.infus\u00F5es.push(c.efeito.aprimora);
  }
  if (c.efeito.familiar && j.familiares.length < 7) j.familiares.push(c.efeito.familiar);
  if (c.efeito.\u00F3rbita && j.\u00F3rbitas.length < 12) j.\u00F3rbitas.push(c.efeito.\u00F3rbita, c.efeito.\u00F3rbita);
  if (c.efeito.po\u00E7\u00E3o && !j.elixires.includes(c.efeito.po\u00E7\u00E3o)) j.elixires.push(c.efeito.po\u00E7\u00E3o);
  if (a2.lua) for (let i = 0; i < a2.lua && j.\u00F3rbitas.length < 12; i++) j.\u00F3rbitas.push("prisma");
  if (a2.familiarRei && j.familiares.length < 7) j.familiares.push("prisma");
  j.cartas.push(c.id);
  delete e.ofertas[j.id];
  if (j.n\u00EDvel < 100 && j.fila > 0) {
    j.fila--;
    oferecer(e, j, "n\xEDvel");
  }
  return true;
}
function prepararOfertas(e, f, por = 480) {
  e.fase = "ofertas";
  e.fimEm = e.fluxoV2 ? 0 : e.passo + por;
  e.ofertas = {};
  for (const j of e.jogadores) {
    oferecer(e, j, f);
    if (f === "arena" && !e.fluxoV2 && viva(j)) for (let i = 0; i < 3; i++) aplicarCartaLimiar(e, j, sorteio(e, j, f)[0]);
  }
}
function iniciarAndar(e, primeiro = false) {
  const terminouGuardi\u00E3o = !primeiro && e.andar > 0 && ser\u00E1Chefe(e);
  const limpo = e.golpesNoAndar === 0;
  e.golpesNoAndar = 0;
  e.andar++;
  const trocaCenario = !e.fluxoV2 || primeiro || e.modo === "expedicao" || e.modo === "objetivos";
  if (e.fluxoV2 && trocaCenario) e.andarCenario = e.andar;
  if (!primeiro && (e.modo === "expedicao" || e.modo === "objetivos") && e.sementeTerreno !== void 0)
    e.bioma = proximoBiomaWilddraw(e.sementeTerreno, e.andar, e.bioma, !e.campoWilddraw);
  e.pulsos = [];
  e.itens = [];
  e.monstros = [];
  e.ofertas = {};
  e.favor = 0;
  e.rel\u00F3gio = e.modo === "objetivos" ? objetivoLimiar(e.andar).id === "resistir" ? TEMPO_OBJETIVO_LIMIAR : 0 : e.cercoInfinito ? 0 : e.modo === "surto" ? 26 * 60 : e.modo === "selo" ? 19 * 60 : e.modo === "arena" ? 35 * 60 : 0;
  e.timeLimit = e.rel\u00F3gio;
  e.stageTimer = 0;
  if (trocaCenario) e.barreiras = e.andar % 3 === 1 ? [{ x: 9, y: 6, r: 1.18, tipo: "pedra" }, { x: 19, y: 11, r: 1.18, tipo: "pedra" }] : e.andar % 3 === 2 ? [{ x: 19, y: 6, r: 1.34, tipo: "lago" }, { x: 9, y: 11, r: 1.34, tipo: "lago" }] : [{ x: 10, y: 7, r: 0.92, tipo: "pedra" }, { x: 18, y: 7, r: 0.92, tipo: "pedra" }, { x: 14, y: 12, r: 1.18, tipo: "lago" }];
  for (const j of e.jogadores) {
    if (trocaCenario) {
      j.x = 14 + Math.cos(j.id * Math.PI / 4) * 3;
      j.y = 12 + Math.sin(j.id * Math.PI / 4) * 1.8;
    }
    if (j.hp <= 0) j.hp = Math.round(j.teto * 0.46);
    j.escudo = Math.min(3, soma(j, "guarda"));
    j.invulner\u00E1vel = e.passo + 75;
    j.b\u00F4nusAbate = 0;
    j.resgate = 0;
    j.quedouEm = 0;
    j.passoParado = 0;
    j.fila = 0;
    j.est\u00E1Andando = false;
    if (ser\u00E1Chefe(e) && soma(j, "curaChefe")) curar(e, j, j.teto);
  }
  if (e.modo === "expedicao" && e.limite === 0 && e.andar > 1) {
    e.barreiras = e.barreiras.map((b) => ({ ...b, x: b.x + (e.rng() - 0.5) * 3, y: clamp2(b.y + (e.rng() - 0.5) * 1.4, 4, 11) }));
  }
  if (trocaCenario && e.bioma === "geada") e.barreiras.push({ x: 14, y: 5.5, r: 1, tipo: "lago" });
  if (trocaCenario && e.bioma === "eclipse") e.barreiras.push({ x: 5.4, y: 7.2, r: 1, tipo: "pedra" }, { x: 22.6, y: 7.2, r: 1, tipo: "pedra" });
  const mapa = mapaDaPartidaWilddraw(e);
  if (mapa && trocaCenario) {
    for (const j of e.jogadores) {
      const a2 = j.id * Math.PI * 2 / (e.sentinela ? e.jogadores.length : 8);
      const raio = e.sentinela && e.jogadores.length === 1 ? 0 : 1.1;
      const x = mapa.centro.x + Math.cos(a2) * raio, y = mapa.centro.y + Math.sin(a2) * raio;
      j.x = mapa.anda(x, y, 0.34) ? x : mapa.centro.x;
      j.y = mapa.anda(x, y, 0.34) ? y : mapa.centro.y;
    }
    e.barreiras = e.barreiras.filter((b) => b.tipo === "lago" && mapa.anda(b.x, b.y, b.r + 0.25) && e.jogadores.every((j) => perto(j, b) > b.r + 1));
  }
  if (trocaCenario && e.sentinela && !mapa) {
    for (const j of e.jogadores) {
      j.x = LARGURA_LIMIAR / 2;
      j.y = ALTURA_LIMIAR / 2;
    }
  }
  if (e.modo === "arena") {
    prepararOfertas(e, "arena", 55);
    return;
  }
  const f = primeiro || e.andar === 1 ? "abertura" : terminouGuardi\u00E3o && (limpo || e.jogadores.some((j) => soma(j, "chamaGuia"))) ? "\xF4nus" : e.andar % 4 === 1 ? "vigia" : e.andar % 4 === 0 ? "orvalho" : "roleta";
  prepararOfertas(e, f, primeiro || e.andar === 1 ? 690 : 470);
}
var ser\u00E1Chefe = (e) => e.modo === "expedicao" || e.cercoInfinito ? e.andar % 5 === 0 : e.andar === e.limite;
var raioM = (m2) => m2.tipo === "colosso" ? 0.83 : m2.tipo === "vigia" ? 0.48 : 0.31;
function nascer(e, tipo) {
  if (e.monstros.length >= 38) return;
  const k = e.rng() * Math.PI * 2;
  let x = clamp2(14 + Math.cos(k) * 12, 0.8, 27.2), y = clamp2(8.6 + Math.sin(k) * 7.8, 0.8, 17.2);
  const mapa = mapaDaPartidaWilddraw(e);
  if (mapa) {
    x = mapa.centro.x;
    y = mapa.centro.y;
    let nota2 = -Infinity;
    for (let i = 0; i < (e.sentinela ? 29 : 19); i++) {
      const p = mapa.pontos[Math.floor(e.rng() * mapa.pontos.length)];
      if (!p || !mapa.anda(p.x, p.y, 0.55)) continue;
      const d = Math.min(...e.jogadores.filter(viva).map((j) => perto(j, p)));
      const atual = Math.min(d, e.sentinela ? 10 : 7) + e.rng() * 0.48;
      if (atual > nota2) {
        nota2 = atual;
        x = p.x;
        y = p.y;
      }
    }
  }
  const n = e.jogadores.length, escala = 1 + (0.15 * n - 0.15) + 0.12 * e.andar;
  const vida = e.sentinela ? inimigoSentinela(tipo, e.andar, n).vida : Math.round((tipo === "colosso" ? 150 : tipo === "vigia" ? 61 : tipo === "vesper" ? 26 : 34) * escala);
  e.monstros.push({ x, y, tipo, id: e.sequ\u00EAncia++, vida, max: vida, fase: 0, frio: 0, marca: 0, proximo: e.passo + 30 + (24 * e.rng() | 0), dot: { x: 0, y: 0 }, \u00FAltimoFrio: -999 });
}
function entrar(e) {
  e.fase = "batalha";
  e.stageTimer = 0;
  if (ser\u00E1Chefe(e)) nascer(e, "colosso");
  const n = e.sentinela ? Math.min(34, 4 + e.jogadores.length * 2 + Math.floor(e.andar * 1.1)) : Math.min(28, 2 + e.jogadores.length * 2 + e.andar);
  for (let i = 0; i < n; i++) nascer(e, i % 5 === 0 ? "vigia" : i % 3 === 0 ? "vesper" : "muda");
  for (const j of e.jogadores) if (soma(j, "l\xE2minaInicial")) campo(e, j, 2.25, 0.73, []);
}
function mover(e, p, dx, dy, r = 0.31) {
  const x = clamp2(p.x + dx, r, LARGURA_LIMIAR - r), y = clamp2(p.y + dy, r, ALTURA_LIMIAR - r);
  const mapa = mapaDaPartidaWilddraw(e);
  const toca = (a2, b) => mapa && !mapa.anda(a2, b, Math.min(r, 0.26)) || e.barreiras.some((o) => o.tipo === "pedra" && perto(o, { x: a2, y: b }) < o.r + r);
  if (!toca(x, p.y)) p.x = x;
  if (!toca(p.x, y)) p.y = y;
}
function campo(e, j, r, f, el, p = j) {
  for (const m2 of e.monstros) if (m2.vida > 0 && perto(m2, p) <= r) atingir(e, j, m2, pot\u00EAnciaLimiar(j, e.passo, false) * f, el, false);
  e.eventos.push({ tipo: "impacto", x: p.x, y: p.y, el: el[0], r });
}
function ferir(e, j, valor, dono) {
  if (!viva(j) || j.invulner\u00E1vel > e.passo || e.rng() < Math.min(0.4, soma(j, "esquiva"))) return;
  if (j.escudo > 0) {
    j.escudo--;
    j.invulner\u00E1vel = e.passo + 22;
    nota(e, j, "Escudo", j.id);
    return;
  }
  e.golpesNoAndar++;
  j.hp = Math.max(0, j.hp - valor);
  j.golpeAt\u00E9 = e.passo + 250;
  j.invulner\u00E1vel = e.passo + Math.min(130, 37 + soma(j, "breve") * 39);
  if (viva(j) && soma(j, "l\xE2minaResposta")) campo(e, j, 2.7, 1.7, []);
  if (j.hp === 0 && j.revives > 0) {
    j.revives--;
    j.hp = j.teto;
    j.invulner\u00E1vel = e.passo + 150;
    nota(e, j, "De volta ao Limiar", j.id);
  } else if (j.hp === 0) {
    j.quedouEm = e.passo;
    j.resgate = 0;
    e.eventos.push({ tipo: "queda", x: j.x, y: j.y, dono: j.id });
    if (dono) {
      dono.pontos += 175;
      dono.abates++;
    }
  }
}
function atingir(e, j, m2, quantia, els, crit) {
  if (m2.vida <= 0) return;
  const n = quantia * (m2.marca > e.passo ? 1.23 : 1) * (crit ? 1.65 : 1);
  m2.vida -= n;
  if (e.eventos.length < 18) nota(e, m2, String(Math.max(1, Math.round(n))), j.id);
  for (const el of els) {
    const forte = j.aumentos.includes(el);
    if (el === "gelo" && e.passo - m2.\u00FAltimoFrio >= 150) {
      m2.\u00FAltimoFrio = e.passo;
      m2.frio = e.passo + (m2.tipo === "colosso" ? 25 : forte ? 108 : 64);
      m2.vida -= n * (forte ? 0.31 : 0.14);
    }
    if (el === "brasa" || el === "n\xE9voa") {
      m2.dot.x = Math.max(m2.dot.x, n * (forte ? 0.48 : 0.25));
      m2.dot.y = Math.max(m2.dot.y, e.passo + (el === "brasa" ? 170 : 280));
    }
    if (el === "fa\xEDsca") for (const o of e.monstros.filter((o2) => o2 !== m2 && o2.vida > 0 && perto(o2, m2) < (forte ? 4.4 : 2.7)).slice(0, forte ? 6 : 2)) {
      atingir(e, j, o, n * (forte ? 0.31 : 0.18), [], false);
    }
  }
  m2.fase = j.id;
  if (m2.vida > 0) return;
  j.abates++;
  j.pontos += m2.tipo === "colosso" ? 410 : 40;
  e.favor += m2.tipo === "colosso" ? 6 : 1;
  for (const a2 of e.jogadores) if (viva(a2)) {
    a2.xp += m2.tipo === "colosso" ? 5 : 1;
    if (a2.xp >= pr\u00F3ximoN\u00EDvel(a2)) {
      a2.xp -= pr\u00F3ximoN\u00EDvel(a2);
      a2.n\u00EDvel++;
      if (e.modo !== "arena") {
        if (e.ofertas[a2.id]) a2.fila = Math.min(3, a2.fila + 1);
        else oferecer(e, a2, "n\xEDvel");
      }
    }
  }
  if (m2.tipo === "colosso") e.chefes++;
  if (j.b\u00F4nusAt\u00E9 < e.passo) j.b\u00F4nusAbate = 0;
  j.b\u00F4nusAbate = Math.min(0.49, j.b\u00F4nusAbate + soma(j, "abateDano"));
  j.b\u00F4nusAt\u00E9 = e.passo + 190;
  if (soma(j, "abateCura") > e.rng()) curar(e, j, j.teto * 0.065);
  if (e.itens.length < 13 && e.rng() < 0.15 + soma(j, "pot\xEAnciaPo\xE7\xE3o") * 0.1) {
    e.itens.push({ id: e.sequ\u00EAncia++, x: m2.x, y: m2.y, tipo: e.rng() < 0.52 ? "cora\xE7\xE3o" : "elixir", at\u00E9: e.passo + 780 });
  }
  e.eventos.push({ tipo: "abate", x: m2.x, y: m2.y, dono: j.id, el: els[0], r: raioM(m2) });
  if (els.length && soma(j, "l\xE2minaAbate") > e.rng()) e.eventos.push({ tipo: "impacto", x: m2.x, y: m2.y, el: els[0], r: 1.05 });
}
function pulso(e, p, dono, ang, dano, \u00ED = false, opt = {}) {
  if (e.pulsos.length >= 315) return;
  const v = \u00ED ? 0.115 : 0.33;
  e.pulsos.push({ id: e.sequ\u00EAncia++, x: p.x, y: p.y, sx: p.x, sy: p.y, vx: Math.cos(ang) * v, vy: Math.sin(ang) * v, dono, dano, t: \u00ED ? 150 : 95, inimigo: \u00ED, fura: 0, paredes: 0, saltos: 0, dividir: false, quer: false, acertou: [], elementos: [], r: \u00ED ? 0.14 : 0.105, ...opt });
}
function ataque(e, j, alvo) {
  const dx = alvo.x - j.x, dy = alvo.y - j.y, d = Math.hypot(dx, dy);
  const alcance = 9.5 + soma(j, "alcance");
  if (d > alcance) return;
  const op\u00E7\u00F5es = [0];
  const n = Math.min(3, soma(j, "frente"));
  for (let k = 1; k <= n; k++) op\u00E7\u00F5es.push(-k * 0.12, k * 0.12);
  if (soma(j, "diagonal")) op\u00E7\u00F5es.push(-0.54, 0.54);
  if (soma(j, "costas")) op\u00E7\u00F5es.push(Math.PI);
  if (soma(j, "rajada")) op\u00E7\u00F5es.push(0.078, -0.078);
  const \u00E2ngulo = Math.atan2(dy, dx);
  j.miraX = Math.cos(\u00E2ngulo);
  j.miraY = Math.sin(\u00E2ngulo);
  const base = pot\u00EAnciaLimiar(j, e.passo, true, "tipo" in alvo && alvo.tipo === "colosso" ? "colosso" : "comum", d);
  const carregou = soma(j, "carregar") || soma(j, "feixe") || soma(j, "anel");
  if (soma(j, "anel")) campo(e, j, 2.7 + soma(j, "feixe") * 0.36, 0.42, j.infus\u00F5es);
  for (const o of op\u00E7\u00F5es) pulso(e, j, j.id, \u00E2ngulo + o, base * (carregou ? 1.45 : 1), false, {
    fura: Math.min(9, soma(j, "perfurar") + soma(j, "feixe")),
    paredes: Math.min(50, soma(j, "parede")),
    saltos: Math.min(5, soma(j, "ricochete")),
    dividir: !!soma(j, "dividir"),
    quer: !!soma(j, "guiada"),
    elementos: [...j.infus\u00F5es],
    r: carregou ? 0.19 : 0.11
  });
  if (soma(j, "meteoroAcerto") > e.rng()) campo(e, j, soma(j, "meteoroDuplo") ? 2.2 : 1.72, 0.69, [ELEMENTOS[e.rng() * 4 | 0]], alvo);
  if (soma(j, "l\xE2minaAcerto") > e.rng()) campo(e, j, 1.85, 0.42, soma(j, "l\xE2minaElemento") ? j.infus\u00F5es : [], alvo);
  j.cdPulso = e.passo + cad\u00EAnciaLimiar(j, e.passo) + (carregou ? 9 : 0) + (j.est\u00E1Andando && !soma(j, "aut\xF4nomo") ? 6 : 0);
  j.sinal = e.passo;
  e.eventos.push({ tipo: "pulso", x: j.x, y: j.y, dono: j.id });
}
function simularPulsos(e) {
  for (const b of e.pulsos) {
    if (b.t <= 0) continue;
    if (b.quer && !b.inimigo) {
      const pr\u00F3ximo = e.monstros.filter((m3) => m3.vida > 0 && !b.acertou.includes(m3.id)).sort((x, y) => perto(x, b) - perto(y, b))[0];
      if (pr\u00F3ximo) {
        const d = Math.max(0.01, perto(pr\u00F3ximo, b));
        b.vx = b.vx * 0.91 + (pr\u00F3ximo.x - b.x) / d * 0.028;
        b.vy = b.vy * 0.91 + (pr\u00F3ximo.y - b.y) / d * 0.028;
      }
    }
    b.x += b.vx;
    b.y += b.vy;
    b.t--;
    const fx = b.x < 0 || b.x > LARGURA_LIMIAR, fy = b.y < 0 || b.y > ALTURA_LIMIAR;
    if (fx || fy) {
      if (b.paredes > 0 && b.paredes < 50) {
        b.paredes--;
        if (fx) b.vx *= -1;
        if (fy) b.vy *= -1;
        b.x = clamp2(b.x, 0.07, LARGURA_LIMIAR - 0.07);
        b.y = clamp2(b.y, 0.07, ALTURA_LIMIAR - 0.07);
      } else {
        b.t = 0;
        continue;
      }
    }
    if (b.paredes < 50 && e.barreiras.some((o) => o.tipo === "pedra" && perto(o, b) < o.r - 0.08)) {
      b.t = 0;
      continue;
    }
    if (b.inimigo) {
      const h = e.jogadores.find((o) => viva(o) && perto(o, b) < b.r + 0.28);
      if (h) {
        ferir(e, h, b.dano);
        b.t = 0;
      }
    }
    if (b.inimigo) continue;
    const m2 = e.monstros.find((x) => x.vida > 0 && !b.acertou.includes(x.id) && perto(x, b) < raioM(x) + b.r);
    if (!m2) continue;
    b.acertou.push(m2.id);
    const j = e.jogadores[b.dono];
    if (j) {
      const antes = m2.vida;
      atingir(e, j, m2, b.dano, b.elementos, e.rng() < 0.05 + soma(j, "cr\xEDtico") + (j.frenesi > e.passo ? 0.18 : 0));
      if (antes > 0 && m2.vida <= 0) {
        if (soma(j, "meteoroAbate") > e.rng()) campo(e, j, 1.85, 0.8, [ELEMENTOS[e.rng() * 4 | 0]], m2);
        if (soma(j, "l\xE2minaAbate") > e.rng()) campo(e, j, 1.35, 0.55, soma(j, "l\xE2minaElemento") ? j.infus\u00F5es : [], m2);
      }
    }
    e.eventos.push({ tipo: "impacto", x: m2.x, y: m2.y, el: b.elementos[0], r: 0.4 });
    if (b.dividir) {
      b.dividir = false;
      const a2 = Math.atan2(b.vy, b.vx);
      for (const q of [-0.52, 0.52]) pulso(e, b, b.dono, a2 + q, b.dano * 0.33, false, { acertou: [...b.acertou], elementos: [...b.elementos], t: 21 });
    }
    const s = b.saltos > 0 ? e.monstros.find((q) => q.vida > 0 && !b.acertou.includes(q.id) && perto(q, m2) < 4) : void 0;
    if (s) {
      b.saltos--;
      const d = Math.max(0.01, perto(s, b));
      b.vx = (s.x - b.x) / d * 0.34;
      b.vy = (s.y - b.y) / d * 0.34;
      b.dano *= 0.7;
    } else if (b.fura > 0) b.fura--;
    else b.t = 0;
  }
  e.pulsos = e.pulsos.filter((b) => b.t > 0);
}
function consome(e, j, item) {
  if (item === "cora\xE7\xE3o") {
    curar(e, j, j.teto * (0.22 + soma(j, "cora\xE7\xE3oCura")));
    if (soma(j, "cora\xE7\xE3oVida")) {
      const n = Math.round(100 * soma(j, "cora\xE7\xE3oVida"));
      j.teto = Math.min(850, j.teto + n);
      curar(e, j, n);
    }
    if (soma(j, "cora\xE7\xE3oDano")) j.a.for\u00E7a = Math.min(3, soma(j, "for\xE7a") + soma(j, "cora\xE7\xE3oDano"));
    return;
  }
  curar(e, j, j.teto * 0.08);
  if (soma(j, "po\xE7\xE3oEscudo")) j.invulner\u00E1vel = e.passo + 120;
  if (soma(j, "po\xE7\xE3oFrenesi")) j.frenesi = e.passo + 360;
  if (soma(j, "po\xE7\xE3oLimpa")) {
    e.pulsos = e.pulsos.filter((p) => !p.inimigo);
    campo(e, j, 4, 1.2, []);
  }
  if (soma(j, "po\xE7\xE3oL\xE2mina")) campo(e, j, 3.2, 1.25, soma(j, "l\xE2minaElemento") ? j.infus\u00F5es : []);
  for (const el of j.elixires) campo(e, j, 2.45, 1.15, [el]);
}
function passoLimiar(e, entradas) {
  e.eventos = [];
  if (e.fase === "fim") return;
  if (e.fluxoV2 && (e.fase === "ofertas" || Object.keys(e.ofertas).length)) {
    for (const j of e.jogadores) {
      const o = e.ofertas[j.id], n = entradas[j.id], a2 = !!n?.a, b = !!n?.b;
      if (o && viva(j)) {
        if (b && !j.bAntes) j.\u00EDndice = (j.\u00EDndice + 1) % o.cartas.length;
        if (a2 && !j.aAntes || j.bot) aplicarCartaLimiar(e, j, o.cartas[j.bot ? e.rng() * o.cartas.length | 0 : j.\u00EDndice]);
      } else if (o) {
        delete e.ofertas[j.id];
      }
      j.aAntes = a2;
      j.bAntes = b;
    }
    if (e.fase === "ofertas" && !Object.keys(e.ofertas).length) entrar(e);
    return;
  }
  e.passo++;
  if (e.fase === "ofertas") {
    for (const j of e.jogadores) {
      const o = e.ofertas[j.id];
      if (!o) continue;
      const n = entradas[j.id];
      const a2 = !!n?.a, b = !!n?.b;
      if (b && !j.bAntes) j.\u00EDndice = (j.\u00EDndice + 1) % 3;
      if (a2 && !j.aAntes || j.bot && e.passo >= e.fimEm - 410 || e.passo >= e.fimEm) aplicarCartaLimiar(e, j, o.cartas[j.bot ? e.rng() * 3 | 0 : j.\u00EDndice]);
      j.aAntes = a2;
      j.bAntes = b;
    }
    if (!Object.keys(e.ofertas).length && e.modo !== "arena" || e.passo >= e.fimEm) entrar(e);
    return;
  }
  if (e.fase !== "batalha") return;
  e.stageTimer++;
  if (e.rel\u00F3gio > 0) e.rel\u00F3gio--;
  for (const j of e.jogadores) {
    if (!viva(j)) {
      if (e.modo !== "arena" && e.jogadores.some((k) => viva(k) && perto(k, j) < 1.16)) {
        j.resgate++;
        if (j.resgate >= 110) {
          j.hp = Math.round(j.teto * 0.36);
          j.invulner\u00E1vel = e.passo + 135;
          nota(e, j, "De p\xE9!", j.id);
        }
      } else j.resgate = Math.max(0, j.resgate - 2);
      continue;
    }
    const t = entradas[j.id], a2 = !!t?.a, b = !!t?.b;
    const pr\u00F3ximo = e.monstros.reduce((melhor, m2) => m2.vida > 0 && (!melhor || perto(j, m2) < perto(j, melhor)) ? m2 : melhor, void 0);
    if (e.ofertas[j.id]) {
      const o = e.ofertas[j.id];
      if (b && !j.bAntes) j.\u00EDndice = (j.\u00EDndice + 1) % 3;
      if (a2 && !j.aAntes || j.bot) aplicarCartaLimiar(e, j, o.cartas[j.bot ? e.rng() * 3 | 0 : j.\u00EDndice]);
    }
    const d = t?.direcao ? DIRECOES[t.direcao] : [0, 0];
    let dx = clamp2(t?.eixoX ?? d[0], -1, 1), dy = clamp2(t?.eixoY ?? d[1], -1, 1);
    if (j.bot && pr\u00F3ximo) {
      const dist = perto(j, pr\u00F3ximo);
      const aliado = e.modo === "arena" ? void 0 : e.jogadores.find((o) => !viva(o) && perto(j, o) < 4.5);
      const destino = aliado ?? pr\u00F3ximo;
      const alvo = mapaDaPartidaWilddraw(e)?.rumo(j, destino) ?? destino;
      const d0 = Math.max(0.01, perto(j, alvo));
      const avan\u00E7a = aliado ? d0 > 1 ? 0.82 : 0 : dist < 2.65 ? -0.87 : dist > 5.6 ? 0.78 : 0;
      const desvio = aliado ? 0 : Math.sin((e.passo + j.id * 31) / 25) * 0.43;
      dx = (alvo.x - j.x) * avan\u00E7a / d0 - (alvo.y - j.y) * desvio / d0;
      dy = (alvo.y - j.y) * avan\u00E7a / d0 + (alvo.x - j.x) * desvio / d0;
    }
    const den = Math.max(1, Math.hypot(dx, dy));
    dx /= den;
    dy /= den;
    j.est\u00E1Andando = !e.sentinela && Math.abs(dx) + Math.abs(dy) > 0.11;
    j.cargasEsquiva ??= 2;
    if (j.cargasEsquiva < 2 && e.passo >= j.dashCd) {
      j.cargasEsquiva++;
      j.dashCd = e.passo + 150;
    }
    if (b && !j.bAntes && !e.ofertas[j.id] && j.est\u00E1Andando && j.cargasEsquiva > 0 && e.passo >= j.dashAte) {
      if (j.cargasEsquiva === 2) j.dashCd = e.passo + 150;
      j.cargasEsquiva--;
      j.dashAte = e.passo + 8;
      j.dashX = dx;
      j.dashY = dy;
      j.invulner\u00E1vel = Math.max(j.invulner\u00E1vel, e.passo + 11);
    }
    if (e.sentinela && b && !j.bAntes && !e.ofertas[j.id] && j.cargasEsquiva > 0 && e.passo >= j.invulner\u00E1vel) {
      if (j.cargasEsquiva === 2) j.dashCd = e.passo + 150;
      j.cargasEsquiva--;
      j.invulner\u00E1vel = e.passo + 22;
      nota(e, j, "Guarda", j.id);
    }
    if (!e.sentinela && j.dashAte > e.passo) {
      dx = j.dashX * 2.6;
      dy = j.dashY * 2.6;
      j.est\u00E1Andando = true;
    }
    const lento = e.barreiras.some((o) => o.tipo === "lago" && perto(o, j) < o.r) && soma(j, "passo") < 0.2 ? 0.61 : 1;
    const v = 0.089 * Math.max(0.4, lento * (1 + Math.min(1, soma(j, "passo"))));
    if (!e.sentinela) mover(e, j, dx * v, dy * v, clamp2(0.29 + soma(j, "gigante") * 0.04 - soma(j, "pequeno") * 0.11, 0.19, 0.46));
    j.passoParado = j.est\u00E1Andando ? 0 : Math.min(400, j.passoParado + 1);
    j.aAntes = a2;
    j.bAntes = b;
    if (pr\u00F3ximo && e.passo >= j.cdPulso) ataque(e, j, pr\u00F3ximo);
    if (j.est\u00E1Andando && soma(j, "trilha") && (e.passo + j.id * 3) % 19 === 0) campo(e, j, 0.95, 0.22, ["brasa"]);
    if (soma(j, "vento") && (e.passo + j.id * 9) % 142 === 0) campo(e, j, 2.5, 0.56, []);
    if (soma(j, "meteoro") && pr\u00F3ximo && (e.passo + j.id * 17) % 171 === 0) campo(e, j, soma(j, "meteoroChoque") ? 2.72 : 1.8, 1.78, [ELEMENTOS[e.rng() * 4 | 0]], pr\u00F3ximo);
    if (soma(j, "l\xE2mina") && pr\u00F3ximo && (e.passo + j.id * 9) % 95 === 0) campo(e, j, 1.2, 0.71 * (1 + soma(j, "l\xE2minaForte")) * (1 + soma(j, "l\xE2minaDobro")), soma(j, "l\xE2minaElemento") ? j.infus\u00F5es : [], pr\u00F3ximo);
    if (soma(j, "recupera") && j.hp < j.teto * 0.33 && e.passo % 98 === 0) curar(e, j, j.teto * 0.053);
    j.familiares.forEach((f, i) => {
      if (!pr\u00F3ximo || (e.passo + j.id * 27 + i * 21) % Math.max(25, 56 - Math.round(soma(j, "familiarR\xE1pido") * 30)) !== 0) return;
      const el = ELEMENTOS.includes(f) ? [f] : [];
      campo(e, j, 0.9 + (f === "prisma" ? 0.47 : 0), 0.54 * (1 + soma(j, "familiarForte")) * (f === "eco" ? 1 + 0.2 * soma(j, "familiarMulti") : 1), el, pr\u00F3ximo);
    });
    j.\u00F3rbitas.forEach((f, i) => {
      if ((e.passo + i * 2 + j.id) % 14 !== 0) return;
      const angle = e.passo * 0.047 + i * Math.PI * 2 / Math.max(1, j.\u00F3rbitas.length), p = { x: j.x + Math.cos(angle) * 1.32, y: j.y + Math.sin(angle) * 1.32 };
      const el = ELEMENTOS.includes(f) ? [f] : [];
      if (f === "cura" && e.monstros.some((m2) => m2.vida > 0 && perto(p, m2) < 0.6)) curar(e, j, j.teto * 0.018);
      campo(e, j, soma(j, "teia") ? 0.74 : 0.57, 0.43 * (1 + soma(j, "luaForte")), el, p);
    });
  }
  for (const m2 of e.monstros) if (m2.vida > 0) {
    const alvo = e.jogadores.filter(viva).sort((a2, b) => perto(a2, m2) - perto(b, m2))[0];
    if (!alvo) break;
    if (m2.dot.y > e.passo && e.passo % 24 === 0) atingir(e, e.jogadores[m2.fase] ?? alvo, m2, m2.dot.x, [], false);
    if (m2.vida <= 0 || m2.frio > e.passo) continue;
    const ficha = e.sentinela ? inimigoSentinela(m2.tipo, e.andar, e.jogadores.length) : void 0;
    const dist = Math.max(0.02, perto(alvo, m2));
    let v = ficha?.velocidade ?? (m2.tipo === "vesper" ? 0.069 : m2.tipo === "colosso" ? 0.039 : 0.044) * (1 + Math.min(0.28, e.andar * 0.022));
    if (soma(alvo, "lentid\xE3o") && dist < 3.2) v *= 0.58;
    if (soma(alvo, "aura") && dist < 2.2) {
      m2.marca = e.passo + 23;
      if (e.passo % 22 === 0) atingir(e, alvo, m2, pot\u00EAnciaLimiar(alvo, e.passo, false) * 0.37, [], false);
    }
    if (dist > (m2.tipo === "vigia" ? 4.7 : 0.34)) {
      const caminho = mapaDaPartidaWilddraw(e)?.rumo(m2, alvo, 0.26) ?? alvo;
      const heading = Math.atan2(caminho.y - m2.y, caminho.x - m2.x);
      let andou = false;
      for (const giro of [0, 0.63, -0.63, 1.32, -1.32, 2.23, -2.23]) {
        const x = m2.x, y = m2.y;
        mover(e, m2, Math.cos(heading + giro) * v, Math.sin(heading + giro) * v, raioM(m2) * 0.7);
        if (Math.hypot(m2.x - x, m2.y - y) > v * 0.25) {
          andou = true;
          break;
        }
      }
      if (!andou && e.passo % 100 === 0) m2.proximo = e.passo;
    }
    if (e.passo >= m2.proximo) {
      const f\u00FAria = m2.tipo === "colosso" && m2.vida < m2.max * 0.5;
      m2.proximo = e.passo + (ficha?.intervalo ?? (m2.tipo === "colosso" ? f\u00FAria ? 66 : 95 : m2.tipo === "vigia" ? 125 : 45));
      if (dist < raioM(m2) + 0.42) ferir(e, alvo, ficha?.dano ?? (m2.tipo === "colosso" ? 25 : 12));
      if ((m2.tipo === "vigia" || m2.tipo === "colosso") && dist < 12) {
        const \u00E2ngulo = Math.atan2(alvo.y - m2.y, alvo.x - m2.x);
        const espalha = f\u00FAria ? [-0.94, -0.67, -0.33, 0, 0.33, 0.67, 0.94] : m2.tipo === "colosso" ? [-0.67, -0.33, 0, 0.33, 0.67] : [0];
        for (const o of espalha) pulso(e, m2, -1, \u00E2ngulo + o, ficha ? Math.round(ficha.dano * 0.72) : m2.tipo === "colosso" ? 19 : 12, true);
      }
    }
  }
  simularPulsos(e);
  e.monstros = e.monstros.filter((x) => x.vida > 0);
  e.itens = e.itens.filter((item) => {
    if (item.at\u00E9 <= e.passo) return false;
    const j = e.jogadores.find((p) => viva(p) && perto(item, p) < 0.67);
    if (!j) return true;
    consome(e, j, item.tipo);
    return false;
  });
  if (e.modo === "arena") {
    if (!e.jogadores.some(viva) || e.rel\u00F3gio <= 0 || !e.monstros.length) {
      if (e.andar >= e.limite || !e.jogadores.some(viva)) {
        terminar(e, true);
        return;
      }
      iniciarAndar(e);
    }
    return;
  }
  if (!e.jogadores.some(viva)) {
    terminar(e, false);
    return;
  }
  if (e.modo === "objetivos") {
    if (objetivoLimiar(e.andar).id === "resistir" && e.rel\u00F3gio > 0 && e.stageTimer % 130 === 0 && e.monstros.length < 20)
      nascer(e, e.stageTimer % 260 === 0 ? "vigia" : "vesper");
    if (resumoObjetivoLimiar(e).concluido && !Object.keys(e.ofertas).length) {
      if (e.andar >= e.limite) terminar(e, true);
      else iniciarAndar(e);
    }
    return;
  }
  if ((e.modo === "surto" || e.modo === "selo") && e.rel\u00F3gio > 0 && e.stageTimer % 130 === 0 && e.monstros.length < 20) nascer(e, e.andar % 3 === 0 ? "vigia" : "vesper");
  const fim = e.cercoInfinito ? !e.monstros.length : e.modo === "surto" ? e.rel\u00F3gio <= 0 && (!ser\u00E1Chefe(e) || !e.monstros.some((m2) => m2.tipo === "colosso")) : e.modo === "selo" ? e.favor >= 2 + e.jogadores.length * 2 && (!ser\u00E1Chefe(e) || !e.monstros.some((m2) => m2.tipo === "colosso")) : !e.monstros.length;
  if ((fim || e.modo === "selo" && !e.monstros.length && e.rel\u00F3gio <= 0) && (!e.fluxoV2 || !Object.keys(e.ofertas).length)) {
    if (e.limite > 0 && e.andar >= e.limite) terminar(e, true);
    else iniciarAndar(e);
  }
}
function terminar(e, v) {
  e.fase = "fim";
  e.vit\u00F3ria = v;
  e.resultado = v ? e.jogadores.reduce((a2, b) => b.pontos > a2.pontos ? b : a2).id : null;
}

// src/react-app/components/games/jogos/limiar/replayEventoWilddraw.ts
var LIMITE_TICKS_EVENTO = 6e4;
function simularQuadroEvento(estado, [, x, y, botoes, carta]) {
  if (carta !== null) {
    const j = estado.jogadores[0];
    if (!j || !estado.ofertas[0]?.cartas.includes(carta)) throw new Error("Carta n\xE3o dispon\xEDvel.");
    aplicarCartaLimiar(estado, j, carta);
  }
  passoLimiar(estado, [{ direcao: null, eixoX: x / 127, eixoY: y / 127, a: !!(botoes & 1), b: !!(botoes & 2) }]);
}
var inteiro = (v, min, max) => typeof v === "number" && Number.isInteger(v) && v >= min && v <= max;
function verificarReplayEvento(regras, quadros) {
  if (!["selo", "surto"].includes(regras.modo) || !["jardim", "geada", "eclipse"].includes(regras.bioma) || !inteiro(regras.semente, 0, 4294967295) || !inteiro(regras.limite, 1, 10) || !Array.isArray(quadros) || !quadros.length || quadros.length > LIMITE_TICKS_EVENTO) throw new Error("Regras ou quadros inv\xE1lidos.");
  const e = criarLimiar({ ...regras, terrenoProcedural: true, campoNovo: true, fluxoV2: true, bots: [null], evento: { id: "ranking", nome: "Ranking", limite: regras.limite } });
  let ticks = 0;
  for (const q of quadros) {
    if (!Array.isArray(q) || q.length !== 5) throw new Error("Quadro inv\xE1lido.");
    const [n, x, y, b, c] = q;
    if (!inteiro(n, 1, LIMITE_TICKS_EVENTO - ticks) || !inteiro(x, -127, 127) || !inteiro(y, -127, 127) || !inteiro(b, 0, 3) || !(c === null || typeof c === "string" && n === 1 && c.length > 0 && c.length <= 96)) throw new Error("Quadro inv\xE1lido.");
    ticks += n;
    for (let i = 0; i < n; i++) {
      if (e.fase === "fim") throw new Error("Quadros ap\xF3s o final.");
      simularQuadroEvento(e, [n, x, y, b, c]);
    }
  }
  return { concluido: e.fase === "fim", pontuacao: e.jogadores[0].pontos };
}

// scripts/wilddraw-evento-replay.ts
try {
  const input = JSON.parse((0, import_node_fs.readFileSync)(0, "utf8"));
  process.stdout.write(JSON.stringify(verificarReplayEvento(input, input.quadros)));
} catch {
  process.exitCode = 2;
}
