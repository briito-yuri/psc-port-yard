/* ==================== TELA 02: CONVÉS DO NAVIO NA DOCA & EMBARQUE EM LOTE (V3) ==================== */

import { api } from '../core/api.js';
import { requireAuth } from '../core/guard.js';
import { escHtml, fmtBrl, fmtNum, fmtTon, isSemCotacaoApi } from '../core/formatters.js';
import { mountShell } from '../components/shell.js';
import { renderBerthedShipSvg, renderContainerSvg, renderHazardDiamondSvg, updateBerthedShipDeckPreview } from '../components/ship-svg.js';
import { showToast } from '../components/toast.js';

let currentEstado = null;
let selectedNavioId = new URLSearchParams(window.location.search).get('navio') || '';
let selectedCargaIds = new Set();

function resolveNavio(estado) {
  const navios = estado.navios || [];
  if (!navios.length) return null;
  const found = navios.find((n) => n.idNavio === selectedNavioId);
  if (found) return found;
  selectedNavioId = navios[0].idNavio;
  return navios[0];
}

function syncSelectedCargas(patio) {
  const validIds = new Set((patio || []).map((c) => c.idCarga));
  for (const id of Array.from(selectedCargaIds)) {
    if (!validIds.has(id)) selectedCargaIds.delete(id);
  }
  return (patio || []).filter((c) => selectedCargaIds.has(c.idCarga));
}

function triggerShipReceivingEffect() {
  const wrap = document.querySelector('#conves-ship-stage .berth-svg-wrap');
  if (!wrap) return;
  wrap.classList.remove('ship-receiving-cargo');
  void wrap.offsetWidth;
  wrap.classList.add('ship-receiving-cargo');
  wrap.style.boxShadow = '0 0 0 3px rgba(63, 107, 92, 0.35), 0 8px 24px rgba(15, 33, 56, 0.14)';
  window.setTimeout(() => {
    wrap.classList.remove('ship-receiving-cargo');
    wrap.style.boxShadow = '';
  }, 600);
}

function renderPreviewBar(navio, selectedCargas, patioLength) {
  if (!patioLength) {
    return `<div class="preview-bar neutral">
      <div class="preview-bar-text">
        <strong>Pátio de espera vazio</strong>
        <span style="color:var(--text-secondary)">Use "+ Carga" na barra superior para registrar novos contêineres no pátio.</span>
      </div>
    </div>`;
  }

  if (!selectedCargas.length) {
    return `<div class="preview-bar neutral">
      <div class="preview-bar-text">
        <strong>Selecione 1 ou mais cargas na doca abaixo para embarque em lote</strong>
        <span style="color:var(--text-secondary)">Saldo livre em ${escHtml(navio.idNavio)}: +${escHtml(fmtTon(navio.capacidadeDisponivel))} até o limite legal de 90% (${escHtml(fmtTon(navio.limiteSeguro))}).</span>
      </div>
      <span class="pill">0 selecionadas</span>
    </div>`;
  }

  const count = selectedCargas.length;
  const pesoLote = +selectedCargas.reduce((s, c) => s + Number(c.pesoCarga || 0), 0).toFixed(2);
  const valorLote = +selectedCargas.reduce((s, c) => s + Number(c.valorTotalBrl || 0), 0).toFixed(2);
  const hasAnyNoQuote = selectedCargas.some(isSemCotacaoApi);
  const allNoQuote = selectedCargas.every(isSemCotacaoApi);

  const novoPeso = +(Number(navio.pesoAtual) + pesoLote).toFixed(2);
  const limite = Number(navio.limiteSeguro);
  const aprovado = novoPeso <= limite + 0.001;
  const excesso = +Math.max(0, novoPeso - limite).toFixed(2);
  const novoValor = +(Number(navio.valorTotalBrl) + valorLote).toFixed(2);
  const idsText = selectedCargas.map((c) => c.idCarga).join(', ');
  const valorSummary = allNoQuote
    ? 'Sem cotação API'
    : `+${fmtBrl(valorLote)}${hasAnyNoQuote ? ' (parcial)' : ''}`;

  if (aprovado) {
    return `<div class="preview-bar approved">
      <div class="preview-bar-text">
        <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap">
          <strong>Lote selecionado: ${count} ${count === 1 ? 'carga' : 'cargas'} (+${escHtml(fmtTon(pesoLote))} · ${escHtml(valorSummary)})</strong>
          <span class="pill pill-sage" style="height:22px;font-size:10px">APROVADO</span>
        </div>
        <span>${escHtml(fmtNum(navio.pesoAtual))} + ${escHtml(fmtNum(pesoLote))} = ${escHtml(fmtNum(novoPeso))} t ≤ ${escHtml(fmtNum(limite))} t · ${escHtml(idsText)} · Novo valor ${escHtml(navio.idNavio)}: ${escHtml(fmtBrl(novoValor))}</span>
      </div>
      <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap">
        <button type="button" class="btn btn-secondary btn-sm" id="btn-clear-batch">Limpar</button>
        <button type="button" class="btn btn-primary btn-sm" id="btn-confirm-load">
          Confirmar embarque (${count} ${count === 1 ? 'carga' : 'cargas'}) →
        </button>
      </div>
    </div>`;
  }

  return `<div class="preview-bar blocked">
    <div class="preview-bar-text">
      <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap">
        <strong>Lote selecionado: ${count} ${count === 1 ? 'carga' : 'cargas'} (+${escHtml(fmtTon(pesoLote))} · ${escHtml(valorSummary)})</strong>
        <span class="pill pill-danger" style="height:22px;font-size:10px">EXCEDE 90%</span>
      </div>
      <span>${escHtml(fmtNum(navio.pesoAtual))} + ${escHtml(fmtNum(pesoLote))} = ${escHtml(fmtNum(novoPeso))} t &gt; ${escHtml(fmtNum(limite))} t · Excede em ${escHtml(fmtTon(excesso))} o limite legal (${escHtml(idsText)})</span>
    </div>
    <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap">
      <button type="button" class="btn btn-secondary btn-sm" id="btn-clear-batch">Limpar</button>
      <button type="button" class="btn btn-danger-outline btn-sm" id="btn-try-blocked">
        Simular bloqueio auditado
      </button>
    </div>
  </div>`;
}

function render(estado, opts = {}) {
  currentEstado = estado;
  const navio = resolveNavio(estado);
  mountShell({ activePage: 'conves', estado, activeNavioId: navio?.idNavio || '' });

  const root = document.getElementById('page-root');
  if (!navio) {
    root.innerHTML = `<div class="empty-state">
      <strong>Nenhum navio disponível para exibir convés</strong>
      <span>Use "+ Navio" na barra superior para cadastrar e atracar uma embarcação.</span>
    </div>`;
    return;
  }

  const patio = estado.cargasPatio || [];
  const selectedCargas = syncSelectedCargas(patio);
  const res = estado.resumoTerminal || {};

  const onboardChips = (navio.cargas || []).length
    ? `<div class="onboard-strip">
        <span class="section-eyebrow">A BORDO (CLIQUE PARA DESCARREGAR):</span>
        ${navio.cargas.map((c) => `
          <span class="onboard-chip">
            <span class="dot dot-sm" style="background:${escHtml(c.corHex)}"></span>
            <strong>${escHtml(c.idCarga)}</strong>
            <span>${escHtml(c.descricaoCarga)} · ${escHtml(fmtTon(c.pesoCarga))}</span>
            ${c.perigosa ? renderHazardDiamondSvg(12) : ''}
            <button type="button" class="btn btn-danger-outline btn-sm" style="height:22px;padding:0 8px;font-size:10px" data-unload-btn="${escHtml(c.idCarga)}">Descarregar</button>
          </span>
        `).join('')}
      </div>`
    : '';

  root.innerHTML = `
    <div class="conves-header-bar">
      <div>
        <div style="display:flex;align-items:center;gap:10px">
          <span class="dot" style="width:12px;height:12px;background:${escHtml(navio.corCascoHex)}"></span>
          <h1 class="page-title" style="font-size:24px">${escHtml(navio.nome)}</h1>
        </div>
        <p class="page-subtitle">${escHtml(navio.idNavio)} · ${escHtml(navio.berco)} (Atracado na doca) · Capacidade nominal ${Math.round(navio.capacidadeTransporte).toLocaleString('pt-BR')} t</p>
      </div>

      <div class="conves-kpi-inline">
        <div class="conves-kpi-cell">
          <span class="ck-label">EMBARCADO / 90%</span>
          <span class="ck-val">${escHtml(fmtNum(navio.pesoAtual).replace(',00', ''))} / ${Math.round(navio.limiteSeguro)} t</span>
        </div>
        <div class="conves-kpi-cell">
          <span class="ck-label">SALDO LIVRE</span>
          <span class="ck-val text-sage">+${escHtml(fmtTon(navio.capacidadeDisponivel))}</span>
        </div>
        <div class="conves-kpi-cell">
          <span class="ck-label">VALOR A BORDO (API)</span>
          <span class="ck-val text-slate-blue">${escHtml(fmtBrl(navio.valorTotalBrl))}</span>
        </div>
      </div>
    </div>

    <div id="conves-ship-stage">
      ${renderBerthedShipSvg(navio, {
        previewCarga: selectedCargas.length === 1 ? selectedCargas[0] : null,
        previewCargas: selectedCargas,
        clickableDeck: true,
      })}
    </div>

    ${onboardChips}

    <div id="conves-preview-bar">
      ${renderPreviewBar(navio, selectedCargas, patio.length)}
    </div>

    <section class="bottom-dock-section">
      <div class="bottom-dock-head">
        <span class="section-eyebrow" style="color:var(--text-secondary)">
          DOCA DO PÁTIO DE ESPERA (${patio.length} ${patio.length === 1 ? 'CONTÊINER' : 'CONTÊINERES'} · VALOR NO CAIS: ${escHtml(fmtBrl(res.valorNoCaisBrl))})
        </span>
        <span style="font-size:11px;color:var(--text-muted)">Total no pátio: ${escHtml(fmtTon(res.toneladasPatio))} · Marque 1 ou mais contêineres para embarque em lote</span>
      </div>

      ${patio.length ? `<div class="dock-cards-grid">
        ${patio.map((c) => {
          const isSel = selectedCargaIds.has(c.idCarga);
          const fitsIndiv = Number(c.pesoCarga) <= Number(navio.capacidadeDisponivel) + 0.001;
          const noQuote = isSemCotacaoApi(c);
          const selStyle = isSel
            ? 'border:2px solid #18181B;box-shadow:inset 0 3px 0 #F5C518, 0 0 0 2px rgba(24,24,27,0.08);'
            : '';
          return `<div class="dock-cargo-card${isSel ? ' selected' : ''}${fitsIndiv ? '' : ' blocked-card'}" style="${selStyle}" data-select-carga="${escHtml(c.idCarga)}" role="checkbox" aria-checked="${isSel ? 'true' : 'false'}" tabindex="0">
            <div style="display:flex;align-items:center;justify-content:space-between;gap:8px">
              <span data-select-badge style="display:inline-flex;align-items:center;gap:6px;font-size:10.5px;font-weight:700;color:${isSel ? '#18181B' : 'var(--text-muted)'}">
                <span data-select-box style="width:18px;height:18px;border-radius:5px;border:1.5px solid ${isSel ? '#18181B' : 'var(--border-strong)'};background:${isSel ? '#18181B' : '#FFFFFF'};color:#FFFFFF;display:inline-flex;align-items:center;justify-content:center;font-size:11px;line-height:1">${isSel ? '✓' : ''}</span>
                <span data-select-label>${isSel ? 'Selecionada no lote' : 'Selecionar'}</span>
              </span>
              <span class="mono" style="font-size:10.5px;font-weight:700;color:var(--text-secondary)">${escHtml(c.idCarga)}</span>
            </div>
            ${renderContainerSvg(c, { width: 224, height: 96 })}
            <div class="dock-card-meta">
              <strong>${escHtml(c.descricaoCarga)}</strong>
              <span class="dc-mono">${escHtml(c.idCarga)} · ${escHtml(fmtTon(c.pesoCarga))} ${c.perigosa ? '· IMO' : ''}</span>
            </div>
            <div class="dock-card-foot">
              <span class="${fitsIndiv ? 'text-sage' : 'text-danger'}" style="font-weight:700">${fitsIndiv ? 'APROVADO 90%' : 'EXCEDE 90%'}</span>
              <span class="${noQuote ? 'text-muted' : 'text-slate-blue'}" style="font-weight:700">${noQuote ? 'Sem cotação API' : escHtml(fmtBrl(c.valorTotalBrl))}</span>
            </div>
          </div>`;
        }).join('')}
      </div>` : `<div class="empty-state"><strong>Pátio de espera livre</strong><span>Todas as cargas já foram embarcadas ou despachadas.</span></div>`}
    </section>
  `;

  if (opts.animateReceive) {
    triggerShipReceivingEffect();
  }

  const unloadCarga = async (idCarga) => {
    if (!window.confirm(`Descarregar ${idCarga} do ${navio.idNavio} e devolver ao pátio com estorno auditado?`)) return;
    try {
      const resp = await api.descarregar(navio.idNavio, idCarga);
      showToast(resp.mensagem || 'Carga devolvida ao pátio.', 'success');
      selectedCargaIds.add(idCarga);
      render(resp.estado || await api.getEstado());
    } catch (err) {
      showToast(err.message || 'Erro ao descarregar carga.', 'error');
    }
  };

  const bindDeckUnloadClicks = () => {
    const stage = document.getElementById('conves-ship-stage');
    if (!stage) return;
    stage.querySelectorAll('[data-unload-carga]').forEach((svgGroup) => {
      svgGroup.addEventListener('click', () => unloadCarga(svgGroup.dataset.unloadCarga));
    });
  };

  const doLoadBatch = async () => {
    const activeSelected = syncSelectedCargas(currentEstado?.cargasPatio || []);
    const ids = activeSelected.map((c) => c.idCarga);
    if (!ids.length) return;
    const btn = document.getElementById('btn-confirm-load') || document.getElementById('btn-try-blocked');
    if (btn) btn.disabled = true;
    try {
      const resp = ids.length === 1
        ? await api.embarcar(navio.idNavio, ids[0])
        : await api.embarcarLote(navio.idNavio, ids);
      showToast(resp.mensagem || `${ids.length} ${ids.length === 1 ? 'carga embarcada' : 'cargas embarcadas'} no convés!`, 'success');
      selectedCargaIds.clear();
      render(resp.estado || await api.getEstado(), { animateReceive: true });
    } catch (err) {
      showToast(err.message || 'Embarque recusado pela regra de segurança 90%.', 'error');
      if (err.estado) {
        render(err.estado);
      } else if (btn) {
        btn.disabled = false;
      }
    }
  };

  const bindPreviewBarActions = () => {
    document.getElementById('btn-clear-batch')?.addEventListener('click', () => {
      selectedCargaIds.clear();
      syncSelectionInPlace();
    });
    document.getElementById('btn-confirm-load')?.addEventListener('click', doLoadBatch);
    document.getElementById('btn-try-blocked')?.addEventListener('click', doLoadBatch);
  };

  const syncSelectionInPlace = () => {
    const activePatio = currentEstado?.cargasPatio || [];
    const activeSelected = syncSelectedCargas(activePatio);
    const stage = document.getElementById('conves-ship-stage');

    const updated = updateBerthedShipDeckPreview(stage, navio, {
      previewCarga: activeSelected.length === 1 ? activeSelected[0] : null,
      previewCargas: activeSelected,
      clickableDeck: true,
    });
    if (!updated) {
      render(currentEstado);
      return;
    }

    bindDeckUnloadClicks();

    const previewWrap = document.getElementById('conves-preview-bar');
    if (previewWrap) {
      previewWrap.innerHTML = renderPreviewBar(navio, activeSelected, activePatio.length);
      bindPreviewBarActions();
    }

    root.querySelectorAll('[data-select-carga]').forEach((card) => {
      const id = card.dataset.selectCarga;
      const isSel = selectedCargaIds.has(id);
      card.classList.toggle('selected', isSel);
      card.setAttribute('aria-checked', isSel ? 'true' : 'false');
      card.style.cssText = isSel
        ? 'border:2px solid #18181B;box-shadow:inset 0 3px 0 #F5C518, 0 0 0 2px rgba(24,24,27,0.08);'
        : '';
      const badge = card.querySelector('[data-select-badge]');
      if (badge) badge.style.color = isSel ? '#18181B' : 'var(--text-muted)';
      const box = card.querySelector('[data-select-box]');
      if (box) {
        box.style.borderColor = isSel ? '#18181B' : 'var(--border-strong)';
        box.style.background = isSel ? '#18181B' : '#FFFFFF';
        box.textContent = isSel ? '✓' : '';
      }
      const label = card.querySelector('[data-select-label]');
      if (label) label.textContent = isSel ? 'Selecionada no lote' : 'Selecionar';
    });
  };

  root.querySelectorAll('[data-select-carga]').forEach((card) => {
    const toggle = () => {
      const id = card.dataset.selectCarga;
      if (!id) return;
      if (selectedCargaIds.has(id)) {
        selectedCargaIds.delete(id);
      } else {
        selectedCargaIds.add(id);
      }
      syncSelectionInPlace();
    };
    card.addEventListener('click', toggle);
    card.addEventListener('keydown', (e) => {
      if (e.key === 'Enter' || e.key === ' ') {
        e.preventDefault();
        toggle();
      }
    });
  });

  bindPreviewBarActions();

  root.querySelectorAll('[data-unload-btn]').forEach((btn) => {
    btn.addEventListener('click', () => unloadCarga(btn.dataset.unloadBtn));
  });
  bindDeckUnloadClicks();
}

async function init() {
  const ctx = await requireAuth();
  if (!ctx) return;
  render(ctx.estado);
}

init();
