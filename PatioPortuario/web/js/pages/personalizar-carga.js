/* ==================== TELA 08: PERSONALIZAÇÃO DO CONTÊINER (V3 — COTAÇÃO API + PREÇO MANUAL) ==================== */

import { api } from '../core/api.js';
import { requireAuth } from '../core/guard.js';
import {
  COMMODITY_DEFAULTS,
  CONTAINER_PALETTE,
  escHtml,
  fmtBrl,
  fmtNum,
  fmtTon,
  inferCommodityFromText,
  matchCommodityCode,
} from '../core/formatters.js';
import { mountShell } from '../components/shell.js';
import { renderContainerSvg, renderHazardDiamondSvg } from '../components/ship-svg.js';
import { showToast } from '../components/toast.js';

let currentEstado = null;
let selectedCargaId = new URLSearchParams(window.location.search).get('carga') || '';
let draft = null;

function initDraft(carga) {
  const pm = Number(carga.precoManualTonelada);
  draft = {
    idCarga: carga.idCarga,
    descricaoCarga: carga.descricaoCarga,
    pesoCarga: Number(carga.pesoCarga),
    pesoOriginal: Number(carga.pesoCarga),
    perigosa: Boolean(carga.perigosa),
    corHex: carga.corHex || '#1E293B',
    etiqueta: carga.etiqueta || carga.descricaoCarga,
    precoManualTonelada: Number.isFinite(pm) && pm > 0 ? String(pm) : '',
  };
}

function resolveDraftQuote(estado, d) {
  const code = inferCommodityFromText(d.descricaoCarga);
  const rawManual = String(d.precoManualTonelada ?? '').trim();
  const manualNum = rawManual !== '' ? Number(rawManual) : NaN;
  const hasManual = Number.isFinite(manualNum) && manualNum > 0;

  if (!code) {
    return {
      recognized: false,
      source: hasManual ? 'manual' : 'none',
      priceTon: hasManual ? manualNum : 0,
    };
  }

  const fromApi = (estado?.cotacoes || []).find(
    (q) => matchCommodityCode(q.codigoCommodity, code) && Number(q.precoPorToneladaBrl) > 0,
  );
  const apiPrice = fromApi
    ? Number(fromApi.precoPorToneladaBrl)
    : (COMMODITY_DEFAULTS[code]?.precoTon || 0);

  return {
    recognized: true,
    commodityName: COMMODITY_DEFAULTS[code]?.nome || code,
    source: hasManual ? 'manual' : 'api',
    priceTon: hasManual ? manualNum : apiPrice,
  };
}

function updateLivePreview() {
  const stage = document.getElementById('pers-box-stage');
  if (stage) {
    stage.innerHTML = renderContainerSvg(draft, { width: 320, height: 126 });
  }

  const stack = document.getElementById('pers-mini-deck');
  if (stack) {
    const sample = { idCarga: 'CX-1002', corHex: '#1E293B', perigosa: true, pesoCarga: 800 };
    stack.innerHTML = [sample, sample, sample, draft]
      .map((c) => renderContainerSvg(c, { width: 102, height: 74, subtitle: '' }))
      .join('');
  }

  const diff = +(Number(draft.pesoCarga) - draft.pesoOriginal).toFixed(2);
  const diffPill = document.getElementById('pers-weight-diff');
  if (diffPill) {
    const sign = diff > 0 ? '+' : '';
    diffPill.textContent = `Original: ${fmtTon(draft.pesoOriginal)} (${sign}${fmtNum(diff)} t)`;
  }

  const quote = resolveDraftQuote(currentEstado, draft);
  const warnBox = document.getElementById('pers-no-quote-warning');
  const manualWrap = document.getElementById('pers-manual-price-wrap');
  if (warnBox) {
    warnBox.style.display = quote.recognized ? 'none' : 'block';
  }
  if (manualWrap) {
    manualWrap.style.borderColor = !quote.recognized ? '#18181B' : 'var(--border)';
    manualWrap.style.background = !quote.recognized ? '#FAFAFA' : 'var(--bg-subtle)';
    manualWrap.style.boxShadow = !quote.recognized ? 'inset 3px 0 0 #F5C518' : 'none';
  }

  const valEl = document.getElementById('pers-api-recalc');
  if (valEl) {
    const peso = Number(draft.pesoCarga) || 0;
    const novoVal = peso * quote.priceTon;
    if (quote.source === 'api') {
      valEl.style.background = '';
      valEl.style.borderColor = '';
      valEl.innerHTML = `
        <div class="api-calc-rate">RECÁLCULO AUTOMÁTICO VIA API (${escHtml(quote.commodityName)})</div>
        <div class="api-calc-total">Valor atualizado: ${escHtml(fmtBrl(novoVal))}</div>
        <div class="api-calc-note">Cotação API (${escHtml(fmtBrl(quote.priceTon))}/t · ${escHtml(fmtBrl(quote.priceTon / 1000))}/kg) · Permitido apenas no pátio de espera.</div>
      `;
    } else if (quote.source === 'manual') {
      valEl.style.background = '';
      valEl.style.borderColor = '';
      valEl.innerHTML = `
        <div class="api-calc-rate">VALORIZAÇÃO POR PREÇO MANUAL</div>
        <div class="api-calc-total">Valor atualizado: ${escHtml(fmtBrl(novoVal))}</div>
        <div class="api-calc-note">Preço manual informado (${escHtml(fmtBrl(quote.priceTon))}/t · ${escHtml(fmtBrl(quote.priceTon / 1000))}/kg).</div>
      `;
    } else {
      valEl.style.background = 'var(--bg-subtle)';
      valEl.style.borderColor = 'var(--border-strong)';
      valEl.innerHTML = `
        <div class="api-calc-rate">SEM COTAÇÃO AUTOMÁTICA (API)</div>
        <div class="api-calc-total">Valor atualizado: Sem cotação API</div>
        <div class="api-calc-note">Item fora do catálogo de commodities · defina um preço unitário manual (R$/t) ao lado se desejar valorizar.</div>
      `;
    }
  }
}

function render(estado) {
  currentEstado = estado;
  mountShell({ activePage: 'personalizar-carga', estado });
  const root = document.getElementById('page-root');
  const patio = estado.cargasPatio || [];

  if (!patio.length) {
    root.innerHTML = `<div class="page-header">
        <div>
          <h1 class="page-title">Personalização do contêiner</h1>
          <p class="page-subtitle">Apenas contêineres no pátio de espera podem ser editados</p>
        </div>
      </div>
      <div class="empty-state">
        <strong>Nenhum contêiner no pátio de espera</strong>
        <span>Descarregue uma carga do convés ou cadastre um novo contêiner para personalizar.</span>
        <div style="margin-top:14px"><a class="btn btn-primary" href="./cadastro-carga.html">+ Cadastrar carga</a></div>
      </div>`;
    return;
  }

  const carga = patio.find((c) => c.idCarga === selectedCargaId) || patio[0];
  selectedCargaId = carga.idCarga;
  if (!draft || draft.idCarga !== carga.idCarga) {
    initDraft(carga);
  }

  root.innerHTML = `
    <div class="page-header">
      <div>
        <h1 class="page-title">Personalização do contêiner</h1>
        <p class="page-subtitle">Ajuste cor industrial, peso no pátio, classificação IMO, etiqueta e preço manual de ${escHtml(carga.idCarga)}</p>
      </div>
      <div class="page-header-actions">
        <select id="sel-pers-carga" class="form-select" style="width:270px;height:36px;font-size:12px">
          ${patio.map((c) => `<option value="${escHtml(c.idCarga)}" ${c.idCarga === carga.idCarga ? 'selected' : ''}>${escHtml(c.idCarga)} · ${escHtml(c.descricaoCarga)} (${escHtml(fmtTon(c.pesoCarga))})</option>`).join('')}
        </select>
      </div>
    </div>

    <div class="split-2col-equal">
      <section class="card panel-pad form-stack">
        <div class="section-eyebrow">PRÉVIA DO CONTÊINER ${escHtml(carga.idCarga)}</div>
        <div class="container-stage-box" id="pers-box-stage"></div>
        <div class="api-calc-box" id="pers-api-recalc"></div>
        <div class="section-eyebrow" style="margin-top:6px">COMO APARECE NA PILHA DO CONVÉS</div>
        <div class="mini-deck-demo" id="pers-mini-deck"></div>
      </section>

      <form id="form-pers-carga" class="card-surface panel-pad form-stack">
        <div class="section-eyebrow">COR INDUSTRIAL DO CONTÊINER</div>
        <div class="swatch-grid">
          ${CONTAINER_PALETTE.map((c) => `
            <button type="button" class="swatch-item${c.hex === draft.corHex ? ' active' : ''}" data-pers-box-hex="${c.hex}">
              <span class="swatch-ring"><span class="swatch-circle" style="background:${c.hex}"></span></span>
              <span class="swatch-name">${c.name}</span>
            </button>
          `).join('')}
        </div>

        <div class="sidebar-divider"></div>

        <div class="section-eyebrow">AJUSTE DE PESO NO PÁTIO (TONELADAS)</div>
        <div style="display:flex;align-items:center;gap:10px;flex-wrap:wrap">
          <input id="pers-peso" class="form-input mono-lg" type="number" min="0.1" step="0.01" required value="${draft.pesoCarga}" style="max-width:220px" />
          <span class="pill" id="pers-weight-diff"></span>
        </div>
        <span class="form-hint">Permitido apenas enquanto a carga estiver no pátio de espera.</span>

        <div class="sidebar-divider"></div>

        <div class="section-eyebrow">MARCAÇÃO DE SEGURANÇA (IMO / HAZMAT)</div>
        <div class="mode-grid-2">
          <button type="button" class="mode-card${!draft.perigosa ? ' active-blue' : ''}" id="btn-pers-comum">
            <div><strong>Carga Comum</strong><span>Sem losango IMO</span></div>
          </button>
          <button type="button" class="mode-card${draft.perigosa ? ' active-imo' : ''}" id="btn-pers-imo">
            ${renderHazardDiamondSvg(16)}
            <div><strong>Perigosa (IMO)</strong><span>Faixa + losango lateral</span></div>
          </button>
        </div>

        <div class="form-field">
          <label class="form-label" for="pers-desc">Descrição da carga</label>
          <input id="pers-desc" class="form-input" type="text" required value="${escHtml(draft.descricaoCarga)}" />
        </div>

        <div id="pers-no-quote-warning" class="inline-alert no-quote-alert" style="display:none">
          <strong>Sem cotação automática (API) — item fora do catálogo de commodities</strong>
          <div style="font-size:11px;margin-top:3px">Defina um preço unitário manual (R$/t) abaixo ou deixe vazio para manter como <em>Sem cotação API</em>.</div>
        </div>

        <div id="pers-manual-price-wrap" style="padding:12px 14px;border:1px solid var(--border);border-radius:9px;background:var(--bg-subtle)">
          <div class="form-field">
            <label class="form-label" for="pers-preco-manual">Preço unitário manual (R$/t) <span style="font-weight:500;color:var(--text-muted)">(opcional)</span></label>
            <input id="pers-preco-manual" class="form-input mono" type="number" min="0" step="0.01" value="${escHtml(draft.precoManualTonelada)}" placeholder="Vazio = cotação automática da API (quando disponível)" />
          </div>
        </div>

        <div class="form-field">
          <label class="form-label" for="pers-etiqueta">Etiqueta de identificação</label>
          <input id="pers-etiqueta" class="form-input" type="text" value="${escHtml(draft.etiqueta)}" />
        </div>

        <div style="display:flex;gap:10px;margin-top:8px">
          <button type="submit" class="btn btn-primary btn-lg" style="flex:1" id="btn-save-pers-carga">
            Salvar personalização de ${escHtml(carga.idCarga)}
          </button>
          <a class="btn btn-secondary btn-lg" href="./patio.html">Cancelar</a>
        </div>
      </form>
    </div>
  `;

  updateLivePreview();

  document.getElementById('sel-pers-carga')?.addEventListener('change', (e) => {
    selectedCargaId = e.target.value;
    draft = null;
    render(currentEstado);
  });

  root.querySelectorAll('[data-pers-box-hex]').forEach((btn) => {
    btn.addEventListener('click', () => {
      draft.corHex = btn.dataset.persBoxHex;
      root.querySelectorAll('[data-pers-box-hex]').forEach((b) => b.classList.toggle('active', b === btn));
      updateLivePreview();
    });
  });

  document.getElementById('pers-peso')?.addEventListener('input', (e) => {
    draft.pesoCarga = Number(e.target.value) || 0;
    updateLivePreview();
  });
  document.getElementById('pers-desc')?.addEventListener('input', (e) => {
    draft.descricaoCarga = e.target.value;
    updateLivePreview();
  });
  document.getElementById('pers-preco-manual')?.addEventListener('input', (e) => {
    draft.precoManualTonelada = e.target.value;
    updateLivePreview();
  });
  document.getElementById('pers-etiqueta')?.addEventListener('input', (e) => {
    draft.etiqueta = e.target.value;
  });

  document.getElementById('btn-pers-comum')?.addEventListener('click', () => {
    draft.perigosa = false;
    render(currentEstado);
  });
  document.getElementById('btn-pers-imo')?.addEventListener('click', () => {
    draft.perigosa = true;
    render(currentEstado);
  });

  document.getElementById('form-pers-carga')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const btn = document.getElementById('btn-save-pers-carga');
    btn.disabled = true;
    const rawManual = String(draft.precoManualTonelada ?? '').trim();
    const precoManualTonelada = rawManual !== '' && Number(rawManual) > 0 ? Number(rawManual) : null;
    try {
      const resp = await api.personalizarCarga(carga.idCarga, {
        corHex: draft.corHex,
        etiqueta: draft.etiqueta.trim(),
        pesoCarga: Number(draft.pesoCarga),
        perigosa: draft.perigosa,
        descricaoCarga: draft.descricaoCarga.trim(),
        precoManualTonelada,
      });
      showToast(resp.mensagem || 'Contêiner atualizado!', 'success');
      draft = null;
      render(resp.estado || await api.getEstado());
    } catch (err) {
      showToast(err.message || 'Erro ao salvar personalização.', 'error');
      btn.disabled = false;
    }
  });
}

async function init() {
  const ctx = await requireAuth();
  if (!ctx) return;
  render(ctx.estado);
}

init();
