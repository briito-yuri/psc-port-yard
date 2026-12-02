/* ==================== TELA 06: PERSONALIZAÇÃO DO NAVIO ==================== */

import { api } from '../core/api.js';
import { requireAuth } from '../core/guard.js';
import { HULL_PALETTE, escHtml, getHullName } from '../core/formatters.js';
import { mountShell } from '../components/shell.js';
import { renderBerthedShipSvg } from '../components/ship-svg.js';
import { showToast } from '../components/toast.js';

let currentEstado = null;
let selectedId = new URLSearchParams(window.location.search).get('navio') || '';
let draft = null;

function initDraftFromNavio(navio) {
  draft = {
    idNavio: navio.idNavio,
    nome: navio.nome,
    corCascoHex: navio.corCascoHex || '#1E3A5F',
    corChamineHex: navio.corChamineHex || navio.corCascoHex || '#1E3A5F',
    idVerticalPopa: navio.idVerticalPopa !== false,
    berco: navio.berco || 'Berço 01',
  };
}

function updatePreview(baseNavio) {
  const merged = { ...baseNavio, ...draft };
  const slot = document.getElementById('pers-ship-berth');
  if (slot) slot.innerHTML = renderBerthedShipSvg(merged, { compact: false });

  const lbl = document.getElementById('pers-preview-eyebrow');
  if (lbl) lbl.textContent = `PRÉVIA NA DOCA · ${merged.idNavio} COM CASCO ${getHullName(merged.corCascoHex).toUpperCase()}`;
}

function render(estado) {
  currentEstado = estado;
  mountShell({ activePage: 'personalizar-navio', estado });
  const root = document.getElementById('page-root');
  const navios = estado.navios || [];

  if (!navios.length) {
    root.innerHTML = `<div class="empty-state"><strong>Nenhum navio atracado para personalizar</strong><span>Cadastre um navio primeiro.</span></div>`;
    return;
  }

  const navio = navios.find((n) => n.idNavio === selectedId) || navios[0];
  selectedId = navio.idNavio;
  if (!draft || draft.idNavio !== navio.idNavio) {
    initDraftFromNavio(navio);
  }

  root.innerHTML = `
    <div class="page-header">
      <div>
        <h1 class="page-title">Personalização do navio</h1>
        <p class="page-subtitle">Altere a pintura naval escura do casco, a faixa da chaminé e a posição do ID na popa</p>
      </div>
      <div class="page-header-actions">
        <select id="sel-pers-navio" class="form-select" style="width:240px;height:36px;font-size:12px">
          ${navios.map((n) => `<option value="${escHtml(n.idNavio)}" ${n.idNavio === navio.idNavio ? 'selected' : ''}>${escHtml(n.idNavio)} · ${escHtml(n.nome)}</option>`).join('')}
        </select>
      </div>
    </div>

    <section class="card panel-pad" style="margin-bottom:18px">
      <div style="display:flex;align-items:center;justify-content:space-between;gap:12px;margin-bottom:12px;flex-wrap:wrap">
        <span class="section-eyebrow" id="pers-preview-eyebrow"></span>
        <span style="font-size:11px;color:var(--text-muted)">ID em branco de alto contraste sobre qualquer casco naval escuro</span>
      </div>
      <div id="pers-ship-berth"></div>
    </section>

    <div class="split-2col-equal">
      <!-- Hull Palette Box -->
      <section class="card-surface panel-pad form-stack">
        <div class="section-eyebrow">PALETA NAVAL ESCURA DO CASCO</div>
        <p class="page-subtitle" style="margin:0">Cores navais realistas para o casco (atualiza casco, faixa da chaminé e indicador):</p>

        <div class="swatch-grid" id="hull-palette-grid">
          ${HULL_PALETTE.map((c) => `
            <button type="button" class="swatch-item${c.hex === draft.corCascoHex ? ' active' : ''}" data-hull-color="${c.hex}">
              <span class="swatch-ring"><span class="swatch-circle" style="background:${c.hex}"></span></span>
              <span class="swatch-name">${c.short}</span>
            </button>
          `).join('')}
        </div>

        <div class="sidebar-divider"></div>

        <div class="section-eyebrow">EXIBIÇÃO DO ID NA BORDA DA POPA</div>
        <div style="display:flex;gap:10px;flex-wrap:wrap">
          <button type="button" class="btn btn-sm ${draft.idVerticalPopa ? 'btn-accent-soft' : 'btn-secondary'}" id="btn-id-vertical" style="height:34px">
            Vertical na popa (-90°)${draft.idVerticalPopa ? ' · Ativo' : ''}
          </button>
          <button type="button" class="btn btn-sm ${!draft.idVerticalPopa ? 'btn-accent-soft' : 'btn-secondary'}" id="btn-id-horiz" style="height:34px">
            Horizontal na proa${!draft.idVerticalPopa ? ' · Ativo' : ''}
          </button>
        </div>
        <span class="form-hint">ID pintado em branco sobre qualquer casco naval escuro.</span>
      </section>

      <!-- Ship Identity Box -->
      <form id="form-pers-navio" class="card-surface panel-pad form-stack">
        <div class="section-eyebrow">IDENTIFICAÇÃO DO NAVIO</div>

        <div class="form-field">
          <label class="form-label" for="pers-nome">Nome de exibição</label>
          <input id="pers-nome" class="form-input" type="text" required value="${escHtml(draft.nome)}" />
        </div>

        <div class="form-field">
          <label class="form-label" for="pers-berco">Berço de atracação</label>
          <input id="pers-berco" class="form-input" type="text" value="${escHtml(draft.berco)}" />
        </div>

        <div class="form-field">
          <span class="form-label">Cor da faixa da chaminé</span>
          <div class="swatch-grid" style="gap:10px;margin-top:4px" id="funnel-palette-grid">
            ${HULL_PALETTE.map((c) => `
              <button type="button" class="swatch-item sm${c.hex === draft.corChamineHex ? ' active' : ''}" data-funnel-color="${c.hex}" title="${c.name}">
                <span class="swatch-ring"><span class="swatch-circle" style="background:${c.hex}"></span></span>
              </button>
            `).join('')}
          </div>
        </div>

        <div style="display:flex;gap:10px;margin-top:8px">
          <button type="submit" class="btn btn-primary" style="flex:1;height:42px" id="btn-save-pers-ship">
            Salvar personalização do ${escHtml(navio.idNavio)}
          </button>
          <button type="button" class="btn btn-secondary" style="height:42px" id="btn-reset-pers-ship">Restaurar</button>
        </div>
      </form>
    </div>
  `;

  updatePreview(navio);

  document.getElementById('sel-pers-navio')?.addEventListener('change', (e) => {
    selectedId = e.target.value;
    draft = null;
    render(currentEstado);
  });

  root.querySelectorAll('[data-hull-color]').forEach((btn) => {
    btn.addEventListener('click', () => {
      draft.corCascoHex = btn.dataset.hullColor;
      draft.corChamineHex = btn.dataset.hullColor;
      render(currentEstado);
    });
  });

  root.querySelectorAll('[data-funnel-color]').forEach((btn) => {
    btn.addEventListener('click', () => {
      draft.corChamineHex = btn.dataset.funnelColor;
      render(currentEstado);
    });
  });

  document.getElementById('btn-id-vertical')?.addEventListener('click', () => {
    draft.idVerticalPopa = true;
    render(currentEstado);
  });
  document.getElementById('btn-id-horiz')?.addEventListener('click', () => {
    draft.idVerticalPopa = false;
    render(currentEstado);
  });

  document.getElementById('pers-nome')?.addEventListener('input', (e) => {
    draft.nome = e.target.value;
  });
  document.getElementById('pers-berco')?.addEventListener('input', (e) => {
    draft.berco = e.target.value;
    updatePreview(navio);
  });

  document.getElementById('btn-reset-pers-ship')?.addEventListener('click', () => {
    initDraftFromNavio(navio);
    render(currentEstado);
  });

  document.getElementById('form-pers-navio')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const btn = document.getElementById('btn-save-pers-ship');
    btn.disabled = true;
    try {
      const resp = await api.personalizarNavio(navio.idNavio, {
        nome: draft.nome.trim(),
        corCascoHex: draft.corCascoHex,
        corChamineHex: draft.corChamineHex,
        idVerticalPopa: draft.idVerticalPopa,
        berco: draft.berco.trim(),
      });
      showToast(resp.mensagem || 'Navio personalizado!', 'success');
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
