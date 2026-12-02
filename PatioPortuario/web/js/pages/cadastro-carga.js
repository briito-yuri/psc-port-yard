/* ==================== TELA 07: CADASTRO DE CARGA (V3 — COTAÇÃO API + PREÇO MANUAL) ==================== */

import { api } from '../core/api.js';
import { requireAuth } from '../core/guard.js';
import {
  COMMODITY_DEFAULTS,
  CONTAINER_PALETTE,
  escHtml,
  fmtBrl,
  fmtNum,
  fmtTon,
  getContainerName,
  inferCommodityFromText,
  matchCommodityCode,
} from '../core/formatters.js';
import { mountShell } from '../components/shell.js';
import { renderContainerSvg, renderHazardDiamondSvg } from '../components/ship-svg.js';
import { showToast } from '../components/toast.js';

let currentEstado = null;
let formState = {
  descricaoCarga: 'Fertilizante químico granulado',
  pesoCarga: 95,
  perigosa: true,
  corHex: '#7C2D2B',
  etiqueta: 'Fertilizante IMO · Lote 07',
  precoManualTonelada: '',
};

function getNextCargaId(estado) {
  const all = [
    ...(estado.cargasPatio || []),
    ...(estado.navios || []).flatMap((n) => n.cargas || []),
  ];
  const maxNum = all.reduce((mx, c) => {
    const m = String(c.idCarga || '').match(/(\d+)$/);
    return m ? Math.max(mx, Number(m[1])) : mx;
  }, 1006);
  return `CX-${maxNum + 1}`;
}

function resolveQuoteInfo(estado, desc, manualInput) {
  const code = inferCommodityFromText(desc);
  const manualNum = manualInput !== '' && manualInput !== null && manualInput !== undefined
    ? Number(manualInput)
    : NaN;
  const hasManual = Number.isFinite(manualNum) && manualNum > 0;

  if (!code) {
    return {
      recognized: false,
      code: null,
      hasManual,
      priceTon: hasManual ? manualNum : 0,
      source: hasManual ? 'manual' : 'none',
    };
  }

  const fromApi = (estado.cotacoes || []).find(
    (q) => matchCommodityCode(q.codigoCommodity, code) && Number(q.precoPorToneladaBrl) > 0,
  );
  const apiPrice = fromApi
    ? Number(fromApi.precoPorToneladaBrl)
    : (COMMODITY_DEFAULTS[code]?.precoTon || 0);

  return {
    recognized: true,
    code,
    commodityName: COMMODITY_DEFAULTS[code]?.nome || code,
    hasManual,
    priceTon: hasManual ? manualNum : apiPrice,
    apiPrice,
    source: hasManual ? 'manual' : 'api',
  };
}

function updateLivePreview(estado, nextId) {
  const peso = Math.max(0, Number(formState.pesoCarga) || 0);
  const quote = resolveQuoteInfo(estado, formState.descricaoCarga, formState.precoManualTonelada);
  const priceTon = quote.priceTon;
  const priceKg = priceTon / 1000;
  const valorTotal = peso * priceTon;

  const stage = document.getElementById('live-container-stage');
  if (stage) {
    stage.innerHTML = renderContainerSvg({
      idCarga: nextId,
      pesoCarga: peso,
      perigosa: formState.perigosa,
      corHex: formState.corHex,
    }, { width: 320, height: 126 });
  }

  const warnBox = document.getElementById('no-quote-warning');
  const manualFieldWrap = document.getElementById('manual-price-wrap');
  const calcBox = document.getElementById('calc-api-box');
  const rateEl = document.getElementById('calc-api-rate');
  const totEl = document.getElementById('calc-api-total');
  const noteEl = document.getElementById('calc-api-note');

  if (warnBox) {
    warnBox.style.display = quote.recognized ? 'none' : 'block';
  }
  if (manualFieldWrap) {
    manualFieldWrap.style.borderColor = !quote.recognized ? '#18181B' : 'var(--border)';
    manualFieldWrap.style.background = !quote.recognized ? '#FAFAFA' : 'var(--bg-subtle)';
    manualFieldWrap.style.boxShadow = !quote.recognized ? 'inset 3px 0 0 #F5C518' : 'none';
  }

  if (quote.source === 'api') {
    if (calcBox) {
      calcBox.style.background = '';
      calcBox.style.borderColor = '';
    }
    if (rateEl) rateEl.textContent = `Cotação API (${quote.commodityName}): ${fmtBrl(priceTon)} / t  (${fmtBrl(priceKg)} / kg)`;
    if (totEl) totEl.textContent = `Valor total da carga (${fmtTon(peso)}):  ${fmtBrl(valorTotal)}`;
    if (noteEl) noteEl.textContent = 'Atualizado em tempo real ao digitar peso ou categoria.';
  } else if (quote.source === 'manual') {
    if (calcBox) {
      calcBox.style.background = '';
      calcBox.style.borderColor = '';
    }
    if (rateEl) rateEl.textContent = `Preço unitário manual: ${fmtBrl(priceTon)} / t  (${fmtBrl(priceKg)} / kg)`;
    if (totEl) totEl.textContent = `Valor total estimado (${fmtTon(peso)}):  ${fmtBrl(valorTotal)}`;
    if (noteEl) noteEl.textContent = quote.recognized
      ? 'Preço manual informado sobrescrevendo temporariamente a cotação automática.'
      : 'Item fora do catálogo de commodities · usando preço unitário manual informado.';
  } else {
    if (calcBox) {
      calcBox.style.background = 'var(--bg-subtle)';
      calcBox.style.borderColor = 'var(--border-strong)';
    }
    if (rateEl) rateEl.textContent = 'Sem cotação automática (API)';
    if (totEl) totEl.textContent = 'Valor total: Sem cotação API';
    if (noteEl) noteEl.textContent = 'Nenhuma commodity reconhecida — informe um preço manual (R$/t) acima ou salve sem cotação.';
  }

  const titleEl = document.getElementById('preview-cargo-title');
  if (titleEl) titleEl.textContent = formState.descricaoCarga || 'Nova carga';

  const subEl = document.getElementById('preview-cargo-sub');
  if (subEl) {
    subEl.textContent = `${getContainerName(formState.corHex)} (${formState.corHex}) · ${formState.perigosa ? 'Losango IMO estampado na lateral' : 'Carga comum sem marcação IMO'}`;
  }

  const eligSlot = document.getElementById('live-eligibility-list');
  if (eligSlot) {
    const navios = estado.navios || [];
    eligSlot.innerHTML = navios.length ? navios.map((n) => {
      const sum = +(Number(n.pesoAtual) + peso).toFixed(2);
      const ok = sum <= Number(n.limiteSeguro) + 0.001;
      const diff = +(Math.abs(Number(n.limiteSeguro) - sum)).toFixed(2);
      return `<div class="inline-alert ${ok ? 'success' : 'error'}" style="padding:12px 14px">
        <div style="display:flex;align-items:center;justify-content:space-between;gap:8px;margin-bottom:6px">
          <span style="display:inline-flex;align-items:center;gap:8px;font-weight:700;color:var(--text-primary)">
            <span class="dot dot-md" style="background:${escHtml(n.corCascoHex)}"></span>
            ${escHtml(n.idNavio)} · ${escHtml(n.nome)}
          </span>
          <span class="pill ${ok ? 'pill-success' : 'pill-danger'}">${ok ? 'APROVADO' : 'BLOQUEADO'}</span>
        </div>
        <div class="mono" style="font-size:11px">
          ${escHtml(fmtNum(n.pesoAtual))} + ${escHtml(fmtNum(peso))} = ${escHtml(fmtNum(sum))} t ${ok ? '≤' : '>'} ${escHtml(fmtNum(n.limiteSeguro))} t (${ok ? `sobram ${escHtml(fmtTon(diff))} livres` : `excede ${escHtml(fmtTon(diff))}`})
        </div>
      </div>`;
    }).join('') : `<div class="inline-alert">Nenhum navio atracado para validar elegibilidade.</div>`;
  }

  const footEl = document.getElementById('preview-yard-total');
  if (footEl) {
    const curPatio = Number(estado.resumoTerminal?.toneladasPatio) || 0;
    footEl.textContent = `Peso total no pátio após cadastro: ${fmtNum(curPatio)} + ${fmtNum(peso)} = ${fmtTon(curPatio + peso)}`;
  }
}

function render(estado) {
  currentEstado = estado;
  mountShell({ activePage: 'cadastro-carga', estado });
  const nextId = getNextCargaId(estado);
  const root = document.getElementById('page-root');

  root.innerHTML = `
    <div class="page-header">
      <div>
        <h1 class="page-title">Cadastrar nova carga</h1>
        <p class="page-subtitle">Registre um novo contêiner no pátio de espera com cotação automática pela API, preço manual opcional e checagem de margem 90%</p>
      </div>
      <span class="pill pill-accent">ID AUTOMÁTICO: ${escHtml(nextId)}</span>
    </div>

    <div class="split-2col">
      <form id="form-new-cargo" class="card-surface panel-pad form-stack">
        <div class="form-field">
          <label class="form-label" for="cargo-desc">Descrição da carga / material</label>
          <input id="cargo-desc" class="form-input" type="text" required value="${escHtml(formState.descricaoCarga)}" placeholder="Ex.: Soja granel, Minério de ferro, Arroz, Café…" />
        </div>

        <div class="form-row-2">
          <div class="form-field">
            <label class="form-label" for="cargo-peso">Peso (toneladas)</label>
            <input id="cargo-peso" class="form-input mono-lg" type="number" min="0.1" step="0.01" required value="${formState.pesoCarga}" />
          </div>
          <div class="form-field">
            <label class="form-label" for="cargo-etiqueta">Etiqueta operacional</label>
            <input id="cargo-etiqueta" class="form-input" type="text" value="${escHtml(formState.etiqueta)}" placeholder="Opcional" />
          </div>
        </div>

        <div class="form-field">
          <span class="section-eyebrow">CLASSIFICAÇÃO DE SEGURANÇA (IMO)</span>
          <div class="mode-grid-2" style="margin-top:4px">
            <button type="button" class="mode-card${!formState.perigosa ? ' active-blue' : ''}" id="btn-mode-comum">
              <div><strong>Carga Comum</strong><span>Sem losango IMO</span></div>
            </button>
            <button type="button" class="mode-card${formState.perigosa ? ' active-imo' : ''}" id="btn-mode-imo">
              ${renderHazardDiamondSvg(16)}
              <div><strong>Perigosa (IMO)</strong><span>Faixa + losango lateral</span></div>
            </button>
          </div>
        </div>

        <div class="form-field">
          <span class="section-eyebrow">COR INDUSTRIAL DO CONTÊINER</span>
          <span class="form-hint">Define a pintura metálica do contêiner no pátio e no convés:</span>
          <div class="swatch-grid" style="margin-top:6px">
            ${CONTAINER_PALETTE.map((c) => `
              <button type="button" class="swatch-item${c.hex === formState.corHex ? ' active' : ''}" data-box-hex="${c.hex}">
                <span class="swatch-ring"><span class="swatch-circle" style="background:${c.hex}"></span></span>
                <span class="swatch-name">${c.name}</span>
              </button>
            `).join('')}
          </div>
        </div>

        <div class="sidebar-divider"></div>

        <div class="section-eyebrow">COTAÇÃO VIA API (COMMODITIES) &amp; PREÇO MANUAL</div>

        <div id="no-quote-warning" class="inline-alert no-quote-alert" style="display:none">
          <strong>Sem cotação automática (API) — item fora do catálogo de commodities</strong>
          <div style="font-size:11px;margin-top:3px">Informe um preço unitário manual (R$/t) abaixo se desejar valorizar esta carga, ou deixe em branco para manter como <em>Sem cotação API</em>.</div>
        </div>

        <div id="manual-price-wrap" style="padding:12px 14px;border:1px solid var(--border);border-radius:9px;background:var(--bg-subtle);transition:border-color 0.14s ease">
          <div class="form-field">
            <label class="form-label" for="cargo-preco-manual">Preço unitário manual (R$/t) <span style="font-weight:500;color:var(--text-muted)">(opcional)</span></label>
            <input id="cargo-preco-manual" class="form-input mono" type="number" min="0" step="0.01" value="${escHtml(formState.precoManualTonelada)}" placeholder="Deixe vazio para usar cotação automática da API" />
          </div>
        </div>

        <div class="api-calc-box" id="calc-api-box">
          <div class="api-calc-rate" id="calc-api-rate"></div>
          <div class="api-calc-total" id="calc-api-total"></div>
          <div class="api-calc-note" id="calc-api-note"></div>
        </div>

        <button type="submit" class="btn btn-primary btn-lg btn-block" id="btn-save-cargo">
          + Cadastrar ${escHtml(nextId)} no pátio
        </button>
      </form>

      <section class="card panel-pad form-stack">
        <div class="section-eyebrow">PRÉVIA DO CONTÊINER CORRUGADO</div>
        <div class="container-stage-box" id="live-container-stage"></div>
        <div>
          <h2 id="preview-cargo-title" style="margin:0;font-size:18px;font-weight:700"></h2>
          <p id="preview-cargo-sub" class="page-subtitle"></p>
        </div>

        <div class="sidebar-divider"></div>
        <div class="section-eyebrow">VERIFICAÇÃO AUTOMÁTICA DE ELEGIBILIDADE (REGRA 90%)</div>
        <div class="form-stack" id="live-eligibility-list"></div>

        <div class="mono" id="preview-yard-total" style="font-size:11.5px;color:var(--text-secondary);padding-top:4px"></div>
      </section>
    </div>
  `;

  updateLivePreview(estado, nextId);

  document.getElementById('cargo-desc')?.addEventListener('input', (e) => {
    formState.descricaoCarga = e.target.value;
    updateLivePreview(estado, nextId);
  });
  document.getElementById('cargo-peso')?.addEventListener('input', (e) => {
    formState.pesoCarga = Number(e.target.value) || 0;
    updateLivePreview(estado, nextId);
  });
  document.getElementById('cargo-etiqueta')?.addEventListener('input', (e) => {
    formState.etiqueta = e.target.value;
  });
  document.getElementById('cargo-preco-manual')?.addEventListener('input', (e) => {
    formState.precoManualTonelada = e.target.value;
    updateLivePreview(estado, nextId);
  });

  document.getElementById('btn-mode-comum')?.addEventListener('click', () => {
    formState.perigosa = false;
    render(currentEstado);
  });
  document.getElementById('btn-mode-imo')?.addEventListener('click', () => {
    formState.perigosa = true;
    render(currentEstado);
  });

  root.querySelectorAll('[data-box-hex]').forEach((btn) => {
    btn.addEventListener('click', () => {
      formState.corHex = btn.dataset.boxHex;
      root.querySelectorAll('[data-box-hex]').forEach((b) => b.classList.toggle('active', b === btn));
      updateLivePreview(estado, nextId);
    });
  });

  document.getElementById('form-new-cargo')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const btn = document.getElementById('btn-save-cargo');
    btn.disabled = true;
    const rawManual = String(formState.precoManualTonelada ?? '').trim();
    const precoManualTonelada = rawManual !== '' && Number(rawManual) > 0 ? Number(rawManual) : null;
    try {
      const resp = await api.cadastrarCarga({
        descricaoCarga: formState.descricaoCarga.trim(),
        pesoCarga: Number(formState.pesoCarga),
        perigosa: formState.perigosa,
        corHex: formState.corHex,
        etiqueta: formState.etiqueta.trim(),
        precoManualTonelada,
      });
      showToast(resp.mensagem || 'Carga registrada no pátio!', 'success');
      window.setTimeout(() => { window.location.href = './patio.html'; }, 550);
    } catch (err) {
      showToast(err.message || 'Erro ao cadastrar carga.', 'error');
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
