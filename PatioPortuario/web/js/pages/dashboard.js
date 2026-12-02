/* ==================== TELA 10: DASHBOARD FINANCEIRO & CARGAS — V10 MONOCROMÁTICO FLUIDO ==================== */

import { api } from '../core/api.js';
import { requireAuth } from '../core/guard.js';
import {
  escHtml,
  fmtAxisBrl,
  fmtBrl,
  fmtBrlCompact,
  fmtNum,
  fmtPct,
  fmtTon,
  fmtTonShort,
  formatShortDateTime,
  hasPrecoManual,
  isSemCotacaoApi,
} from '../core/formatters.js';
import { mountShell } from '../components/shell.js';
import { renderHazardDiamondSvg } from '../components/ship-svg.js';
import { showToast } from '../components/toast.js';

/**
 * Paleta monocromática sóbria (Preto · Grafite · Ardósia · Prata) com acentos discretos
 * em azul acinzentado (#435B73) para valores embarcados e verde acinzentado (#3F6B5C) para saldo/positivo.
 */
const MONO_CHART_PALETTE = [
  '#18181B',
  '#435B73',
  '#52525B',
  '#3F6B5C',
  '#71717A',
  '#A1A1AA',
];

let currentEstado = null;
let currentEscopo = 'TODOS';

function getMonoTone(index) {
  return MONO_CHART_PALETTE[index % MONO_CHART_PALETTE.length];
}

function renderDonutChartSvg(materiais, totalTon, toneMap) {
  const size = 172;
  const cx = 86;
  const cy = 86;
  const r = 64;
  const strokeW = 24;
  const circ = 2 * Math.PI * r;

  let offset = 0;
  const slices = materiais.map((m, idx) => {
    const pct = totalTon > 0 ? Math.max(0.008, Number(m.toneladas) / totalTon) : 0;
    const dash = pct * circ;
    const color = toneMap.get(m.codigoCommodity) || getMonoTone(idx);
    const el = `<circle cx="${cx}" cy="${cy}" r="${r}" fill="none" stroke="${escHtml(color)}" stroke-width="${strokeW}" stroke-dasharray="${Math.max(1.2, dash - 1.8).toFixed(2)} ${circ.toFixed(2)}" stroke-dashoffset="${(-offset).toFixed(2)}" transform="rotate(-90 ${cx} ${cy})">
      <title>${escHtml(m.nomeMaterial)}: ${escHtml(fmtTon(m.toneladas))} (${escHtml(fmtPct(m.percentualVolume))})</title>
    </circle>`;
    offset += dash;
    return el;
  }).join('');

  return `<svg viewBox="0 0 ${size} ${size}" width="${size}" height="${size}" role="img" aria-label="Distribuição por toneladas">
    <circle cx="${cx}" cy="${cy}" r="${r}" fill="none" stroke="#F4F4F5" stroke-width="${strokeW}"/>
    ${slices}
    <text x="${cx}" y="${cy - 3}" text-anchor="middle" fill="#111827" font-family="IBM Plex Sans, sans-serif" font-weight="700" font-size="18" style="font-variant-numeric:tabular-nums">${escHtml(Math.round(totalTon).toLocaleString('pt-BR'))} t</text>
    <text x="${cx}" y="${cy + 17}" text-anchor="middle" fill="#71717A" font-family="IBM Plex Sans, sans-serif" font-weight="500" font-size="12">${materiais.length} ${materiais.length === 1 ? 'material' : 'materiais'}</text>
  </svg>`;
}

function renderBarChartSvg(materiais) {
  const sorted = materiais
    .slice()
    .sort((a, b) => Number(b.valorTotalBrl) - Number(a.valorTotalBrl))
    .slice(0, 6);

  const W = 456;
  const H = 226;
  const baseY = 188;
  const topY = 30;
  const leftPad = 48;
  const rightPad = 12;
  const chartH = baseY - topY;
  const maxVal = Math.max(1, ...sorted.map((m) => Number(m.valorTotalBrl)));

  const gridLines = [1, 0.66, 0.33, 0].map((ratio) => {
    const y = baseY - ratio * chartH;
    const lbl = ratio === 0 ? '0' : fmtAxisBrl(maxVal * ratio);
    return `
      <text x="${leftPad - 8}" y="${(y + 4).toFixed(1)}" text-anchor="end" fill="#71717A" font-family="IBM Plex Sans, sans-serif" font-weight="500" font-size="11" style="font-variant-numeric:tabular-nums">${escHtml(lbl)}</text>
      <line x1="${leftPad}" y1="${y.toFixed(1)}" x2="${W - rightPad}" y2="${y.toFixed(1)}" stroke="${ratio === 0 ? '#D4D4D8' : '#F4F4F5'}" stroke-width="1"/>
    `;
  }).join('');

  const usableW = W - leftPad - rightPad;
  const slotW = usableW / Math.max(1, sorted.length);
  const barW = Math.min(44, Math.max(24, slotW - 22));

  const bars = sorted.map((m, idx) => {
    const val = Number(m.valorTotalBrl) || 0;
    const noQuote = isSemCotacaoApi(m);
    const norm = maxVal > 0 && val > 0 ? Math.pow(val / maxVal, 0.62) : 0;
    const h = val > 0 ? Math.max(12, norm * (chartH - 14)) : 4;
    const x = leftPad + idx * slotW + (slotW - barW) / 2;
    const y = baseY - h;
    const color = noQuote ? '#D4D4D8' : getMonoTone(idx);
    const firstWord = String(m.nomeMaterial || '').split(' ')[0];
    const shortName = firstWord.length > 8 ? `${firstWord.slice(0, 7)}.` : firstWord;

    return `<g>
      <title>${escHtml(m.nomeMaterial)}: ${noQuote ? 'Sem cotação API' : escHtml(fmtBrl(val))}</title>
      <text x="${(x + barW / 2).toFixed(1)}" y="${(y - 8).toFixed(1)}" text-anchor="middle" fill="${noQuote ? '#71717A' : '#111827'}" font-family="IBM Plex Sans, sans-serif" font-weight="700" font-size="${noQuote ? '10' : '12'}" style="font-variant-numeric:tabular-nums">${noQuote ? 'S/ cot.' : escHtml(fmtAxisBrl(val))}</text>
      <rect x="${x.toFixed(1)}" y="${y.toFixed(1)}" width="${barW.toFixed(1)}" height="${h.toFixed(1)}" rx="5" fill="${escHtml(color)}"/>
      <text x="${(x + barW / 2).toFixed(1)}" y="${baseY + 22}" text-anchor="middle" fill="#52525B" font-family="IBM Plex Sans, sans-serif" font-weight="500" font-size="12">${escHtml(shortName)}</text>
    </g>`;
  }).join('');

  return `<svg viewBox="0 0 ${W} ${H}" width="100%" style="display:block;max-height:232px" role="img" aria-label="Valor monetário por material">
    ${gridLines}
    ${bars}
  </svg>`;
}

function renderLocalBadges(locaisFormatado) {
  const parts = String(locaisFormatado || '')
    .split(',')
    .map((p) => p.trim())
    .filter(Boolean);
  if (!parts.length) {
    return `<span class="badge-loc">—</span>`;
  }
  return `<div class="loc-badge-group">
    ${parts.map((loc) => {
      const isCais = loc.toLowerCase().includes('cais') || loc.toLowerCase().includes('pátio');
      return `<span class="badge-loc${isCais ? ' cais' : ''}">${escHtml(loc)}</span>`;
    }).join('')}
  </div>`;
}

function renderCaisScopeCard(card) {
  if (!card) return '';
  const isActive = currentEscopo === String(card.idEscopo).toUpperCase();
  const qtd = Number(card.quantidadeCargas) || 0;
  const tags = (card.cargasResumo || []).slice(0, 5);
  const ctaText = isActive
    ? 'Filtro ativo · Clique novamente para ver Todos'
    : 'Clique para isolar o Cais →';

  return `<button type="button" class="scope-card cais-pinned${isActive ? ' active' : ''}" data-scope-id="${escHtml(card.idEscopo)}">
    <div class="scope-card-stripe" style="background:#18181B"></div>
    <div class="scope-card-body">
      <div class="scope-card-toprow">
        <span class="scope-card-title">${escHtml(card.titulo || 'Cais / Pátio de Espera')}</span>
        <span class="scope-badge-fixed">FIXO NO TOPO</span>
      </div>
      <div class="scope-card-val">${escHtml(fmtBrl(card.valorTotalBrl))}</div>
      <div class="scope-card-sub">
        ${escHtml(fmtTon(card.toneladasAtuais))} · ${qtd} ${qtd === 1 ? 'contêiner aguardando' : 'contêineres aguardando'}
      </div>
      ${tags.length ? `<div class="scope-tags-row">
        ${tags.map((tag) => `<span class="scope-tag">${escHtml(tag)}</span>`).join('')}
      </div>` : ''}
      <div class="scope-card-cta">${escHtml(ctaText)}</div>
    </div>
  </button>`;
}

function renderVesselScopeCard(card, navioInfo) {
  const isActive = currentEscopo === String(card.idEscopo).toUpperCase();
  const pct = Math.min(100, Math.max(0, Number(card.percentualMargem) || 0));
  const hullColor = card.corTopoHex || navioInfo?.corCascoHex || '#1E3A5F';
  const fillColor = pct >= 88 ? '#B84A4A' : '#3F6B5C';
  const bercoLabel = navioInfo?.berco || '';
  const pesoStr = `${fmtNum(card.toneladasAtuais)} / ${Math.round(Number(card.limiteSeguro) || 0).toLocaleString('pt-BR')} t`;
  const pctStr = fmtPct(card.percentualMargem);
  const items = (card.cargasResumo || []).slice(0, 4);
  const ctaText = isActive
    ? 'Filtro ativo · Clique novamente para ver Todos'
    : `Clique para isolar ${card.idEscopo} →`;

  return `<button type="button" class="scope-card${isActive ? ' active' : ''}" data-scope-id="${escHtml(card.idEscopo)}">
    <div class="scope-card-stripe" style="background:${escHtml(hullColor)}"></div>
    <div class="scope-card-body">
      <div class="scope-card-toprow">
        <span class="scope-card-title">${escHtml(card.titulo)}</span>
        ${bercoLabel ? `<span class="scope-badge-berco">${escHtml(bercoLabel)}</span>` : ''}
      </div>
      <div class="scope-card-val">${escHtml(fmtBrl(card.valorTotalBrl))}</div>
      <div class="scope-progress-wrap">
        <div class="scope-progress-meta">
          <span>${escHtml(pesoStr)}</span>
          <span style="color:${escHtml(fillColor)}">${escHtml(pctStr)}</span>
        </div>
        <div class="scope-progress-track">
          <div class="scope-progress-fill" style="width:${pct.toFixed(1)}%;background:${escHtml(fillColor)}"></div>
        </div>
      </div>
      ${items.length ? `<div class="scope-card-items">
        ${items.map((line) => `<span>${escHtml(line)}</span>`).join('')}
      </div>` : `<div class="scope-card-items"><span>Porão livre · Sem cargas embarcadas</span></div>`}
      <div class="scope-card-cta">${escHtml(ctaText)}</div>
    </div>
  </button>`;
}

function render(estado, dash) {
  currentEstado = estado;
  mountShell({ activePage: 'dashboard', estado, fullWidth: true });

  const root = document.getElementById('page-root');
  const mats = dash.materiaisPorTipo || [];
  const cotacoes = dash.cotacoesApenasCadastrados || [];
  const maxTon = Math.max(1, ...mats.map((m) => Number(m.toneladas) || 0));
  const isFiltered = String(dash.escopoAtivo || 'TODOS').toUpperCase() !== 'TODOS';
  const scopeLabel = isFiltered ? dash.escopoAtivo : 'Todos + Cais';
  const navios = estado.navios || [];
  const res = estado.resumoTerminal || {};
  const navioMap = new Map(navios.map((n) => [String(n.idNavio).toUpperCase(), n]));
  const nextSeq = navios.length ? Math.max(...navios.map((n) => n.numeroSequencial || 0)) + 1 : 1;
  const totalNaviosCount = navios.length;
  const totalCaisCount = (estado.cargasPatio || []).length;
  const syncStamp = formatShortDateTime();

  const toneMap = new Map();
  mats.forEach((m, idx) => {
    toneMap.set(m.codigoCommodity, getMonoTone(idx));
  });

  root.innerHTML = `
    <div class="page-header">
      <div>
        <h1 class="page-title">Dashboard Financeiro &amp; Cargas</h1>
        <p class="page-subtitle">Consolidado financeiro e volumétrico do terminal · Cotações sincronizadas apenas com materiais cadastrados</p>
      </div>
      <div class="page-header-actions">
        <span class="dash-timestamp">Atualizado · ${escHtml(syncStamp)}</span>
        <button type="button" class="btn btn-primary dash-action-btn" id="btn-dash-refresh">Atualizar</button>
      </div>
    </div>

    <!-- 4 KPIs Principais Sóbrios (Azul Acinzentado para Embarcado · Verde Acinzentado para Saldo Livre) -->
    <section class="dash-kpi-grid" aria-label="Indicadores principais">
      <article class="dash-kpi-card">
        <div class="dk-head">
          <span class="dk-label">Valor Total (${escHtml(scopeLabel)})</span>
          <span class="dk-marker" aria-hidden="true"></span>
        </div>
        <div class="dk-val">${escHtml(fmtBrl(dash.valorTotalEscopoBrl))}</div>
        <div class="dk-sub">${escHtml(fmtTon(dash.toneladasTotaisEscopo))} · ${mats.length} ${mats.length === 1 ? 'material cadastrado' : 'materiais cadastrados'}</div>
      </article>

      <article class="dash-kpi-card">
        <div class="dk-head">
          <span class="dk-label">Valor Embarcado (Navios)</span>
          <span class="dk-marker marker-slate" aria-hidden="true"></span>
        </div>
        <div class="dk-val is-slate-blue">${escHtml(fmtBrl(dash.valorEmbarcadoNaviosBrl))}</div>
        <div class="dk-sub">${escHtml(fmtTon(dash.toneladasEmbarcadas))} · ${totalNaviosCount} ${totalNaviosCount === 1 ? 'navio ativo' : 'navios ativos'}</div>
      </article>

      <article class="dash-kpi-card">
        <div class="dk-head">
          <span class="dk-label">Valor no Cais (Pátio)</span>
          <span class="dk-marker" aria-hidden="true"></span>
        </div>
        <div class="dk-val">${escHtml(fmtBrl(dash.valorNoCaisBrl))}</div>
        <div class="dk-sub">${escHtml(fmtTon(dash.toneladasNoCais))} · ${totalCaisCount} ${totalCaisCount === 1 ? 'contêiner aguardando' : 'contêineres aguardando'}</div>
      </article>

      <article class="dash-kpi-card">
        <div class="dk-head">
          <span class="dk-label">Ticket Médio / Tonelada</span>
          <span class="dk-marker marker-sage" aria-hidden="true"></span>
        </div>
        <div class="dk-val">${escHtml(fmtBrl(dash.ticketMedioPorTonelada))} / t</div>
        <div class="dk-sub"><span class="text-sage" style="font-weight:600">Saldo livre: ${escHtml(fmtTon(res.capacidadeLivreFrota || 0))}</span> · ${escHtml(fmtBrl((dash.ticketMedioPorTonelada || 0) / 1000))}/kg</div>
      </article>
    </section>

    <!-- Corpo em 2 Zonas Amplas: Analítica Esquerda + Trilho de Escopo (400px) -->
    <section class="dash-2zone">
      <div class="dash-main-col">
        <div class="dash-charts-row">
          <article class="dash-panel-card dash-chart-card">
            <div class="dash-panel-head">
              <div>
                <h2 class="dash-panel-title">Distribuição por Toneladas</h2>
                <p class="dash-panel-sub">Participação volumétrica por material no escopo ativo</p>
              </div>
              <span class="dash-mono-pill">${escHtml(scopeLabel)}</span>
            </div>
            <div class="donut-wrap">
              <div class="donut-svg-box">${renderDonutChartSvg(mats, dash.toneladasTotaisEscopo || 0, toneMap)}</div>
              <div class="donut-legend">
                ${mats.length ? mats.slice(0, 6).map((m, idx) => `
                  <div class="donut-legend-row">
                    <span class="donut-swatch" style="background:${escHtml(toneMap.get(m.codigoCommodity) || getMonoTone(idx))}"></span>
                    <span class="donut-legend-name" title="${escHtml(m.nomeMaterial)}">${escHtml(m.nomeMaterial)}</span>
                    <span class="donut-legend-pct">${escHtml(fmtPct(m.percentualVolume))}</span>
                    <span class="donut-legend-ton">${escHtml(fmtTonShort(m.toneladas))}</span>
                  </div>
                `).join('') : `<span class="text-muted" style="font-size:13px">Nenhuma carga neste escopo.</span>`}
              </div>
            </div>
          </article>

          <article class="dash-panel-card dash-chart-card">
            <div class="dash-panel-head">
              <div>
                <h2 class="dash-panel-title">Valor Monetário por Material</h2>
                <p class="dash-panel-sub">Valuation estimado em R$ (escala proporcional)</p>
              </div>
              <span class="dash-mono-pill">R$ BRL</span>
            </div>
            <div class="bar-chart-wrap">
              ${mats.length ? renderBarChartSvg(mats) : `<div style="padding:28px;text-align:center;color:var(--text-muted);font-size:13.5px">Sem dados monetários para este escopo.</div>`}
            </div>
          </article>
        </div>

        <article class="dash-panel-card">
          <div class="dash-panel-head">
            <div>
              <h2 class="dash-panel-title">Detalhamento por Tipo de Carga</h2>
              <p class="dash-panel-sub">Pesos consolidados, cotação unitária e localização atual das cargas</p>
            </div>
            <span class="dash-mono-pill">Escopo: ${escHtml(scopeLabel)}</span>
          </div>
          <div class="dash-table-wrap">
            <table class="dash-table">
              <thead>
                <tr>
                  <th>Material</th>
                  <th class="col-right">Cotação (R$/t)</th>
                  <th class="col-right">Toneladas</th>
                  <th class="col-right">Valor Total</th>
                  <th>Local</th>
                </tr>
              </thead>
              <tbody>
                ${mats.length ? mats.map((m, idx) => {
                  const tone = toneMap.get(m.codigoCommodity) || getMonoTone(idx);
                  const barPct = Math.max(6, Math.round((Number(m.toneladas) / maxTon) * 100));
                  const noQuote = isSemCotacaoApi(m);
                  const isManual = hasPrecoManual(m);
                  return `<tr>
                    <td>
                      <div class="mat-name-cell">
                        <span class="mat-color-bar" style="background:${escHtml(tone)}"></span>
                        <div class="mat-name-stack">
                          <div class="mat-name-top">
                            <span>${escHtml(m.nomeMaterial)}</span>
                            ${m.possuiPerigosa ? `<span class="badge-imo-subtle">${renderHazardDiamondSvg(11)} IMO</span>` : ''}
                          </div>
                          <div class="mat-progress-bg"><div class="mat-progress-fg" style="width:${barPct}%;background:${escHtml(tone)}"></div></div>
                        </div>
                      </div>
                    </td>
                    <td class="col-right" style="color:var(--text-secondary);font-weight:600">${noQuote ? '<span class="pill" style="height:22px;font-size:10px">Sem cotação API</span>' : `R$ ${Math.round(m.precoPorTonelada || 0).toLocaleString('pt-BR')}/t${isManual ? ' <span style="font-size:10px;color:var(--text-muted)">(manual)</span>' : ''}`}</td>
                    <td class="col-right" style="font-weight:600">${escHtml(fmtTon(m.toneladas))}</td>
                    <td class="col-right col-val-bold" title="${noQuote ? 'Sem cotação automática pela API' : escHtml(fmtBrl(m.valorTotalBrl))}">${noQuote ? '<span style="color:var(--text-muted);font-size:12px;font-weight:600">Sem cotação API</span>' : escHtml(fmtBrlCompact(m.valorTotalBrl))}</td>
                    <td>${renderLocalBadges(m.locaisFormatado)}</td>
                  </tr>`;
                }).join('') : `<tr><td colspan="5" style="text-align:center;color:var(--text-muted);padding:32px;font-size:14px">Nenhuma carga registrada neste escopo.</td></tr>`}
              </tbody>
            </table>
          </div>
        </article>

        <article class="dash-panel-card">
          <div class="dash-panel-head">
            <div>
              <h2 class="dash-panel-title">Cotações API · Apenas Materiais Cadastrados</h2>
              <p class="dash-panel-sub">Consulta sob demanda restrita aos ${cotacoes.length} tipos de carga ativos no pátio e porões</p>
            </div>
            <span class="dash-mono-pill pill-sage">Sincronizado · Sem itens extras</span>
          </div>

          <div class="dash-quotes-body">
            ${cotacoes.length ? `<div class="dash-quotes-grid">
              ${cotacoes.map((q, idx) => {
                const m = mats.find((item) => item.codigoCommodity === q.codigoCommodity);
                const tone = toneMap.get(q.codigoCommodity) || getMonoTone(idx);
                const metaStr = m ? `${fmtTon(m.toneladas)} · ${m.locaisFormatado}` : (q.fonteApi || 'Referência ativa');
                const noQuote = isSemCotacaoApi(q);
                return `<div class="quote-card" style="--q-color:${escHtml(tone)}">
                  <strong>${escHtml(q.nomeExibicao)}</strong>
                  <div class="qc-meta" title="${escHtml(metaStr)}">${escHtml(metaStr)}</div>
                  <div class="qc-prices">
                    ${noQuote
                      ? `<span class="qc-ton" style="color:var(--text-muted);font-size:12.5px">Sem cotação API</span>`
                      : `<span class="qc-ton">R$ ${Math.round(q.precoPorToneladaBrl || 0).toLocaleString('pt-BR')}/t</span>
                         <span class="qc-kg">${escHtml(fmtBrl(q.precoPorQuiloBrl))}/kg</span>`
                    }
                  </div>
                </div>`;
              }).join('')}
            </div>` : `<div style="text-align:center;color:var(--text-muted);padding:24px;font-size:13.5px">Cadastre uma carga para exibir cotações sincronizadas.</div>`}
          </div>
        </article>
      </div>

      <aside class="dash-scope-rail" aria-label="Filtrar por Escopo">
        <div class="vessel-rail-top">
          <div class="vessel-rail-head">
            <h2 class="vessel-rail-title">Filtrar por Escopo</h2>
            ${isFiltered
              ? `<button type="button" class="btn btn-graphite btn-sm" id="btn-scope-reset">Ver Todos</button>`
              : `<span class="dash-mono-pill">Todos ativos</span>`
            }
          </div>
          <div class="vessel-rail-hint">Clique para isolar · clique novamente para ver Todos</div>
        </div>

        <div class="cais-pinned-zone">
          ${renderCaisScopeCard(dash.cardCaisFixo)}
        </div>

        <div class="vessel-rail-scroll-head">
          <span>NAVIOS ATRACADOS (ORDEM NUMÉRICA · ROLÁVEL)</span>
          <span>↕</span>
        </div>

        <div class="vessel-rail-scroll">
          ${(dash.cardsNaviosOrdenados || []).map((c) => renderVesselScopeCard(c, navioMap.get(String(c.idEscopo).toUpperCase()))).join('')}
          <a class="scope-card scope-card-add" href="./cadastro-navio.html">
            <div class="scope-card-stripe" style="background:#52525B"></div>
            <div class="scope-card-body">
              <div class="scope-card-toprow">
                <span class="scope-card-title" style="color:var(--text-secondary)">NAV-${nextSeq} · Berço 0${nextSeq}</span>
                <span class="scope-badge-berco">+ Cadastrar</span>
              </div>
              <div class="scope-card-sub">Berço livre pronto para nova atracação</div>
            </div>
          </a>
        </div>
      </aside>
    </section>
  `;

  root.querySelectorAll('[data-scope-id]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const clicked = String(btn.dataset.scopeId || '').toUpperCase();
      currentEscopo = currentEscopo === clicked ? 'TODOS' : clicked;
      await reloadDashboard();
    });
  });

  document.getElementById('btn-scope-reset')?.addEventListener('click', async () => {
    currentEscopo = 'TODOS';
    await reloadDashboard();
  });

  document.getElementById('btn-dash-refresh')?.addEventListener('click', async () => {
    await reloadDashboard(true);
  });
}

async function reloadDashboard(notify = false) {
  try {
    const [estado, dash] = await Promise.all([
      api.getEstado(),
      api.getDashboard(currentEscopo),
    ]);
    render(estado, dash);
    if (notify) showToast('Dashboard e cotações sincronizados!', 'success');
  } catch (err) {
    showToast(err.message || 'Erro ao atualizar dashboard.', 'error');
  }
}

async function init() {
  const ctx = await requireAuth();
  if (!ctx) return;
  const dash = await api.getDashboard(currentEscopo);
  render(ctx.estado, dash);
}

init();
