/* ==================== CLIENTE REST + FALLBACK DEMO LOCAL ==================== */

import {
  COMMODITY_DEFAULTS,
  HULL_PALETTE,
  formatFullDateTime,
  formatShortDateTime,
  inferCommodityFromText,
  isKnownCommodityCode,
} from './formatters.js';

const DEMO_STORAGE_KEY = 'psc_porto_v9_demo_state_v2';
const MARGEM_SEGURA = 0.90;

let demoModeActive = false;

export function isDemoMode() {
  return demoModeActive;
}

export function setDemoMode(flag) {
  demoModeActive = Boolean(flag);
}

function nowTimeStr() {
  const d = new Date();
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}

function createInitialTurnos() {
  return [
    {
      idTurno: 'TUR-1',
      nome: 'Turno A',
      patioTerminal: 'Pátio Principal — Terminal de Exportação',
      horarioInicio: '06:00',
      horarioFim: '14:00',
      labelCompleto: 'Pátio Principal — Terminal de Exportação (Turno A · 06:00–14:00)',
    },
    {
      idTurno: 'TUR-2',
      nome: 'Turno B',
      patioTerminal: 'Pátio Principal — Terminal de Exportação',
      horarioInicio: '14:00',
      horarioFim: '22:00',
      labelCompleto: 'Pátio Principal — Terminal de Exportação (Turno B · 14:00–22:00)',
    },
    {
      idTurno: 'TUR-3',
      nome: 'Turno C',
      patioTerminal: 'Terminal de Contêineres / Noturno',
      horarioInicio: '22:00',
      horarioFim: '06:00',
      labelCompleto: 'Terminal de Contêineres / Noturno (Turno C · 22:00–06:00)',
    },
  ];
}

function formatTurnoLabel(t) {
  if (!t) return '';
  if (t.labelCompleto) return t.labelCompleto;
  const horario = t.horarioInicio && t.horarioFim ? ` · ${t.horarioInicio}–${t.horarioFim}` : '';
  const patio = t.patioTerminal ? `${t.patioTerminal} ` : '';
  return `${patio}(${t.nome}${horario})`.trim();
}

function createInitialDemoState() {
  const turnos = createInitialTurnos();
  return {
    autenticado: false,
    operador: null,
    turnos,
    nextTurnoSeq: 4,
    operadores: [
      {
        matricula: 'PSC-001',
        email: 'operador.estiva@pscporto.com.br',
        nome: 'Operador de Estiva',
        senha: 'porto2026',
        patioTurno: turnos[0].labelCompleto,
        perfil: 'ADMINISTRADOR',
        ativo: true,
      },
      {
        matricula: 'PSC-002',
        email: 'marina.estiva@pscporto.com.br',
        nome: 'Marina Silveira',
        senha: 'porto2026',
        patioTurno: turnos[1].labelCompleto,
        perfil: 'OPERADOR',
        ativo: true,
      },
    ],
    nextNavioSeq: 3,
    nextCargaSeq: 1007,
    nextApiSeq: 4,
    navios: [
      {
        idNavio: 'NAV-1',
        numeroSequencial: 1,
        nome: 'Navio Azul',
        capacidadeTransporte: 1000,
        corCascoHex: '#1E3A5F',
        corChamineHex: '#1E3A5F',
        berco: 'Berço 01',
        idVerticalPopa: true,
        cargas: [
          {
            idCarga: 'CX-1002',
            descricaoCarga: 'Minério de ferro',
            pesoCarga: 800,
            perigosa: true,
            corHex: '#1E293B',
            etiqueta: 'Minério IMO',
            codigoCommodity: 'IRON_ORE',
          },
        ],
      },
      {
        idNavio: 'NAV-2',
        numeroSequencial: 2,
        nome: 'Navio Atlântico',
        capacidadeTransporte: 1000,
        corCascoHex: '#1E4D45',
        corChamineHex: '#1E4D45',
        berco: 'Berço 02',
        idVerticalPopa: true,
        cargas: [
          {
            idCarga: 'CX-1000',
            descricaoCarga: 'Soja lote',
            pesoCarga: 20,
            perigosa: false,
            corHex: '#0F766E',
            etiqueta: 'Soja lote · Lote 01',
            codigoCommodity: 'SOYBEAN',
          },
          {
            idCarga: 'CX-1003',
            descricaoCarga: 'Soja granel',
            pesoCarga: 545.21,
            perigosa: false,
            corHex: '#1D4E89',
            etiqueta: 'Soja granel',
            codigoCommodity: 'SOYBEAN',
          },
        ],
      },
    ],
    cargasPatio: [
      {
        idCarga: 'CX-1001',
        descricaoCarga: 'Arroz beneficiado',
        pesoCarga: 40,
        perigosa: false,
        corHex: '#0F766E',
        etiqueta: 'Arroz beneficiado',
        codigoCommodity: 'RICE_BR',
      },
      {
        idCarga: 'CX-1004',
        descricaoCarga: 'Carne bovina',
        pesoCarga: 545.21,
        perigosa: false,
        corHex: '#475569',
        etiqueta: 'Carne refrigerada',
        codigoCommodity: 'BEEF_BR',
      },
      {
        idCarga: 'CX-1005',
        descricaoCarga: 'Combustível naval',
        pesoCarga: 150,
        perigosa: true,
        corHex: '#1E293B',
        etiqueta: 'Combustível IMO',
        codigoCommodity: 'MARINE_FUEL',
      },
      {
        idCarga: 'CX-1006',
        descricaoCarga: 'Café em sacas',
        pesoCarga: 85,
        perigosa: false,
        corHex: '#1D4E89',
        etiqueta: 'Café exportação',
        codigoCommodity: 'COFFEE_AR',
      },
    ],
    auditoria: {
      transportadoPortoTotal: 1365.21,
      naviosDespachadosTotal: 1,
      estornosDescargaTotal: 40,
      bloqueiosMargemTotal: 1,
      extrato: [
        { hora: '14:15', dataHora: '22/11 14:15', evento: 'DESPACHO', operacao: 'NAV-0 zarpou com carga verificada', deltaToneladas: 565.21, deltaTexto: '565,21 t' },
        { hora: '14:12', dataHora: '22/11 14:12', evento: 'EMBARQUE', operacao: 'CX-1002 (Minério) embarcada no NAV-1', deltaToneladas: 800, deltaTexto: '+800,00 t' },
        { hora: '14:09', dataHora: '22/11 14:09', evento: 'AJUSTE', operacao: 'Peso CX-1002 atualizado: 912 → 800 t', deltaToneladas: 0, deltaTexto: 'pátio' },
        { hora: '14:05', dataHora: '22/11 14:05', evento: 'BLOQUEIO', operacao: 'CX-1002 (912 t) recusada (regra 90%)', deltaToneladas: 0, deltaTexto: 'recusado' },
        { hora: '13:58', dataHora: '22/11 13:58', evento: 'TRANSBORDO', operacao: 'CX-1000 (Soja) transferida NAV-1 → NAV-2', deltaToneladas: 20, deltaTexto: '20,00 t' },
      ],
    },
    apis: [
      {
        idApi: 'API-1',
        nome: 'Yahoo Finance Commodities + AwesomeAPI (Grátis · Sob Demanda)',
        urlEndpoint: 'https://query1.finance.yahoo.com/v8/finance/chart/{symbol}?interval=1d&range=5d',
        tokenMascarado: '',
        unidadePreco: 'REAIS_POR_TONELADA',
        unidadeSimbolo: 'R$/t',
        campoJsonValor: 'chart.result[0].meta.regularMarketPrice',
        intervaloMinutos: 15,
        ativa: true,
        conectada: true,
        ultimaSincronizacao: new Date().toISOString(),
        ultimaLatenciaMs: 142,
      },
      {
        idApi: 'API-2',
        nome: 'AwesomeAPI Câmbio USD/BRL + Índice Commodities BR (Grátis)',
        urlEndpoint: 'https://economia.awesomeapi.com.br/json/last/USD-BRL',
        tokenMascarado: '',
        unidadePreco: 'REAIS_POR_TONELADA',
        unidadeSimbolo: 'R$/t',
        campoJsonValor: 'USDBRL.bid',
        intervaloMinutos: 15,
        ativa: false,
        conectada: true,
        ultimaSincronizacao: new Date().toISOString(),
        ultimaLatenciaMs: 118,
      },
      {
        idApi: 'API-3',
        nome: 'Banco Central PTAX/SGS + Tabela Porto PSC (Grátis · Gov.br)',
        urlEndpoint: 'https://api.bcb.gov.br/dados/serie/bcdata.sgs.1/dados/ultimos/1?formato=json',
        tokenMascarado: '',
        unidadePreco: 'REAIS_POR_TONELADA',
        unidadeSimbolo: 'R$/t',
        campoJsonValor: 'valor',
        intervaloMinutos: 30,
        ativa: false,
        conectada: true,
        ultimaSincronizacao: new Date().toISOString(),
        ultimaLatenciaMs: 164,
      },
    ],
  };
}

function ensureDemoDefaults(state) {
  let dirty = false;
  if (!Array.isArray(state.turnos) || state.turnos.length === 0) {
    state.turnos = createInitialTurnos();
    state.nextTurnoSeq = 4;
    dirty = true;
  }
  if (!state.nextTurnoSeq) {
    state.nextTurnoSeq = state.turnos.length + 1;
    dirty = true;
  }
  if (Array.isArray(state.operadores)) {
    for (const op of state.operadores) {
      if (typeof op.ativo !== 'boolean') {
        op.ativo = true;
        dirty = true;
      }
      if (!op.perfil) {
        op.perfil = 'OPERADOR';
        dirty = true;
      }
    }
    const hasAdmin = state.operadores.some((op) => op.ativo !== false && String(op.perfil).toUpperCase() === 'ADMINISTRADOR');
    if (!hasAdmin && state.operadores.length > 0) {
      state.operadores[0].perfil = 'ADMINISTRADOR';
      dirty = true;
    }
  }
  if (dirty) saveDemoState(state);
  return state;
}

function loadDemoState() {
  try {
    const raw = localStorage.getItem(DEMO_STORAGE_KEY);
    if (raw) return ensureDemoDefaults(JSON.parse(raw));
  } catch {
    // fallback in-memory
  }
  const initial = createInitialDemoState();
  saveDemoState(initial);
  return initial;
}

function saveDemoState(state) {
  try {
    localStorage.setItem(DEMO_STORAGE_KEY, JSON.stringify(state));
  } catch {
    // ignore storage quota errors
  }
}

function parseOptionalManualPrice(raw) {
  if (raw === undefined || raw === null || raw === '') return null;
  const num = Number(raw);
  if (!Number.isFinite(num) || num <= 0) return null;
  return +num.toFixed(2);
}

function enrichCarga(c, localizacao) {
  const inferred = inferCommodityFromText(c.descricaoCarga);
  const storedValid = isKnownCommodityCode(c.codigoCommodity) ? c.codigoCommodity : null;
  const code = inferred || storedValid;
  const semCotacaoAutomatica = !code;
  const precoManualTonelada = parseOptionalManualPrice(c.precoManualTonelada);

  let precoPorTonelada = 0;
  if (precoManualTonelada !== null) {
    precoPorTonelada = precoManualTonelada;
  } else if (code && COMMODITY_DEFAULTS[code]) {
    precoPorTonelada = COMMODITY_DEFAULTS[code].precoTon;
  }

  return {
    ...c,
    codigoCommodity: code || 'DESCONHECIDO',
    localizacao,
    semCotacaoAutomatica,
    precoManualTonelada,
    precoPorTonelada,
    precoPorQuilo: +(precoPorTonelada / 1000).toFixed(4),
    valorTotalBrl: +(Number(c.pesoCarga || 0) * precoPorTonelada).toFixed(2),
  };
}

function enrichNavio(n) {
  const cargas = (n.cargas || []).map((c) => enrichCarga(c, n.idNavio));
  const pesoAtual = cargas.reduce((sum, c) => sum + c.pesoCarga, 0);
  const limiteSeguro = +(n.capacidadeTransporte * MARGEM_SEGURA).toFixed(2);
  const capacidadeDisponivel = +Math.max(0, limiteSeguro - pesoAtual).toFixed(2);
  const percentualOcupacao = limiteSeguro > 0 ? +((pesoAtual / limiteSeguro) * 100).toFixed(2) : 0;
  const valorTotalBrl = +cargas.reduce((sum, c) => sum + c.valorTotalBrl, 0).toFixed(2);
  return {
    ...n,
    limiteSeguro,
    pesoAtual: +pesoAtual.toFixed(2),
    capacidadeDisponivel,
    percentualOcupacao,
    possuiCargaPerigosa: cargas.some((c) => c.perigosa),
    quantidadeCargas: cargas.length,
    valorTotalBrl,
    cargas,
  };
}

function buildDemoCotacoes(state) {
  const ativa = state.apis.find((a) => a.ativa) || state.apis[0];
  const all = [
    ...state.navios.flatMap((n) => n.cargas),
    ...state.cargasPatio,
  ];
  const seen = new Set();
  const list = [];
  for (const c of all) {
    const inferred = inferCommodityFromText(c.descricaoCarga);
    const code = inferred || (isKnownCommodityCode(c.codigoCommodity) ? c.codigoCommodity : null);
    if (!code || !COMMODITY_DEFAULTS[code]) continue;
    if (seen.has(code)) continue;
    seen.add(code);
    const meta = COMMODITY_DEFAULTS[code];
    list.push({
      codigoCommodity: code,
      nomeExibicao: meta.nome,
      precoPorToneladaBrl: meta.precoTon,
      precoPorQuiloBrl: +(meta.precoTon / 1000).toFixed(4),
      fonteApi: ativa ? ativa.nome : 'Referência Local',
      semCotacaoAutomatica: false,
    });
  }
  return list;
}

function sanitizeFuncionario(op) {
  return {
    matricula: op.matricula,
    nome: op.nome,
    email: op.email,
    patioTurno: op.patioTurno || '',
    perfil: op.perfil || 'OPERADOR',
    ativo: op.ativo !== false,
  };
}

function buildDemoFuncionariosPayload(state) {
  const funcionarios = (state.operadores || []).map(sanitizeFuncionario);
  const turnos = (state.turnos || []).map((t) => ({
    ...t,
    labelCompleto: formatTurnoLabel(t),
  }));
  const ativos = funcionarios.filter((f) => f.ativo).length;
  const administradores = funcionarios.filter((f) => f.ativo && String(f.perfil).toUpperCase() === 'ADMINISTRADOR').length;
  return {
    ok: true,
    funcionarios,
    turnos,
    resumo: {
      total: funcionarios.length,
      ativos,
      inativos: funcionarios.length - ativos,
      totalTurnos: turnos.length,
      administradores,
    },
    matriculaLogada: state.operador?.matricula || '',
  };
}

function buildDemoSessao(state) {
  return {
    autenticado: state.autenticado,
    operador: state.operador,
    planilhaTravadaNoDisco: !state.autenticado,
    planilhaDesbloqueada: state.autenticado,
    usuariosProtegidaNoDisco: true,
    caminhoPlanilhaPatio: 'PatioPortuario.xlsx',
    caminhoPlanilhaUsuarios: 'Usuarios.xlsx',
    totalOperadores: state.operadores.length,
  };
}

function buildDemoEstado(state) {
  const navios = state.navios
    .slice()
    .sort((a, b) => a.numeroSequencial - b.numeroSequencial)
    .map(enrichNavio);
  const cargasPatio = state.cargasPatio
    .slice()
    .sort((a, b) => a.idCarga.localeCompare(b.idCarga))
    .map((c) => enrichCarga(c, 'PATIO'));
  const cotacoes = buildDemoCotacoes(state);

  const valorEmbarcadoBrl = +navios.reduce((s, n) => s + n.valorTotalBrl, 0).toFixed(2);
  const valorNoCaisBrl = +cargasPatio.reduce((s, c) => s + c.valorTotalBrl, 0).toFixed(2);
  const toneladasEmbarcadas = +navios.reduce((s, n) => s + n.pesoAtual, 0).toFixed(2);
  const toneladasPatio = +cargasPatio.reduce((s, c) => s + c.pesoCarga, 0).toFixed(2);
  const capacidadeLivreFrota = +navios.reduce((s, n) => s + n.capacidadeDisponivel, 0).toFixed(2);

  const apiAtiva = state.apis.find((a) => a.ativa) || state.apis[0] || null;
  const shortDt = formatShortDateTime();
  const fullDt = formatFullDateTime();

  const apisEnriched = state.apis.map((a) => ({
    ...a,
    statusCurto: a.conectada ? `API Conectada · ${shortDt}` : `Fallback local · ${shortDt}`,
    statusCompleto: a.conectada
      ? `API Conectada · ${fullDt}`
      : `Fallback local · ${fullDt}`,
  }));

  return {
    sessao: buildDemoSessao(state),
    statusApiCurto: apiAtiva?.conectada ? `API Conectada · ${shortDt}` : `Fallback local · ${shortDt}`,
    statusApiCompleto: apiAtiva?.conectada ? `API Conectada · ${fullDt}` : `Fallback local · ${fullDt}`,
    apiAtiva: apisEnriched.find((a) => a.ativa) || null,
    resumoTerminal: {
      valorTotalTerminalBrl: +(valorEmbarcadoBrl + valorNoCaisBrl).toFixed(2),
      valorEmbarcadoBrl,
      valorNoCaisBrl,
      toneladasEmbarcadas,
      toneladasPatio,
      toneladasTotais: +(toneladasEmbarcadas + toneladasPatio).toFixed(2),
      capacidadeLivreFrota,
      margemSegura: MARGEM_SEGURA,
      totalNavios: navios.length,
      totalCargasPatio: cargasPatio.length,
      totalCargasTerminal: cargasPatio.length + navios.reduce((s, n) => s + n.cargas.length, 0),
    },
    navios,
    cargasPatio,
    auditoria: state.auditoria,
    apis: apisEnriched,
    cotacoes,
  };
}

function buildDemoDashboard(state, escopo = 'TODOS') {
  const est = buildDemoEstado(state);
  const scopeUpper = String(escopo || 'TODOS').toUpperCase();

  let scopedCargas = [];
  if (scopeUpper === 'TODOS') {
    scopedCargas = [...est.navios.flatMap((n) => n.cargas), ...est.cargasPatio];
  } else if (scopeUpper === 'CAIS') {
    scopedCargas = [...est.cargasPatio];
  } else {
    const nav = est.navios.find((n) => n.idNavio.toUpperCase() === scopeUpper);
    scopedCargas = nav ? [...nav.cargas] : [];
  }

  const tonEscopo = +scopedCargas.reduce((s, c) => s + c.pesoCarga, 0).toFixed(2);
  const valEscopo = +scopedCargas.reduce((s, c) => s + c.valorTotalBrl, 0).toFixed(2);

  const byMat = new Map();
  for (const c of scopedCargas) {
    const isKnown = isKnownCommodityCode(c.codigoCommodity);
    const meta = isKnown ? COMMODITY_DEFAULTS[c.codigoCommodity] : null;
    const key = isKnown ? c.codigoCommodity : `CUSTOM:${String(c.descricaoCarga || 'Item').toUpperCase()}`;
    if (!byMat.has(key)) {
      byMat.set(key, {
        codigoCommodity: isKnown ? c.codigoCommodity : 'DESCONHECIDO',
        nomeMaterial: meta ? meta.nome : c.descricaoCarga,
        toneladas: 0,
        precoPorTonelada: c.precoPorTonelada,
        precoPorQuilo: c.precoPorQuilo,
        valorTotalBrl: 0,
        semCotacaoAutomatica: Boolean(c.semCotacaoAutomatica),
        precoManualTonelada: c.precoManualTonelada ?? null,
        possuiPerigosa: false,
        corHex: meta ? meta.cor : '#52525B',
        locais: new Set(),
      });
    }
    const row = byMat.get(key);
    row.toneladas = +(row.toneladas + c.pesoCarga).toFixed(2);
    row.valorTotalBrl = +(row.valorTotalBrl + c.valorTotalBrl).toFixed(2);
    row.possuiPerigosa = row.possuiPerigosa || c.perigosa;
    if (c.precoManualTonelada && !row.precoManualTonelada) {
      row.precoManualTonelada = c.precoManualTonelada;
    }
    row.locais.add(c.localizacao === 'PATIO' ? 'Cais' : c.localizacao);
  }

  const materiaisPorTipo = Array.from(byMat.values())
    .sort((a, b) => b.toneladas - a.toneladas)
    .map((m) => ({
      codigoCommodity: m.codigoCommodity,
      nomeMaterial: m.nomeMaterial,
      toneladas: m.toneladas,
      percentualVolume: tonEscopo > 0 ? +((m.toneladas / tonEscopo) * 100).toFixed(2) : 0,
      precoPorTonelada: m.toneladas > 0 && m.valorTotalBrl > 0 ? +(m.valorTotalBrl / m.toneladas).toFixed(2) : m.precoPorTonelada,
      precoPorQuilo: m.toneladas > 0 && m.valorTotalBrl > 0 ? +(m.valorTotalBrl / m.toneladas / 1000).toFixed(4) : m.precoPorQuilo,
      valorTotalBrl: m.valorTotalBrl,
      semCotacaoAutomatica: m.semCotacaoAutomatica,
      precoManualTonelada: m.precoManualTonelada,
      possuiPerigosa: m.possuiPerigosa,
      corHex: m.corHex,
      locaisFormatado: Array.from(m.locais).join(', '),
    }));

  const cardCaisFixo = {
    idEscopo: 'CAIS',
    titulo: 'Cais / Pátio de Espera',
    subtitulo: `${est.resumoTerminal.toneladasPatio.toLocaleString('pt-BR', { minimumFractionDigits: 2 })} t · ${est.cargasPatio.length} contêineres no chão · Fixo no topo`,
    fixoNoTopo: true,
    toneladasAtuais: est.resumoTerminal.toneladasPatio,
    limiteSeguro: 0,
    percentualMargem: 0,
    valorTotalBrl: est.resumoTerminal.valorNoCaisBrl,
    quantidadeCargas: est.cargasPatio.length,
    corTopoHex: '#D97706',
    cargasResumo: est.cargasPatio.slice(0, 4).map((c) => `${c.descricaoCarga.split(' ')[0]}`),
  };

  const cardsNaviosOrdenados = est.navios.map((n) => ({
    idEscopo: n.idNavio,
    titulo: `${n.idNavio} · ${n.nome}`,
    subtitulo: `${n.berco} · ${n.pesoAtual.toLocaleString('pt-BR', { minimumFractionDigits: 2 })} / ${n.limiteSeguro.toLocaleString('pt-BR', { minimumFractionDigits: 0 })} t (${n.percentualOcupacao.toFixed(1).replace('.', ',')}%)`,
    fixoNoTopo: false,
    toneladasAtuais: n.pesoAtual,
    limiteSeguro: n.limiteSeguro,
    percentualMargem: n.percentualOcupacao,
    valorTotalBrl: n.valorTotalBrl,
    quantidadeCargas: n.quantidadeCargas,
    corTopoHex: n.corCascoHex,
    cargasResumo: n.cargas.map((c) => `• ${c.idCarga} ${c.descricaoCarga} (${c.pesoCarga.toLocaleString('pt-BR', { minimumFractionDigits: 2 })} t)`),
  }));

  return {
    escopoAtivo: scopeUpper,
    statusApiFormatado: est.statusApiCompleto,
    valorTotalEscopoBrl: valEscopo,
    valorEmbarcadoNaviosBrl: est.resumoTerminal.valorEmbarcadoBrl,
    valorNoCaisBrl: est.resumoTerminal.valorNoCaisBrl,
    toneladasTotaisEscopo: tonEscopo,
    toneladasEmbarcadas: est.resumoTerminal.toneladasEmbarcadas,
    toneladasNoCais: est.resumoTerminal.toneladasPatio,
    ticketMedioPorTonelada: tonEscopo > 0 ? +(valEscopo / tonEscopo).toFixed(2) : 0,
    cardCaisFixo,
    cardsNaviosOrdenados,
    materiaisPorTipo,
    cotacoesApenasCadastrados: est.cotacoes,
  };
}

function pushDemoAudit(state, evento, operacao, deltaToneladas = 0, deltaTexto = '') {
  state.auditoria.extrato.unshift({
    hora: nowTimeStr(),
    dataHora: formatShortDateTime(),
    evento,
    operacao,
    deltaToneladas,
    deltaTexto: deltaTexto || (deltaToneladas ? `${deltaToneladas > 0 ? '+' : ''}${deltaToneladas.toFixed(2).replace('.', ',')} t` : 'ok'),
  });
  if (state.auditoria.extrato.length > 40) {
    state.auditoria.extrato.pop();
  }
}

function handleDemoRequest(method, path, body = null) {
  const state = loadDemoState();
  const [cleanPath, queryStr] = path.split('?');
  const params = new URLSearchParams(queryStr || '');

  if (method === 'GET' && cleanPath === '/api/sessao') {
    return buildDemoSessao(state);
  }

  if (method === 'POST' && cleanPath === '/api/auth/login') {
    const login = String(body?.login || body?.email || '').trim().toLowerCase();
    const senha = String(body?.senha || '');
    const found = state.operadores.find(
      (op) => (op.email.toLowerCase() === login || op.matricula.toLowerCase() === login) && op.senha === senha,
    );
    if (!found) {
      throw new Error('Credenciais inválidas. Use operador.estiva@pscporto.com.br / porto2026.');
    }
    if (found.ativo === false) {
      throw new Error(`Operador ${found.matricula} está inativo. Contate um administrador.`);
    }
    state.autenticado = true;
    state.operador = {
      matricula: found.matricula,
      email: found.email,
      nome: found.nome,
      patioTurno: found.patioTurno,
      perfil: found.perfil,
    };
    pushDemoAudit(state, 'LOGIN', `Sessão web iniciada: ${found.nome} (${found.matricula})`, 0, 'ativo');
    saveDemoState(state);
    return {
      ok: true,
      mensagem: 'Login aprovado e PatioPortuario.xlsx liberada (Modo Demo).',
      sessao: buildDemoSessao(state),
      estado: buildDemoEstado(state),
    };
  }

  if (method === 'POST' && cleanPath === '/api/auth/registrar') {
    const matricula = String(body?.matricula || '').trim().toUpperCase();
    const email = String(body?.email || '').trim();
    const nome = String(body?.nome || '').trim();
    const senha = String(body?.senha || '');
    if (!matricula || !email || !nome || !senha) {
      throw new Error('Preencha matrícula, nome, e-mail e senha.');
    }
    if (state.operadores.some((o) => o.matricula === matricula || o.email.toLowerCase() === email.toLowerCase())) {
      throw new Error('Já existe operador cadastrado com esta matrícula ou e-mail.');
    }
    const defaultTurno = state.turnos?.[0] ? formatTurnoLabel(state.turnos[0]) : 'Pátio Principal — Terminal de Exportação (Turno A · 06:00–14:00)';
    const novo = {
      matricula,
      email,
      nome,
      senha,
      patioTurno: body?.patioTurno || defaultTurno,
      perfil: String(body?.perfil || 'OPERADOR').toUpperCase(),
      ativo: true,
    };
    state.operadores.push(novo);
    saveDemoState(state);
    return { ok: true, mensagem: `Operador ${matricula} cadastrado. Já pode fazer login.`, operador: sanitizeFuncionario(novo) };
  }

  if (method === 'POST' && cleanPath === '/api/auth/logout') {
    state.autenticado = false;
    state.operador = null;
    saveDemoState(state);
    return { ok: true, mensagem: 'Sessão encerrada e planilha travada com segurança.', sessao: buildDemoSessao(state) };
  }

  if (method === 'GET' && cleanPath === '/api/estado') {
    return buildDemoEstado(state);
  }

  if (method === 'GET' && cleanPath === '/api/dashboard') {
    return buildDemoDashboard(state, params.get('escopo') || 'TODOS');
  }

  if (method === 'POST' && cleanPath === '/api/navios') {
    const nome = String(body?.nome || '').trim();
    const cap = Number(body?.capacidadeTransporte) || 0;
    if (!nome || cap <= 0) throw new Error('Informe nome e capacidade maior que zero.');
    const cor = body?.corCascoHex || HULL_PALETTE[0].hex;
    if (!HULL_PALETTE.some((h) => h.hex === cor.toUpperCase())) {
      throw new Error('Cor de casco fora da paleta naval oficial.');
    }
    const seq = state.nextNavioSeq++;
    const idNavio = `NAV-${seq}`;
    state.navios.push({
      idNavio,
      numeroSequencial: seq,
      nome,
      capacidadeTransporte: cap,
      corCascoHex: cor.toUpperCase(),
      corChamineHex: cor.toUpperCase(),
      berco: body?.berco || `Berço 0${seq}`,
      idVerticalPopa: true,
      cargas: [],
    });
    pushDemoAudit(state, 'ATRACAÇÃO', `${idNavio} (${nome}) atracado (${cap} t)`, 0, 'novo');
    saveDemoState(state);
    return { ok: true, mensagem: `${idNavio} atracado com sucesso!`, estado: buildDemoEstado(state) };
  }

  if (method === 'PUT' && cleanPath.startsWith('/api/navios/') && cleanPath.endsWith('/personalizar')) {
    const id = decodeURIComponent(cleanPath.slice('/api/navios/'.length, -'/personalizar'.length));
    const nav = state.navios.find((n) => n.idNavio === id);
    if (!nav) throw new Error(`Navio não encontrado: ${id}`);
    if (body?.nome) nav.nome = String(body.nome).trim();
    if (body?.corCascoHex) nav.corCascoHex = String(body.corCascoHex).toUpperCase();
    if (body?.corChamineHex) nav.corChamineHex = String(body.corChamineHex).toUpperCase();
    if (typeof body?.idVerticalPopa === 'boolean') nav.idVerticalPopa = body.idVerticalPopa;
    if (body?.berco) nav.berco = String(body.berco).trim();
    pushDemoAudit(state, 'PERSONALIZACAO', `${nav.idNavio} (${nav.nome}) personalizado (${nav.corCascoHex})`, 0, 'navio');
    saveDemoState(state);
    return { ok: true, mensagem: `Personalização de ${id} salva!`, estado: buildDemoEstado(state) };
  }

  if (method === 'POST' && cleanPath.startsWith('/api/navios/') && cleanPath.endsWith('/despachar')) {
    const id = decodeURIComponent(cleanPath.slice('/api/navios/'.length, -'/despachar'.length));
    const idx = state.navios.findIndex((n) => n.idNavio === id);
    if (idx < 0) throw new Error(`Navio não encontrado: ${id}`);
    const nav = state.navios[idx];
    if (!nav.cargas.length) throw new Error('Despacho bloqueado: o navio não possui cargas embarcadas.');
    const peso = nav.cargas.reduce((s, c) => s + c.pesoCarga, 0);
    state.navios.splice(idx, 1);
    state.auditoria.naviosDespachadosTotal += 1;
    state.auditoria.transportadoPortoTotal = +(state.auditoria.transportadoPortoTotal + peso).toFixed(2);
    pushDemoAudit(state, 'DESPACHO', `${nav.idNavio} (${nav.nome}) zarpou com carga verificada`, peso, `${peso.toFixed(2).replace('.', ',')} t`);
    saveDemoState(state);
    return { ok: true, mensagem: `Navio ${id} despachado com sucesso!`, estado: buildDemoEstado(state) };
  }

  if (method === 'DELETE' && cleanPath.startsWith('/api/navios/')) {
    const id = decodeURIComponent(cleanPath.slice('/api/navios/'.length));
    const idx = state.navios.findIndex((n) => n.idNavio === id);
    if (idx < 0) throw new Error(`Navio não encontrado: ${id}`);
    if (state.navios[idx].cargas.length > 0) throw new Error('Somente navios vazios podem ser removidos.');
    state.navios.splice(idx, 1);
    pushDemoAudit(state, 'REMOCAO', `Navio vazio ${id} removido do berço`, 0, 'berço');
    saveDemoState(state);
    return { ok: true, mensagem: `Navio ${id} removido do berço.`, estado: buildDemoEstado(state) };
  }

  if (method === 'POST' && cleanPath === '/api/cargas') {
    const desc = String(body?.descricaoCarga || '').trim();
    const peso = Number(body?.pesoCarga) || 0;
    if (!desc || peso <= 0) throw new Error('Informe a descrição e um peso maior que zero.');
    if (body?.precoManualTonelada !== undefined && body?.precoManualTonelada !== null && body?.precoManualTonelada !== '') {
      const pm = Number(body.precoManualTonelada);
      if (!Number.isFinite(pm) || pm < 0) throw new Error('Informe um preço manual por tonelada válido (≥ 0).');
    }
    const precoManualTonelada = parseOptionalManualPrice(body?.precoManualTonelada);
    const idCarga = `CX-${state.nextCargaSeq++}`;
    const inferredCode = inferCommodityFromText(desc);
    state.cargasPatio.push({
      idCarga,
      descricaoCarga: desc,
      pesoCarga: peso,
      perigosa: Boolean(body?.perigosa),
      corHex: body?.corHex || '#0F766E',
      etiqueta: body?.etiqueta || desc,
      codigoCommodity: inferredCode || 'DESCONHECIDO',
      precoManualTonelada,
    });
    pushDemoAudit(state, 'CADASTRO', `${idCarga} (${desc}) registrada no pátio`, peso, `${peso.toFixed(2).replace('.', ',')} t`);
    saveDemoState(state);
    return { ok: true, mensagem: `Carga ${idCarga} cadastrada no pátio!`, estado: buildDemoEstado(state) };
  }

  if (method === 'PUT' && cleanPath.startsWith('/api/cargas/') && cleanPath.endsWith('/personalizar')) {
    const id = decodeURIComponent(cleanPath.slice('/api/cargas/'.length, -'/personalizar'.length));
    const carga = state.cargasPatio.find((c) => c.idCarga === id);
    if (!carga) throw new Error('Carga não encontrada no pátio (descarregue-a do navio para personalizar).');
    if (body?.descricaoCarga) {
      carga.descricaoCarga = String(body.descricaoCarga).trim();
      carga.codigoCommodity = inferCommodityFromText(carga.descricaoCarga) || 'DESCONHECIDO';
    }
    if (body?.corHex) carga.corHex = String(body.corHex).toUpperCase();
    if (body?.etiqueta !== undefined) carga.etiqueta = String(body.etiqueta).trim();
    if (body?.pesoCarga !== undefined && Number(body.pesoCarga) > 0) carga.pesoCarga = Number(body.pesoCarga);
    if (typeof body?.perigosa === 'boolean') carga.perigosa = body.perigosa;
    if (Object.prototype.hasOwnProperty.call(body || {}, 'precoManualTonelada')) {
      if (body.precoManualTonelada !== null && body.precoManualTonelada !== '') {
        const pm = Number(body.precoManualTonelada);
        if (!Number.isFinite(pm) || pm < 0) throw new Error('Informe um preço manual por tonelada válido (≥ 0).');
      }
      carga.precoManualTonelada = parseOptionalManualPrice(body.precoManualTonelada);
    }
    pushDemoAudit(state, 'AJUSTE', `Contêiner ${id} atualizado no pátio`, 0, 'pátio');
    saveDemoState(state);
    return { ok: true, mensagem: `Contêiner ${id} personalizado!`, estado: buildDemoEstado(state) };
  }

  if (method === 'DELETE' && cleanPath.startsWith('/api/cargas/')) {
    const id = decodeURIComponent(cleanPath.slice('/api/cargas/'.length));
    const idx = state.cargasPatio.findIndex((c) => c.idCarga === id);
    if (idx < 0) throw new Error('Carga não encontrada no pátio.');
    state.cargasPatio.splice(idx, 1);
    pushDemoAudit(state, 'REMOCAO', `Carga ${id} removida do pátio`, 0, 'pátio');
    saveDemoState(state);
    return { ok: true, mensagem: `Carga ${id} removida do pátio.`, estado: buildDemoEstado(state) };
  }

  if (method === 'POST' && cleanPath === '/api/operacoes/embarcar') {
    const nav = state.navios.find((n) => n.idNavio === body?.idNavio);
    const cIdx = state.cargasPatio.findIndex((c) => c.idCarga === body?.idCarga);
    if (!nav || cIdx < 0) throw new Error('Navio ou carga não encontrados.');
    const carga = state.cargasPatio[cIdx];
    const atual = nav.cargas.reduce((s, c) => s + c.pesoCarga, 0);
    const limite = nav.capacidadeTransporte * MARGEM_SEGURA;
    if (atual + carga.pesoCarga > limite + 0.001) {
      state.auditoria.bloqueiosMargemTotal += 1;
      pushDemoAudit(state, 'BLOQUEIO', `${carga.idCarga} (${carga.pesoCarga} t) recusada no ${nav.idNavio} (regra 90%)`, 0, 'recusado');
      saveDemoState(state);
      const err = new Error(`BLOQUEADO pela regra de segurança 90%: ${carga.idCarga} excede o saldo disponível de ${nav.idNavio}.`);
      err.estado = buildDemoEstado(state);
      throw err;
    }
    state.cargasPatio.splice(cIdx, 1);
    nav.cargas.push(carga);
    pushDemoAudit(state, 'EMBARQUE', `${carga.idCarga} (${carga.descricaoCarga}) embarcada no ${nav.idNavio}`, carga.pesoCarga);
    saveDemoState(state);
    return { ok: true, mensagem: `Carga ${carga.idCarga} embarcada no ${nav.idNavio}!`, estado: buildDemoEstado(state) };
  }

  if (method === 'POST' && cleanPath === '/api/operacoes/embarcar-lote') {
    const nav = state.navios.find((n) => n.idNavio === body?.idNavio);
    const rawIds = Array.isArray(body?.idsCargas) ? body.idsCargas : [];
    const uniqueIds = Array.from(new Set(rawIds.map((id) => String(id || '').trim()).filter(Boolean)));
    if (!nav) throw new Error('Navio não encontrado.');
    if (uniqueIds.length === 0) throw new Error('Selecione ao menos uma carga para embarque em lote.');

    const selected = [];
    for (const id of uniqueIds) {
      const found = state.cargasPatio.find((c) => c.idCarga === id);
      if (!found) throw new Error(`Carga ${id} não encontrada no pátio de espera.`);
      selected.push(found);
    }

    const atual = nav.cargas.reduce((s, c) => s + Number(c.pesoCarga || 0), 0);
    const pesoLote = +selected.reduce((s, c) => s + Number(c.pesoCarga || 0), 0).toFixed(2);
    const limite = nav.capacidadeTransporte * MARGEM_SEGURA;
    if (atual + pesoLote > limite + 0.001) {
      state.auditoria.bloqueiosMargemTotal += 1;
      pushDemoAudit(
        state,
        'BLOQUEIO',
        `Lote (${selected.length} cargas · ${pesoLote.toFixed(2).replace('.', ',')} t) recusado no ${nav.idNavio} (regra 90%)`,
        0,
        'recusado',
      );
      saveDemoState(state);
      const err = new Error(
        `BLOQUEADO pela regra de segurança 90%: lote de ${selected.length} cargas (${pesoLote.toFixed(2).replace('.', ',')} t) excede o saldo disponível de ${nav.idNavio}. Nenhuma carga foi embarcada.`,
      );
      err.estado = buildDemoEstado(state);
      throw err;
    }

    const idSet = new Set(uniqueIds);
    state.cargasPatio = state.cargasPatio.filter((c) => !idSet.has(c.idCarga));
    for (const carga of selected) {
      nav.cargas.push(carga);
    }
    pushDemoAudit(
      state,
      'EMBARQUE',
      `Lote ${uniqueIds.join(', ')} (${selected.length} cargas) embarcado no ${nav.idNavio}`,
      pesoLote,
    );
    saveDemoState(state);
    return {
      ok: true,
      mensagem: `${selected.length} ${selected.length === 1 ? 'carga embarcada' : 'cargas embarcadas'} no ${nav.idNavio} (+${pesoLote.toFixed(2).replace('.', ',')} t)!`,
      estado: buildDemoEstado(state),
    };
  }

  if (method === 'GET' && cleanPath === '/api/funcionarios') {
    return buildDemoFuncionariosPayload(state);
  }

  if (method === 'POST' && cleanPath === '/api/funcionarios') {
    const matricula = String(body?.matricula || '').trim().toUpperCase();
    const nome = String(body?.nome || '').trim();
    const email = String(body?.email || '').trim();
    const senha = String(body?.senha || '');
    const perfil = String(body?.perfil || 'OPERADOR').trim().toUpperCase();
    const defaultTurno = state.turnos?.[0] ? formatTurnoLabel(state.turnos[0]) : 'Turno A · 06:00–14:00';
    const patioTurno = String(body?.patioTurno || defaultTurno).trim();

    if (!matricula || !nome || !email || !senha) {
      throw new Error('Preencha matrícula, nome completo, e-mail corporativo e senha inicial.');
    }
    if (!['OPERADOR', 'SUPERVISOR', 'ADMINISTRADOR'].includes(perfil)) {
      throw new Error('Perfil inválido. Escolha OPERADOR, SUPERVISOR ou ADMINISTRADOR.');
    }
    if (state.operadores.some((o) => o.matricula.toUpperCase() === matricula || o.email.toLowerCase() === email.toLowerCase())) {
      throw new Error('Já existe funcionário cadastrado com esta matrícula ou e-mail.');
    }
    const novo = {
      matricula,
      nome,
      email,
      senha,
      patioTurno,
      perfil,
      ativo: true,
    };
    state.operadores.push(novo);
    pushDemoAudit(state, 'CADASTRO', `Funcionário ${matricula} (${nome} · ${perfil}) cadastrado em Usuarios.xlsx`, 0, 'equipe');
    saveDemoState(state);
    return {
      ...buildDemoFuncionariosPayload(state),
      mensagem: `Funcionário ${matricula} (${nome}) cadastrado com sucesso!`,
      funcionario: sanitizeFuncionario(novo),
    };
  }

  if (method === 'PUT' && cleanPath.startsWith('/api/funcionarios/')) {
    const matricula = decodeURIComponent(cleanPath.slice('/api/funcionarios/'.length)).trim().toUpperCase();
    const alvo = state.operadores.find((o) => o.matricula.toUpperCase() === matricula);
    if (!alvo) throw new Error(`Funcionário não encontrado: ${matricula}`);

    const logadoMat = String(state.operador?.matricula || '').toUpperCase();
    const isSelf = logadoMat && logadoMat === matricula;
    const activeAdmins = state.operadores.filter(
      (o) => o.ativo !== false && String(o.perfil).toUpperCase() === 'ADMINISTRADOR',
    );
    const isLastActiveAdmin = alvo.ativo !== false
      && String(alvo.perfil).toUpperCase() === 'ADMINISTRADOR'
      && activeAdmins.length <= 1;

    if (body?.ativo === false && isSelf) {
      throw new Error('Operação bloqueada: não é permitido desativar o operador atualmente logado.');
    }
    if (body?.ativo === false && isLastActiveAdmin) {
      throw new Error('Operação bloqueada: é obrigatório manter ao menos 1 ADMINISTRADOR ativo em Usuarios.xlsx.');
    }
    if (body?.perfil && String(body.perfil).toUpperCase() !== 'ADMINISTRADOR' && isLastActiveAdmin) {
      throw new Error('Operação bloqueada: não é permitido alterar o perfil do último ADMINISTRADOR ativo.');
    }

    if (body?.nome !== undefined && String(body.nome).trim()) alvo.nome = String(body.nome).trim();
    if (body?.email !== undefined && String(body.email).trim()) {
      const novoEmail = String(body.email).trim();
      const dup = state.operadores.some(
        (o) => o.matricula.toUpperCase() !== matricula && o.email.toLowerCase() === novoEmail.toLowerCase(),
      );
      if (dup) throw new Error('Já existe outro funcionário com este e-mail corporativo.');
      alvo.email = novoEmail;
    }
    if (body?.senha !== undefined && String(body.senha).length > 0) alvo.senha = String(body.senha);
    if (body?.patioTurno !== undefined) alvo.patioTurno = String(body.patioTurno).trim();
    if (body?.perfil !== undefined) {
      const p = String(body.perfil).trim().toUpperCase();
      if (!['OPERADOR', 'SUPERVISOR', 'ADMINISTRADOR'].includes(p)) {
        throw new Error('Perfil inválido.');
      }
      alvo.perfil = p;
    }
    if (typeof body?.ativo === 'boolean') alvo.ativo = body.ativo;

    if (isSelf && state.operador) {
      state.operador = {
        ...state.operador,
        nome: alvo.nome,
        email: alvo.email,
        patioTurno: alvo.patioTurno,
        perfil: alvo.perfil,
      };
    }

    pushDemoAudit(state, 'AJUSTE', `Funcionário ${alvo.matricula} atualizado em Usuarios.xlsx`, 0, 'equipe');
    saveDemoState(state);
    return {
      ...buildDemoFuncionariosPayload(state),
      mensagem: `Cadastro de ${alvo.matricula} atualizado em Usuarios.xlsx.`,
      funcionario: sanitizeFuncionario(alvo),
    };
  }

  if (method === 'DELETE' && cleanPath.startsWith('/api/funcionarios/')) {
    const matricula = decodeURIComponent(cleanPath.slice('/api/funcionarios/'.length)).trim().toUpperCase();
    const idx = state.operadores.findIndex((o) => o.matricula.toUpperCase() === matricula);
    if (idx < 0) throw new Error(`Funcionário não encontrado: ${matricula}`);
    const alvo = state.operadores[idx];
    const logadoMat = String(state.operador?.matricula || '').toUpperCase();

    if (logadoMat && logadoMat === matricula) {
      throw new Error('Operação bloqueada: não é permitido remover o funcionário atualmente logado.');
    }
    const activeAdmins = state.operadores.filter(
      (o) => o.ativo !== false && String(o.perfil).toUpperCase() === 'ADMINISTRADOR',
    );
    if (alvo.ativo !== false && String(alvo.perfil).toUpperCase() === 'ADMINISTRADOR' && activeAdmins.length <= 1) {
      throw new Error('Operação bloqueada: não é permitido remover o último ADMINISTRADOR ativo.');
    }

    state.operadores.splice(idx, 1);
    pushDemoAudit(state, 'REMOCAO', `Funcionário ${alvo.matricula} (${alvo.nome}) removido de Usuarios.xlsx`, 0, 'equipe');
    saveDemoState(state);
    return {
      ...buildDemoFuncionariosPayload(state),
      mensagem: `Funcionário ${alvo.matricula} removido com sucesso.`,
    };
  }

  if (method === 'GET' && cleanPath === '/api/turnos') {
    const turnos = (state.turnos || []).map((t) => ({ ...t, labelCompleto: formatTurnoLabel(t) }));
    return { ok: true, turnos };
  }

  if (method === 'POST' && cleanPath === '/api/turnos') {
    const nome = String(body?.nome || '').trim();
    const patioTerminal = String(body?.patioTerminal || '').trim();
    const horarioInicio = String(body?.horarioInicio || '').trim();
    const horarioFim = String(body?.horarioFim || '').trim();
    if (!nome || !patioTerminal || !horarioInicio || !horarioFim) {
      throw new Error('Preencha nome do turno, pátio/terminal, horário de início e fim.');
    }
    const idTurno = `TUR-${state.nextTurnoSeq++}`;
    const turno = {
      idTurno,
      nome,
      patioTerminal,
      horarioInicio,
      horarioFim,
      labelCompleto: `${patioTerminal} (${nome} · ${horarioInicio}–${horarioFim})`,
    };
    state.turnos.push(turno);
    pushDemoAudit(state, 'CADASTRO', `Turno ${nome} (${horarioInicio}–${horarioFim}) cadastrado em Usuarios.xlsx`, 0, 'turno');
    saveDemoState(state);
    return {
      ok: true,
      mensagem: `Turno ${nome} cadastrado com sucesso!`,
      turno,
      turnos: state.turnos.map((t) => ({ ...t, labelCompleto: formatTurnoLabel(t) })),
    };
  }

  if (method === 'DELETE' && cleanPath.startsWith('/api/turnos/')) {
    const idTurno = decodeURIComponent(cleanPath.slice('/api/turnos/'.length)).trim();
    if ((state.turnos || []).length <= 1) {
      throw new Error('É obrigatório manter ao menos 1 turno cadastrado.');
    }
    const idx = state.turnos.findIndex((t) => t.idTurno === idTurno);
    if (idx < 0) throw new Error(`Turno não encontrado: ${idTurno}`);
    const [removido] = state.turnos.splice(idx, 1);
    pushDemoAudit(state, 'REMOCAO', `Turno ${removido.nome} removido de Usuarios.xlsx`, 0, 'turno');
    saveDemoState(state);
    return {
      ok: true,
      mensagem: `Turno ${removido.nome} removido.`,
      turnos: state.turnos.map((t) => ({ ...t, labelCompleto: formatTurnoLabel(t) })),
    };
  }

  if (method === 'POST' && cleanPath === '/api/operacoes/descarregar') {
    const nav = state.navios.find((n) => n.idNavio === body?.idNavio);
    if (!nav) throw new Error('Navio não encontrado.');
    const idx = nav.cargas.findIndex((c) => c.idCarga === body?.idCarga);
    if (idx < 0) throw new Error('Carga não encontrada a bordo.');
    const [carga] = nav.cargas.splice(idx, 1);
    state.cargasPatio.push(carga);
    state.auditoria.estornosDescargaTotal = +(state.auditoria.estornosDescargaTotal + carga.pesoCarga).toFixed(2);
    pushDemoAudit(state, 'DESCARGA', `${carga.idCarga} descarregada de ${nav.idNavio} para o pátio`, -carga.pesoCarga, `-${carga.pesoCarga.toFixed(2).replace('.', ',')} t`);
    saveDemoState(state);
    return { ok: true, mensagem: `Carga ${carga.idCarga} devolvida ao pátio.`, estado: buildDemoEstado(state) };
  }

  if (method === 'POST' && cleanPath === '/api/operacoes/transbordo') {
    const orig = state.navios.find((n) => n.idNavio === body?.idNavioOrigem);
    const dest = state.navios.find((n) => n.idNavio === body?.idNavioDestino);
    if (!orig || !dest || orig.idNavio === dest.idNavio) throw new Error('Selecione navios de origem e destino diferentes.');
    const idx = orig.cargas.findIndex((c) => c.idCarga === body?.idCarga);
    if (idx < 0) throw new Error('Carga não encontrada no navio origem.');
    const carga = orig.cargas[idx];
    const destPeso = dest.cargas.reduce((s, c) => s + c.pesoCarga, 0);
    const destLim = dest.capacidadeTransporte * MARGEM_SEGURA;
    if (destPeso + carga.pesoCarga > destLim + 0.001) {
      state.auditoria.bloqueiosMargemTotal += 1;
      pushDemoAudit(state, 'BLOQUEIO', `Transbordo ${carga.idCarga} → ${dest.idNavio} recusado (regra 90%)`, 0, 'recusado');
      saveDemoState(state);
      const err = new Error(`Transbordo recusado: excede o limite de segurança 90% em ${dest.idNavio}.`);
      err.estado = buildDemoEstado(state);
      throw err;
    }
    orig.cargas.splice(idx, 1);
    dest.cargas.push(carga);
    pushDemoAudit(state, 'TRANSBORDO', `${carga.idCarga} (${orig.idNavio} → ${dest.idNavio}) pelo guindaste`, carga.pesoCarga, `${carga.pesoCarga.toFixed(2).replace('.', ',')} t`);
    saveDemoState(state);
    return { ok: true, mensagem: `Transbordo de ${carga.idCarga} concluído!`, estado: buildDemoEstado(state) };
  }

  if (method === 'GET' && cleanPath === '/api/apis') {
    const est = buildDemoEstado(state);
    return {
      statusApiCurto: est.statusApiCurto,
      statusApiCompleto: est.statusApiCompleto,
      provedores: est.apis,
      cotacoes: est.cotacoes,
    };
  }

  if (method === 'POST' && cleanPath === '/api/apis') {
    const nome = String(body?.nome || '').trim();
    const urlEndpoint = String(body?.urlEndpoint || '').trim();
    if (!nome || !urlEndpoint) throw new Error('Informe nome e URL do endpoint.');
    const idApi = `API-${state.nextApiSeq++}`;
    const unidadePreco = body?.unidadePreco === 'REAIS_POR_QUILO' ? 'REAIS_POR_QUILO' : 'REAIS_POR_TONELADA';
    const nova = {
      idApi,
      nome,
      urlEndpoint,
      tokenMascarado: body?.tokenBearer ? 'pk_l••••9f' : '',
      unidadePreco,
      unidadeSimbolo: unidadePreco === 'REAIS_POR_QUILO' ? 'R$/kg' : 'R$/t',
      campoJsonValor: body?.campoJsonValor || 'data.preco_tonelada_brl',
      intervaloMinutos: Math.max(1, Number(body?.intervaloMinutos) || 15),
      ativa: false,
      conectada: true,
      ultimaSincronizacao: new Date().toISOString(),
      ultimaLatenciaMs: 118,
    };
    state.apis.push(nova);
    pushDemoAudit(state, 'API', `Nova fonte cadastrada: ${nome} (${idApi})`, 0, 'standby');
    saveDemoState(state);
    const est = buildDemoEstado(state);
    return { ok: true, mensagem: `API ${nome} cadastrada!`, api: nova, apis: { statusApiCurto: est.statusApiCurto, statusApiCompleto: est.statusApiCompleto, provedores: est.apis, cotacoes: est.cotacoes } };
  }

  if (method === 'POST' && cleanPath.startsWith('/api/apis/') && cleanPath.endsWith('/ativar')) {
    const id = decodeURIComponent(cleanPath.slice('/api/apis/'.length, -'/ativar'.length));
    const alvo = state.apis.find((a) => a.idApi === id);
    if (!alvo) throw new Error('API não encontrada.');
    state.apis.forEach((a) => { a.ativa = a.idApi === id; });
    alvo.conectada = true;
    alvo.ultimaSincronizacao = new Date().toISOString();
    pushDemoAudit(state, 'API', `Fonte ativada: ${alvo.nome}`, 0, 'ativa');
    saveDemoState(state);
    const est = buildDemoEstado(state);
    return { ok: true, mensagem: `API ${alvo.nome} ativada!`, apis: { statusApiCurto: est.statusApiCurto, statusApiCompleto: est.statusApiCompleto, provedores: est.apis, cotacoes: est.cotacoes }, estado: est };
  }

  if (method === 'POST' && cleanPath.startsWith('/api/apis/') && cleanPath.endsWith('/testar')) {
    const id = decodeURIComponent(cleanPath.slice('/api/apis/'.length, -'/testar'.length));
    const alvo = state.apis.find((a) => a.idApi === id);
    if (!alvo) throw new Error('API não encontrada.');
    alvo.conectada = true;
    alvo.ultimaLatenciaMs = 118;
    alvo.ultimaSincronizacao = new Date().toISOString();
    saveDemoState(state);
    const est = buildDemoEstado(state);
    return { ok: true, online: true, mensagem: `Endpoint respondeu HTTP 200 OK em ${alvo.ultimaLatenciaMs} ms.`, api: alvo, apis: { statusApiCurto: est.statusApiCurto, statusApiCompleto: est.statusApiCompleto, provedores: est.apis, cotacoes: est.cotacoes } };
  }

  if (method === 'DELETE' && cleanPath.startsWith('/api/apis/')) {
    const id = decodeURIComponent(cleanPath.slice('/api/apis/'.length));
    if (state.apis.length <= 1) throw new Error('É necessário manter ao menos 1 provedor de API.');
    const idx = state.apis.findIndex((a) => a.idApi === id);
    if (idx < 0) throw new Error('API não encontrada.');
    const wasActive = state.apis[idx].ativa;
    state.apis.splice(idx, 1);
    if (wasActive && state.apis.length) state.apis[0].ativa = true;
    saveDemoState(state);
    const est = buildDemoEstado(state);
    return { ok: true, mensagem: `Provedor ${id} removido.`, apis: { statusApiCurto: est.statusApiCurto, statusApiCompleto: est.statusApiCompleto, provedores: est.apis, cotacoes: est.cotacoes } };
  }

  throw new Error(`Endpoint demo não suportado: ${method} ${path}`);
}

async function request(method, path, body = null) {
  if (window.location.protocol === 'file:' || demoModeActive) {
    demoModeActive = true;
    return handleDemoRequest(method, path, body);
  }

  const options = {
    method,
    headers: { Accept: 'application/json' },
  };
  if (body !== null) {
    options.headers['Content-Type'] = 'application/json';
    options.body = JSON.stringify(body);
  }

  try {
    const res = await fetch(path, options);
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      const err = new Error(data.mensagem || data.erro || `Erro HTTP ${res.status}`);
      err.status = res.status;
      err.estado = data.estado;
      throw err;
    }
    demoModeActive = false;
    return data;
  } catch (err) {
    if (err && typeof err.status === 'number') {
      throw err;
    }
    demoModeActive = true;
    return handleDemoRequest(method, path, body);
  }
}

export const api = {
  getSession: () => request('GET', '/api/sessao'),
  login: (payload) => request('POST', '/api/auth/login', payload),
  registrarOperador: (payload) => request('POST', '/api/auth/registrar', payload),
  logout: () => request('POST', '/api/auth/logout', {}),

  getEstado: () => request('GET', '/api/estado'),
  getDashboard: (escopo = 'TODOS') => request('GET', `/api/dashboard?escopo=${encodeURIComponent(escopo)}`),

  cadastrarNavio: (payload) => request('POST', '/api/navios', payload),
  personalizarNavio: (idNavio, payload) => request('PUT', `/api/navios/${encodeURIComponent(idNavio)}/personalizar`, payload),
  despacharNavio: (idNavio) => request('POST', `/api/navios/${encodeURIComponent(idNavio)}/despachar`, {}),
  removerNavioVazio: (idNavio) => request('DELETE', `/api/navios/${encodeURIComponent(idNavio)}`),

  cadastrarCarga: (payload) => request('POST', '/api/cargas', payload),
  personalizarCarga: (idCarga, payload) => request('PUT', `/api/cargas/${encodeURIComponent(idCarga)}/personalizar`, payload),
  removerCarga: (idCarga) => request('DELETE', `/api/cargas/${encodeURIComponent(idCarga)}`),

  embarcar: (idNavio, idCarga) => request('POST', '/api/operacoes/embarcar', { idNavio, idCarga }),
  embarcarLote: (idNavio, idsCargas) => request('POST', '/api/operacoes/embarcar-lote', { idNavio, idsCargas }),
  descarregar: (idNavio, idCarga) => request('POST', '/api/operacoes/descarregar', { idNavio, idCarga }),
  transbordo: (idNavioOrigem, idNavioDestino, idCarga) =>
    request('POST', '/api/operacoes/transbordo', { idNavioOrigem, idNavioDestino, idCarga }),

  getFuncionarios: () => request('GET', '/api/funcionarios'),
  cadastrarFuncionario: (payload) => request('POST', '/api/funcionarios', payload),
  atualizarFuncionario: (matricula, payload) =>
    request('PUT', `/api/funcionarios/${encodeURIComponent(matricula)}`, payload),
  removerFuncionario: (matricula) =>
    request('DELETE', `/api/funcionarios/${encodeURIComponent(matricula)}`),

  getTurnos: () => request('GET', '/api/turnos'),
  cadastrarTurno: (payload) => request('POST', '/api/turnos', payload),
  removerTurno: (idTurno) => request('DELETE', `/api/turnos/${encodeURIComponent(idTurno)}`),

  getApis: () => request('GET', '/api/apis'),
  cadastrarApi: (payload) => request('POST', '/api/apis', payload),
  ativarApi: (idApi) => request('POST', `/api/apis/${encodeURIComponent(idApi)}/ativar`, {}),
  testarApi: (idApi) => request('POST', `/api/apis/${encodeURIComponent(idApi)}/testar`, {}),
  removerApi: (idApi) => request('DELETE', `/api/apis/${encodeURIComponent(idApi)}`),
};
