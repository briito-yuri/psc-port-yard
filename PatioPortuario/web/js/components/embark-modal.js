/* ==================== MODAL / BOTTOM SHEET DE EMBARQUE (1 CARGA OU LOTE) COM VALIDAÇÃO 90% (V3) ==================== */

import { api } from '../core/api.js';
import { escHtml, fmtBrl, fmtNum, fmtTon } from '../core/formatters.js';
import { CONTAINER_UNIT_TONS, countCargoContainers, renderContainerSvg, renderHazardDiamondSvg } from './ship-svg.js';
import { showToast } from './toast.js';

let activeBackdrop = null;
let activeKeyHandler = null;

/**
 * Fecha o modal/bottom sheet ativo e limpa listeners.
 */
export function closeEmbarkModal() {
  if (activeKeyHandler) {
    document.removeEventListener('keydown', activeKeyHandler);
    activeKeyHandler = null;
  }
  if (activeBackdrop) {
    activeBackdrop.remove();
    activeBackdrop = null;
  }
  document.body.style.overflow = '';
}

function buildShipOptionHtml(navio, listaCargas, pesoTotal, selectedId) {
  const pesoAtual = Number(navio.pesoAtual) || 0;
  const limiteSeguro = Number(navio.limiteSeguro) || 0;
  const pesoFinal = +(pesoAtual + pesoTotal).toFixed(2);
  const fits = pesoFinal <= limiteSeguro + 0.001;
  const sobra = +Math.max(0, limiteSeguro - pesoFinal).toFixed(2);
  const excesso = +Math.max(0, pesoFinal - limiteSeguro).toFixed(2);

  const currPct = limiteSeguro > 0 ? Math.min(100, (pesoAtual / limiteSeguro) * 100) : 0;
  const rawDeltaPct = limiteSeguro > 0 ? (pesoTotal / limiteSeguro) * 100 : 0;
  const deltaPct = Math.max(0, Math.min(100 - currPct, rawDeltaPct));
  const isSelected = fits && selectedId === navio.idNavio;

  const isLote = listaCargas.length > 1;
  const singleCarga = listaCargas[0];
  const adjustHref = isLote
    ? './personalizar-carga.html'
    : `./personalizar-carga.html?carga=${encodeURIComponent(singleCarga.idCarga)}`;

  return `<div
    class="embark-ship-option ${fits ? 'selectable' : 'blocked'}${isSelected ? ' selected' : ''}"
    data-embark-ship="${escHtml(navio.idNavio)}"
    data-embark-fits="${fits ? '1' : '0'}"
    role="radio"
    aria-checked="${isSelected ? 'true' : 'false'}"
    aria-disabled="${fits ? 'false' : 'true'}"
    tabindex="${fits ? '0' : '-1'}"
  >
    <div class="embark-ship-top">
      <div class="embark-ship-identity">
        <span class="embark-radio" aria-hidden="true"></span>
        <span class="dot dot-md" style="background:${escHtml(navio.corCascoHex || '#1E3A5F')}"></span>
        <span class="embark-ship-name">${escHtml(navio.idNavio)} · ${escHtml(navio.nome)}</span>
        <span class="scope-badge-berco">${escHtml(navio.berco || 'Berço')}</span>
      </div>
      ${fits
        ? `<span class="pill pill-sage">APROVADO · Sobra ${escHtml(fmtTon(sobra))}</span>`
        : `<span class="pill pill-danger">BLOQUEADO (90%) · Excede ${escHtml(fmtTon(excesso))}</span>`
      }
    </div>

    <div class="embark-ship-calc">
      <span>${escHtml(fmtNum(pesoAtual))} + ${escHtml(fmtNum(pesoTotal))} = <strong>${escHtml(fmtNum(pesoFinal))}</strong> / ${escHtml(fmtNum(limiteSeguro))} t</span>
      <span class="${fits ? 'text-sage' : 'text-danger'}" style="font-weight:700">
        ${limiteSeguro > 0 ? `${Math.min(999, (pesoFinal / limiteSeguro) * 100).toFixed(1).replace('.', ',')}% da margem 90%` : '0,0%'}
      </span>
    </div>

    <div class="embark-progress-track" aria-hidden="true">
      <div class="embark-progress-current" style="width:${currPct.toFixed(1)}%"></div>
      <div class="${fits ? 'embark-progress-delta-ok' : 'embark-progress-delta-bad'}" style="width:${deltaPct.toFixed(1)}%"></div>
    </div>

    ${!fits ? `<div class="embark-ship-bottom">
      <span style="font-size:11px;color:var(--text-secondary)">${isLote
        ? 'Remova uma carga do lote ou ajuste pesos no pátio para respeitar o limite seguro de 90%.'
        : 'Reduza o peso no pátio para liberar o embarque seguro neste navio.'}</span>
      <a class="embark-adjust-link" href="${adjustHref}">Ajustar peso →</a>
    </div>` : ''}
  </div>`;
}

function buildSummaryHtml(listaCargas, pesoTotal, valorTotal, totalConteineres) {
  const contLabel = `${totalConteineres} ${totalConteineres === 1 ? 'contêiner' : 'contêineres'} (${CONTAINER_UNIT_TONS} t/un)`;

  if (listaCargas.length === 1) {
    const carga = listaCargas[0];
    return `<section class="embark-cargo-summary" aria-label="Carga selecionada">
      <div class="embark-cargo-left">
        <div class="embark-cargo-svg">
          ${renderContainerSvg(carga, { width: 132, height: 68 })}
        </div>
        <div class="embark-cargo-meta">
          <h3>${escHtml(carga.descricaoCarga)}</h3>
          <div class="embark-cargo-sub">
            <strong>${escHtml(carga.idCarga)}</strong>
            <span>·</span>
            <span>${escHtml(fmtTon(carga.pesoCarga))}</span>
            <span class="embark-containers-badge">${escHtml(contLabel)}</span>
            ${carga.perigosa
              ? `<span class="badge-imo-subtle">${renderHazardDiamondSvg(11)} IMO</span>`
              : `<span class="pill" style="height:20px;font-size:10px;padding:0 7px">Comum</span>`
            }
          </div>
        </div>
      </div>

      <div class="embark-cargo-value">
        <div class="ecv-amt">${escHtml(fmtBrl(carga.valorTotalBrl))}</div>
        <div class="ecv-rate">R$ ${escHtml(fmtNum(carga.precoPorTonelada || 0))}/t</div>
      </div>
    </section>`;
  }

  const qtdImo = listaCargas.filter((c) => c.perigosa).length;
  const chipsHtml = listaCargas.map((c) => {
    const units = countCargoContainers(c.pesoCarga);
    return `<span class="embark-batch-chip" title="${escHtml(c.descricaoCarga)} · ${units} ${units === 1 ? 'contêiner' : 'contêineres'}">
      <span class="dot dot-sm" style="background:${escHtml(c.corHex || '#0F766E')}"></span>
      <strong>${escHtml(c.idCarga)}</strong>
      <span>${escHtml(c.descricaoCarga)}</span>
      <span class="ebc-weight">${escHtml(fmtTon(c.pesoCarga))}</span>
      ${c.perigosa ? renderHazardDiamondSvg(11) : ''}
    </span>`;
  }).join('');

  return `<section class="embark-batch-summary" aria-label="Lote de cargas selecionado">
    <div class="embark-batch-head">
      <div class="embark-cargo-meta">
        <h3>Lote de ${listaCargas.length} cargas selecionadas</h3>
        <div class="embark-cargo-sub">
          <strong>+${escHtml(fmtTon(pesoTotal))}</strong>
          <span>·</span>
          <span class="embark-containers-badge">${escHtml(contLabel)}</span>
          ${qtdImo > 0
            ? `<span class="badge-imo-subtle">${renderHazardDiamondSvg(11)} ${qtdImo} IMO</span>`
            : `<span class="pill" style="height:20px;font-size:10px;padding:0 7px">Cargas Comuns</span>`
          }
        </div>
      </div>

      <div class="embark-cargo-value">
        <div class="ecv-amt">${escHtml(fmtBrl(valorTotal))}</div>
        <div class="ecv-rate">Valor total somado (API)</div>
      </div>
    </div>

    <div class="embark-batch-chips" aria-label="Itens do lote">
      ${chipsHtml}
    </div>
  </section>`;
}

/**
 * Abre o Modal (Desktop) / Bottom Sheet (Mobile) de Embarque (1 carga ou lote) com validação 90%.
 * @param {{ carga?: object, cargas?: object[], estado: object, onSuccess?: (novoEstado: object) => void }} options
 */
export function openEmbarkModal({ carga, cargas, estado, onSuccess }) {
  closeEmbarkModal();

  const listaCargas = Array.isArray(cargas) && cargas.length
    ? cargas.filter(Boolean)
    : (carga ? [carga] : []);
  if (!listaCargas.length) return;

  const isLote = listaCargas.length > 1;
  const pesoTotal = +listaCargas.reduce((sum, c) => sum + (Number(c.pesoCarga) || 0), 0).toFixed(2);
  const valorTotal = +listaCargas.reduce((sum, c) => sum + (Number(c.valorTotalBrl) || 0), 0).toFixed(2);
  const totalConteineres = listaCargas.reduce((sum, c) => sum + countCargoContainers(c.pesoCarga), 0);

  const navios = estado?.navios || [];
  const firstEligible = navios.find(
    (n) => Number(n.pesoAtual || 0) + pesoTotal <= Number(n.limiteSeguro || 0) + 0.001,
  );
  let selectedNavioId = firstEligible ? firstEligible.idNavio : '';

  const backdrop = document.createElement('div');
  backdrop.className = 'embark-modal-backdrop';
  backdrop.setAttribute('role', 'presentation');

  function renderDialogContent() {
    const shipsHtml = navios.length
      ? navios.map((n) => buildShipOptionHtml(n, listaCargas, pesoTotal, selectedNavioId)).join('')
      : `<div class="empty-state" style="padding:24px 16px">
          <strong>Nenhum navio atracado no momento</strong>
          <span>Cadastre um navio na barra superior (+ Navio) para habilitar embarques.</span>
        </div>`;

    const modalTitle = isLote
      ? `Embarcar Lote (${listaCargas.length} cargas)`
      : 'Embarcar Carga no Navio';

    const confirmLabel = selectedNavioId
      ? (isLote
        ? `Confirmar Lote (${listaCargas.length}) no ${escHtml(selectedNavioId)} →`
        : `Confirmar Embarque no ${escHtml(selectedNavioId)} →`)
      : 'Nenhum navio elegível (90%)';

    backdrop.innerHTML = `
      <div class="embark-modal-dialog" role="dialog" aria-modal="true" aria-labelledby="embark-modal-title">
        <div class="embark-sheet-handle" aria-hidden="true"></div>

        <header class="embark-modal-head">
          <div>
            <h2 class="embark-modal-title" id="embark-modal-title">${modalTitle}</h2>
            <p class="embark-modal-sub">Validação automática da margem legal de 90% antes da estiva</p>
          </div>
          <button type="button" class="embark-modal-close" id="btn-embark-close" aria-label="Fechar modal">×</button>
        </header>

        <div class="embark-modal-body">
          ${buildSummaryHtml(listaCargas, pesoTotal, valorTotal, totalConteineres)}

          <div>
            <div class="section-eyebrow" style="margin-bottom:10px">SELECIONE O NAVIO ATRACADO (${navios.length})</div>
            <div class="embark-ship-list" role="radiogroup" aria-label="Navios atracados">
              ${shipsHtml}
            </div>
          </div>
        </div>

        <footer class="embark-modal-foot">
          <button type="button" class="btn btn-secondary" id="btn-embark-cancel">Cancelar</button>
          <button type="button" class="btn btn-primary" id="btn-embark-confirm" ${!selectedNavioId ? 'disabled' : ''}>
            ${confirmLabel}
          </button>
        </footer>
      </div>
    `;

    backdrop.querySelector('#btn-embark-close')?.addEventListener('click', closeEmbarkModal);
    backdrop.querySelector('#btn-embark-cancel')?.addEventListener('click', closeEmbarkModal);

    backdrop.querySelectorAll('[data-embark-ship]').forEach((card) => {
      const fits = card.dataset.embarkFits === '1';
      if (!fits) return;
      const selectShip = () => {
        selectedNavioId = card.dataset.embarkShip || '';
        renderDialogContent();
      };
      card.addEventListener('click', selectShip);
      card.addEventListener('keydown', (e) => {
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault();
          selectShip();
        }
      });
    });

    backdrop.querySelector('#btn-embark-confirm')?.addEventListener('click', async () => {
      if (!selectedNavioId) return;
      const btn = backdrop.querySelector('#btn-embark-confirm');
      if (btn) {
        btn.disabled = true;
        btn.textContent = isLote ? 'Embarcando lote…' : 'Embarcando…';
      }
      try {
        const targetShip = selectedNavioId;
        let resp;
        if (isLote) {
          const idsCargas = listaCargas.map((c) => c.idCarga);
          if (typeof api.embarcarLote === 'function') {
            resp = await api.embarcarLote(targetShip, idsCargas);
          } else {
            for (const idCarga of idsCargas) {
              resp = await api.embarcar(targetShip, idCarga);
            }
          }
        } else {
          resp = await api.embarcar(targetShip, listaCargas[0].idCarga);
        }

        closeEmbarkModal();
        showToast(
          resp?.mensagem || (isLote
            ? `Lote com ${listaCargas.length} cargas embarcado no ${targetShip}!`
            : `Carga ${listaCargas[0].idCarga} embarcada no ${targetShip}!`),
          'success',
          5200,
          { label: `Abrir Convés ${targetShip} →`, href: `./conves.html?navio=${encodeURIComponent(targetShip)}` },
        );
        const novoEstado = resp?.estado || await api.getEstado();
        if (typeof onSuccess === 'function') onSuccess(novoEstado);
      } catch (err) {
        showToast(err.message || 'Embarque recusado pela regra de segurança 90%.', 'error');
        if (btn) {
          btn.disabled = false;
          btn.textContent = isLote
            ? `Confirmar Lote (${listaCargas.length}) no ${selectedNavioId} →`
            : `Confirmar Embarque no ${selectedNavioId} →`;
        }
      }
    });
  }

  backdrop.addEventListener('click', (e) => {
    if (e.target === backdrop) closeEmbarkModal();
  });

  activeKeyHandler = (e) => {
    if (e.key === 'Escape') closeEmbarkModal();
  };
  document.addEventListener('keydown', activeKeyHandler);

  renderDialogContent();
  document.body.appendChild(backdrop);
  document.body.style.overflow = 'hidden';
  activeBackdrop = backdrop;
}
