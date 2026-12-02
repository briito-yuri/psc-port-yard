/* ==================== TELA 04: PÁTIO DE CARGAS (V3 — EMBARQUE EM LOTE + SEM COTAÇÃO API) ==================== */

import { api } from '../core/api.js';
import { requireAuth } from '../core/guard.js';
import { escHtml, fmtBrl, fmtNum, fmtTon, hasPrecoManual, isSemCotacaoApi } from '../core/formatters.js';
import { mountShell } from '../components/shell.js';
import { openEmbarkModal } from '../components/embark-modal.js';
import { renderContainerSvg } from '../components/ship-svg.js';
import { showToast } from '../components/toast.js';

let currentEstado = null;
let filterMode = 'todas'; // 'todas' | 'imo' | 'comuns'
let selectedPatioIds = new Set();

function syncSelectedPatio(patio) {
  const valid = new Set((patio || []).map((c) => c.idCarga));
  for (const id of Array.from(selectedPatioIds)) {
    if (!valid.has(id)) selectedPatioIds.delete(id);
  }
  return (patio || []).filter((c) => selectedPatioIds.has(c.idCarga));
}

function renderYardCard(carga, navios) {
  const eligibles = navios.filter((n) => Number(carga.pesoCarga) <= Number(n.capacidadeDisponivel) + 0.001);
  const allBlocked = navios.length > 0 && eligibles.length === 0;
  const isSel = selectedPatioIds.has(carga.idCarga);
  const noQuote = isSemCotacaoApi(carga);
  const manualPrice = hasPrecoManual(carga);

  const badgesHtml = navios.map((n) => {
    const ok = Number(carga.pesoCarga) <= Number(n.capacidadeDisponivel) + 0.001;
    return `<span class="pill ${ok ? 'pill-sage' : 'pill-danger'}">${escHtml(n.idNavio)}: ${ok ? 'APROVADO' : 'BLOQUEADO'}</span>`;
  }).join('');

  const selStyle = isSel
    ? 'border:2px solid #18181B;box-shadow:inset 4px 0 0 #F5C518, 0 0 0 2px rgba(24,24,27,0.06);'
    : '';

  const valueColHtml = noQuote
    ? `<div class="yard-val-col">
        <div class="kpi-label">VALOR ESTIMADO</div>
        <div class="yv-amt" style="color:var(--text-secondary);font-size:14px">Sem cotação API</div>
        <div class="yv-rate" style="color:var(--text-muted)">Item fora do catálogo</div>
        <div style="font-size:10px;color:var(--text-muted);margin-top:4px">
          <a href="./personalizar-carga.html?carga=${encodeURIComponent(carga.idCarga)}" style="text-decoration:underline;color:var(--slate-blue)">Definir preço manual →</a>
        </div>
      </div>`
    : `<div class="yard-val-col">
        <div class="kpi-label">${manualPrice ? 'VALOR ESTIMADO (MANUAL)' : 'VALOR ESTIMADO (API)'}</div>
        <div class="yv-amt">${escHtml(fmtBrl(carga.valorTotalBrl))}</div>
        <div class="yv-rate">${manualPrice ? 'Preço manual' : 'Cotação'}: R$ ${escHtml(fmtNum(carga.precoPorTonelada))} / t</div>
        <div style="font-size:10px;color:var(--text-muted);margin-top:4px">${manualPrice ? 'Valor unitário informado manualmente' : 'Cálculo automático peso × API'}</div>
      </div>`;

  return `<article class="yard-card${carga.perigosa ? ' imo-card' : ''}${isSel ? ' selected' : ''}" style="${selStyle}">
    <div style="display:flex;flex-direction:column;gap:8px">
      <label class="checkbox-row" style="gap:7px;font-size:11px;font-weight:700;color:${isSel ? '#18181B' : 'var(--text-secondary)'}">
        <input type="checkbox" data-patio-check="${escHtml(carga.idCarga)}" ${isSel ? 'checked' : ''} aria-label="Selecionar ${escHtml(carga.idCarga)} para embarque em lote" />
        <span>${isSel ? 'No lote de embarque' : 'Selecionar lote'}</span>
      </label>
      ${renderContainerSvg(carga, { width: 172, height: 96 })}
    </div>

    <div class="yard-card-info">
      <h3>${escHtml(carga.descricaoCarga)}</h3>
      <div class="yard-card-sub${carga.perigosa ? ' imo' : ''}">
        ${escHtml(carga.idCarga)} · ${escHtml(fmtTon(carga.pesoCarga))} · ${carga.perigosa ? 'Carga Perigosa (IMO)' : 'Carga Comum'}
      </div>
      <div class="yard-elig-row">
        ${badgesHtml || '<span class="pill">Sem navios atracados</span>'}
      </div>
    </div>

    ${valueColHtml}

    <div class="yard-actions-col">
      <button
        type="button"
        class="btn ${allBlocked ? 'btn-secondary' : 'btn-primary'} btn-block"
        style="height:38px"
        data-open-embark="${escHtml(carga.idCarga)}"
        title="${allBlocked ? 'Ver detalhamento de bloqueio 90% por navio' : 'Selecionar navio para embarque'}"
      >
        ${allBlocked ? 'Ver bloqueio 90% →' : 'Embarcar →'}
      </button>

      ${allBlocked ? `
        <div class="yard-actions-sub">
          <a class="btn btn-soft btn-sm" style="height:34px" href="./personalizar-carga.html?carga=${encodeURIComponent(carga.idCarga)}">Ajustar peso →</a>
          <button type="button" class="btn btn-danger-outline btn-sm" style="height:34px" data-remove-carga="${escHtml(carga.idCarga)}">Remover</button>
        </div>
      ` : `
        <button type="button" class="btn btn-danger-outline btn-sm btn-block" style="height:34px" data-remove-carga="${escHtml(carga.idCarga)}">Remover</button>
      `}
    </div>
  </article>`;
}

function renderBatchActionBar(selectedList) {
  if (!selectedList.length) return '';
  const count = selectedList.length;
  const pesoTotal = +selectedList.reduce((s, c) => s + Number(c.pesoCarga || 0), 0).toFixed(2);
  const idsText = selectedList.map((c) => c.idCarga).join(', ');

  return `<section class="preview-bar neutral" style="margin:0 0 16px;border:1.5px solid #18181B;box-shadow:inset 4px 0 0 #F5C518" aria-label="Ações de embarque em lote">
    <div class="preview-bar-text">
      <strong>${count} ${count === 1 ? 'carga selecionada' : 'cargas selecionadas'} · ${escHtml(fmtTon(pesoTotal))}</strong>
      <span style="color:var(--text-secondary)">Lote: ${escHtml(idsText)}</span>
    </div>
    <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap">
      <button type="button" class="btn btn-secondary btn-sm" id="btn-patio-clear-sel">Limpar seleção</button>
      <button type="button" class="btn btn-primary btn-sm" id="btn-patio-embark-batch">
        Embarcar selecionadas (${count}) →
      </button>
    </div>
  </section>`;
}

function render(estado) {
  currentEstado = estado;
  mountShell({ activePage: 'patio', estado });
  const root = document.getElementById('page-root');

  const patio = estado.cargasPatio || [];
  const navios = estado.navios || [];
  const res = estado.resumoTerminal || {};
  const selectedList = syncSelectedPatio(patio);

  const imoList = patio.filter((c) => c.perigosa);
  const comumList = patio.filter((c) => !c.perigosa);
  const filtered = filterMode === 'imo' ? imoList : filterMode === 'comuns' ? comumList : patio;

  root.innerHTML = `
    <div class="page-header">
      <div>
        <h1 class="page-title">Pátio de Cargas</h1>
        <p class="page-subtitle">Contêineres aguardando estiva no cais com validação imediata da margem legal de 90% e embarque em lote</p>
      </div>
    </div>

    <section class="patio-summary-strip" aria-label="Resumo do pátio de cargas">
      <div class="patio-summary-cell">
        <span class="patio-summary-label">CONTÊINERES NO CAIS</span>
        <strong class="patio-summary-value">${patio.length} ${patio.length === 1 ? 'ativo' : 'ativos'}</strong>
      </div>
      <div class="patio-summary-cell">
        <span class="patio-summary-label">PESO TOTAL NO PÁTIO</span>
        <strong class="patio-summary-value">${escHtml(fmtTon(res.toneladasPatio))}</strong>
      </div>
      <div class="patio-summary-cell">
        <span class="patio-summary-label">CARGAS IMO (PERIGOSAS)</span>
        <strong class="patio-summary-value${imoList.length > 0 ? ' is-danger' : ''}">${imoList.length} ${imoList.length === 1 ? 'carga' : 'cargas'}</strong>
      </div>
      <div class="patio-summary-cell">
        <span class="patio-summary-label">VALOR ESTIMADO (API)</span>
        <strong class="patio-summary-value is-slate-blue">${escHtml(fmtBrl(res.valorNoCaisBrl))}</strong>
      </div>
    </section>

    ${renderBatchActionBar(selectedList)}

    <div class="filter-pills">
      <button type="button" class="filter-pill${filterMode === 'todas' ? ' active' : ''}" data-filter="todas">Todas (${patio.length})</button>
      <button type="button" class="filter-pill imo${filterMode === 'imo' ? ' active' : ''}" data-filter="imo">Perigosas IMO (${imoList.length})</button>
      <button type="button" class="filter-pill${filterMode === 'comuns' ? ' active' : ''}" data-filter="comuns">Comuns (${comumList.length})</button>
    </div>

    <section class="yard-list">
      ${filtered.length
        ? filtered.map((c) => renderYardCard(c, navios)).join('')
        : `<div class="empty-state">
            <strong>Nenhum contêiner neste filtro</strong>
            <span>Altere o filtro acima ou utilize "+ Carga" na barra superior para registrar um novo contêiner.</span>
          </div>`
      }
    </section>
  `;

  root.querySelectorAll('[data-filter]').forEach((btn) => {
    btn.addEventListener('click', () => {
      filterMode = btn.dataset.filter;
      render(currentEstado);
    });
  });

  root.querySelectorAll('[data-patio-check]').forEach((chk) => {
    chk.addEventListener('change', () => {
      const id = chk.dataset.patioCheck;
      if (!id) return;
      if (chk.checked) {
        selectedPatioIds.add(id);
      } else {
        selectedPatioIds.delete(id);
      }
      render(currentEstado);
    });
  });

  document.getElementById('btn-patio-clear-sel')?.addEventListener('click', () => {
    selectedPatioIds.clear();
    render(currentEstado);
  });

  document.getElementById('btn-patio-embark-batch')?.addEventListener('click', () => {
    const listaSelecionadas = syncSelectedPatio(currentEstado?.cargasPatio || []);
    if (!listaSelecionadas.length) return;
    openEmbarkModal({
      cargas: listaSelecionadas,
      carga: listaSelecionadas[0],
      estado: currentEstado,
      onSuccess: (novoEstado) => {
        selectedPatioIds.clear();
        render(novoEstado);
      },
    });
  });

  root.querySelectorAll('[data-open-embark]').forEach((btn) => {
    btn.addEventListener('click', () => {
      const idCarga = btn.dataset.openEmbark;
      const carga = (currentEstado?.cargasPatio || []).find((c) => c.idCarga === idCarga);
      if (!carga) return;
      openEmbarkModal({
        carga,
        estado: currentEstado,
        onSuccess: (novoEstado) => {
          selectedPatioIds.delete(idCarga);
          render(novoEstado);
        },
      });
    });
  });

  root.querySelectorAll('[data-remove-carga]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const idCarga = btn.dataset.removeCarga;
      if (!window.confirm(`Remover permanentemente a carga ${idCarga} do pátio?`)) return;
      try {
        const resp = await api.removerCarga(idCarga);
        selectedPatioIds.delete(idCarga);
        showToast(resp.mensagem || `Carga ${idCarga} removida.`, 'success');
        render(resp.estado || await api.getEstado());
      } catch (err) {
        showToast(err.message || 'Erro ao remover carga.', 'error');
      }
    });
  });
}

async function init() {
  const ctx = await requireAuth();
  if (!ctx) return;
  render(ctx.estado);
}

init();
