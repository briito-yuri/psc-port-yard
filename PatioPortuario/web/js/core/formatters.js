/* ==================== FORMATADORES, ESCAPE & PALETAS V9 ==================== */

export const HULL_PALETTE = [
  { hex: '#1E3A5F', border: '#0F2138', name: 'Azul Naval', short: 'Azul' },
  { hex: '#1E4D45', border: '#102E29', name: 'Verde Naval', short: 'Verde' },
  { hex: '#334155', border: '#1E293B', name: 'Grafite', short: 'Grafite' },
  { hex: '#7C2D2B', border: '#4D1918', name: 'Óxido Naval', short: 'Óxido' },
  { hex: '#20252E', border: '#0E1116', name: 'Antracito', short: 'Antracito' },
  { hex: '#6E4A26', border: '#422B14', name: 'Ocre Naval', short: 'Ocre' },
];

export const CONTAINER_PALETTE = [
  { hex: '#0F766E', border: '#0B534D', name: 'Petróleo' },
  { hex: '#1D4E89', border: '#13355E', name: 'Marítimo' },
  { hex: '#1E293B', border: '#0F172A', name: 'Aço' },
  { hex: '#475569', border: '#334155', name: 'Ardósia' },
  { hex: '#7C2D2B', border: '#571E1D', name: 'Óxido' },
  { hex: '#854D0E', border: '#5C350A', name: 'Ocre' },
];

export const COMMODITY_DEFAULTS = {
  IRON_ORE: { nome: 'Minério de ferro', precoTon: 580, cor: '#1E293B' },
  SOYBEAN: { nome: 'Soja', precoTon: 2150, cor: '#1D4E89' },
  BEEF_BR: { nome: 'Carne bovina', precoTon: 22400, cor: '#475569' },
  MARINE_FUEL: { nome: 'Combustível IMO', precoTon: 4800, cor: '#DC2626' },
  COFFEE_AR: { nome: 'Café em sacas', precoTon: 18600, cor: '#2563EB' },
  RICE_BR: { nome: 'Arroz beneficiado', precoTon: 3400, cor: '#0F766E' },
  FERTILIZER: { nome: 'Fertilizante químico', precoTon: 2450, cor: '#7C2D2B' },
};

const brlFormatter = new Intl.NumberFormat('pt-BR', {
  style: 'currency',
  currency: 'BRL',
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

const numFormatter = new Intl.NumberFormat('pt-BR', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

const numShortFormatter = new Intl.NumberFormat('pt-BR', {
  minimumFractionDigits: 0,
  maximumFractionDigits: 1,
});

export function escHtml(value) {
  return String(value ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

export function fmtBrl(value) {
  return brlFormatter.format(Number(value) || 0);
}

export function fmtBrlCompact(value) {
  const v = Number(value) || 0;
  if (Math.abs(v) >= 1_000_000) {
    return `R$ ${(v / 1_000_000).toFixed(2).replace('.', ',')} M`;
  }
  if (Math.abs(v) >= 1_000) {
    return `R$ ${Math.round(v / 1_000).toLocaleString('pt-BR')} mil`;
  }
  return fmtBrl(v);
}

export function fmtAxisBrl(value) {
  const v = Number(value) || 0;
  if (v >= 1_000_000) return `${(v / 1_000_000).toFixed(1).replace('.', ',')}M`;
  if (v >= 1_000) return `${Math.round(v / 1_000)}k`;
  return String(Math.round(v));
}

export function fmtNum(value) {
  return numFormatter.format(Number(value) || 0);
}

export function fmtTon(value) {
  return `${fmtNum(value)} t`;
}

export function fmtTonShort(value) {
  return `${numShortFormatter.format(Number(value) || 0)} t`;
}

export function fmtPct(value, decimals = 1) {
  return `${(Number(value) || 0).toFixed(decimals).replace('.', ',')}%`;
}

export function getHullBorder(hex) {
  const normalized = String(hex || '').toUpperCase();
  const found = HULL_PALETTE.find((h) => h.hex === normalized);
  return found ? found.border : '#0F2138';
}

export function getHullName(hex) {
  const normalized = String(hex || '').toUpperCase();
  const found = HULL_PALETTE.find((h) => h.hex === normalized);
  return found ? found.name : 'Azul Naval';
}

export function getContainerName(hex) {
  const normalized = String(hex || '').toUpperCase();
  const found = CONTAINER_PALETTE.find((c) => c.hex === normalized);
  return found ? found.name : 'Industrial';
}

export function inferCommodityFromText(desc = '') {
  const s = String(desc || '').trim().toLowerCase();
  if (!s) return null;
  if (s.includes('minér') || s.includes('miner') || s.includes('ferro')) return 'IRON_ORE';
  if (s.includes('soja')) return 'SOYBEAN';
  if (s.includes('carne') || s.includes('bovin') || s.includes('frigo')) return 'BEEF_BR';
  if (s.includes('combust') || s.includes('óleo') || s.includes('oleo') || s.includes('diesel')) return 'MARINE_FUEL';
  if (s.includes('café') || s.includes('cafe')) return 'COFFEE_AR';
  if (s.includes('arroz')) return 'RICE_BR';
  if (s.includes('fertil') || s.includes('quím') || s.includes('quim') || s.includes('ureia') || s.includes('uréia') || s.includes('adubo')) return 'FERTILIZER';
  return null;
}

export const COMMODITY_CODE_ALIASES = {
  IRON_ORE: ['IRON_ORE', 'MINERIO_FERRO'],
  SOYBEAN: ['SOYBEAN', 'SOJA'],
  BEEF_BR: ['BEEF_BR', 'CARNE_BOVINA'],
  MARINE_FUEL: ['MARINE_FUEL', 'COMBUSTIVEL_NAVAL'],
  COFFEE_AR: ['COFFEE_AR', 'CAFE'],
  RICE_BR: ['RICE_BR', 'ARROZ'],
  FERTILIZER: ['FERTILIZER', 'FERTILIZANTE'],
};

export function matchCommodityCode(codeA, codeB) {
  const a = String(codeA || '').trim().toUpperCase();
  const b = String(codeB || '').trim().toUpperCase();
  if (!a || !b) return false;
  if (a === b) return true;
  return Object.values(COMMODITY_CODE_ALIASES).some((group) => group.includes(a) && group.includes(b));
}

export function isKnownCommodityCode(codigo) {
  if (!codigo) return false;
  const norm = String(codigo).trim().toUpperCase();
  return Object.prototype.hasOwnProperty.call(COMMODITY_DEFAULTS, norm)
    || Object.values(COMMODITY_CODE_ALIASES).some((group) => group.includes(norm));
}

export function isSemCotacaoApi(item) {
  if (!item) return false;
  const precoManual = Number(item.precoManualTonelada);
  if (Number.isFinite(precoManual) && precoManual > 0) return false;
  const valorTotal = Number(item.valorTotalBrl);
  if (item.semCotacaoAutomatica) {
    return !(Number.isFinite(valorTotal) && valorTotal > 0);
  }
  const code = String(item.codigoCommodity || '').toUpperCase();
  if (code === 'DESCONHECIDO' || code === 'SEM_COTACAO') {
    return !(Number.isFinite(valorTotal) && valorTotal > 0);
  }
  const precoTon = Number(item.precoPorTonelada ?? item.precoPorToneladaBrl ?? -1);
  if (precoTon === 0 && !(Number.isFinite(valorTotal) && valorTotal > 0)) {
    return true;
  }
  return false;
}

export function hasPrecoManual(item) {
  const precoManual = Number(item?.precoManualTonelada);
  return Number.isFinite(precoManual) && precoManual > 0;
}

export function getCommodityColor(codigo, fallback = '#334155') {
  return COMMODITY_DEFAULTS[codigo]?.cor || fallback;
}

export function formatShortDateTime(date = new Date()) {
  const dd = String(date.getDate()).padStart(2, '0');
  const mm = String(date.getMonth() + 1).padStart(2, '0');
  const hh = String(date.getHours()).padStart(2, '0');
  const min = String(date.getMinutes()).padStart(2, '0');
  return `${dd}/${mm} ${hh}:${min}`;
}

export function formatFullDateTime(date = new Date()) {
  const dd = String(date.getDate()).padStart(2, '0');
  const mm = String(date.getMonth() + 1).padStart(2, '0');
  const yyyy = date.getFullYear();
  const hh = String(date.getHours()).padStart(2, '0');
  const min = String(date.getMinutes()).padStart(2, '0');
  return `${dd}/${mm}/${yyyy} às ${hh}:${min}`;
}

export function getInitials(name = 'OP') {
  return String(name)
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase() || '')
    .join('') || 'OP';
}
