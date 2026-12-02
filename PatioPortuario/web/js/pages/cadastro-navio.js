/* ==================== TELA 05: CADASTRO DE NAVIO ==================== */

import { api } from '../core/api.js';
import { requireAuth } from '../core/guard.js';
import { HULL_PALETTE, escHtml, fmtTon, getHullName } from '../core/formatters.js';
import { mountShell } from '../components/shell.js';
import { renderBerthedShipSvg } from '../components/ship-svg.js';
import { showToast } from '../components/toast.js';

let currentEstado = null;
let formState = {
  nome: 'Navio Pacífico',
  capacidadeTransporte: 1200,
  berco: 'Berço 03',
  corCascoHex: '#334155',
};

function getNextId(estado) {
  const navios = estado.navios || [];
  const nextSeq = navios.length ? Math.max(...navios.map((n) => n.numeroSequencial || 0)) + 1 : 1;
  return { seq: nextSeq, id: `NAV-${nextSeq}` };
}

function updateLivePreview(nextId) {
  const cap = Math.max(1, Number(formState.capacidadeTransporte) || 0);
  const limite = +(cap * 0.9).toFixed(2);
  const previewShip = {
    idNavio: nextId,
    nome: formState.nome || 'Novo Navio',
    berco: formState.berco || 'Berço 03',
    capacidadeTransporte: cap,
    limiteSeguro: limite,
    pesoAtual: 0,
    corCascoHex: formState.corCascoHex,
    corChamineHex: formState.corCascoHex,
    idVerticalPopa: true,
    cargas: [],
  };

  const berthEl = document.getElementById('live-ship-berth');
  if (berthEl) berthEl.innerHTML = renderBerthedShipSvg(previewShip, { compact: true });

  const limEl = document.getElementById('calc-limite-90');
  if (limEl) limEl.textContent = fmtTon(limite);

  const resEl = document.getElementById('calc-reserva-10');
  if (resEl) resEl.textContent = fmtTon(cap - limite);

  const nameEl = document.getElementById('preview-ship-title');
  if (nameEl) nameEl.textContent = `${nextId} · ${formState.nome || 'Novo Navio'}`;

  const subEl = document.getElementById('preview-ship-sub');
  if (subEl) subEl.textContent = `${getHullName(formState.corCascoHex)} (${formState.corCascoHex}) · ${formState.berco} · Limite legal 90%: ${fmtTon(limite)}`;
}

function render(estado) {
  currentEstado = estado;
  mountShell({ activePage: 'cadastro-navio', estado });
  const { seq, id: nextId } = getNextId(estado);
  formState.berco = `Berço 0${seq}`;

  const root = document.getElementById('page-root');
  root.innerHTML = `
    <div class="page-header">
      <div>
        <h1 class="page-title">Cadastrar novo navio</h1>
        <p class="page-subtitle">Configure dados operacionais e escolha a cor naval do casco antes de atracar no ${escHtml(formState.berco)} (cadastrarNavio)</p>
      </div>
      <span class="pill pill-accent">ID AUTOMÁTICO: ${escHtml(nextId)}</span>
    </div>

    <div class="split-2col">
      <form id="form-new-ship" class="card-surface panel-pad form-stack">
        <div class="section-eyebrow">DADOS DA EMBARCAÇÃO</div>

        <div class="form-field">
          <label class="form-label" for="ship-nome">Nome do navio</label>
          <input id="ship-nome" class="form-input" type="text" required value="${escHtml(formState.nome)}" placeholder="Ex.: Navio Pacífico" />
        </div>

        <div class="form-row-2">
          <div class="form-field">
            <label class="form-label" for="ship-cap">Capacidade nominal (t)</label>
            <input id="ship-cap" class="form-input mono-lg" type="number" min="10" step="10" required value="${formState.capacidadeTransporte}" />
          </div>
          <div class="form-field">
            <label class="form-label" for="ship-berco">Berço de atracação</label>
            <input id="ship-berco" class="form-input" type="text" value="${escHtml(formState.berco)}" />
          </div>
        </div>

        <div class="api-calc-box">
          <div class="api-calc-rate">REGRA DE SEGURANÇA 90% (AUDITORIAPORTO)</div>
          <div class="api-calc-total">Limite seguro operacional: <span id="calc-limite-90">${escHtml(fmtTon(formState.capacidadeTransporte * 0.9))}</span></div>
          <div class="api-calc-note">Reserva técnica obrigatória (10%): <strong id="calc-reserva-10">${escHtml(fmtTon(formState.capacidadeTransporte * 0.1))}</strong></div>
        </div>

        <div class="sidebar-divider"></div>

        <div class="form-field">
          <span class="section-eyebrow">PALETA NAVAL OFICIAL DO CASCO (SEM ROSA)</span>
          <div class="swatch-grid" style="margin-top:8px" id="hull-swatches">
            ${HULL_PALETTE.map((c) => `
              <button type="button" class="swatch-item${c.hex === formState.corCascoHex ? ' active' : ''}" data-hull-hex="${c.hex}">
                <span class="swatch-ring"><span class="swatch-circle" style="background:${c.hex}"></span></span>
                <span class="swatch-name">${c.short}</span>
              </button>
            `).join('')}
          </div>
        </div>

        <div style="display:flex;gap:10px;margin-top:8px">
          <button type="submit" class="btn btn-primary btn-lg" style="flex:1" id="btn-save-ship">+ Atracação · Cadastrar ${escHtml(nextId)}</button>
          <a class="btn btn-secondary btn-lg" href="./principal.html">Cancelar</a>
        </div>
      </form>

      <section class="card panel-pad form-stack">
        <div class="section-eyebrow">PRÉVIA AO VIVO NA DOCA COM ÁGUA &amp; ESPUMA</div>
        <div id="live-ship-berth"></div>
        <div>
          <h2 id="preview-ship-title" style="margin:0;font-size:18px;font-weight:700"></h2>
          <p id="preview-ship-sub" class="page-subtitle"></p>
        </div>
        <div class="inline-alert">
          <strong>ID vertical na popa (-90°):</strong> aplicado automaticamente em branco de alto contraste sobre o casco naval escuro.
        </div>
      </section>
    </div>
  `;

  updateLivePreview(nextId);

  document.getElementById('ship-nome')?.addEventListener('input', (e) => {
    formState.nome = e.target.value;
    updateLivePreview(nextId);
  });
  document.getElementById('ship-cap')?.addEventListener('input', (e) => {
    formState.capacidadeTransporte = Number(e.target.value) || 0;
    updateLivePreview(nextId);
  });
  document.getElementById('ship-berco')?.addEventListener('input', (e) => {
    formState.berco = e.target.value;
    updateLivePreview(nextId);
  });

  root.querySelectorAll('[data-hull-hex]').forEach((btn) => {
    btn.addEventListener('click', () => {
      formState.corCascoHex = btn.dataset.hullHex;
      root.querySelectorAll('[data-hull-hex]').forEach((b) => b.classList.toggle('active', b === btn));
      updateLivePreview(nextId);
    });
  });

  document.getElementById('form-new-ship')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const btn = document.getElementById('btn-save-ship');
    btn.disabled = true;
    try {
      const resp = await api.cadastrarNavio({
        nome: formState.nome.trim(),
        capacidadeTransporte: Number(formState.capacidadeTransporte),
        corCascoHex: formState.corCascoHex,
        berco: formState.berco.trim(),
      });
      showToast(resp.mensagem || 'Navio cadastrado e atracado!', 'success');
      window.setTimeout(() => { window.location.href = './principal.html'; }, 550);
    } catch (err) {
      showToast(err.message || 'Erro ao cadastrar navio.', 'error');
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
