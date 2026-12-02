/* ==================== TELA 01: TODOS OS NAVIOS (PRINCIPAL — V3 MONOCROMÁTICO FLUIDO) ==================== */

import { requireAuth } from '../core/guard.js';
import { escHtml, fmtBrl, fmtNum, fmtPct, fmtTon, isSemCotacaoApi } from '../core/formatters.js';
import { mountShell } from '../components/shell.js';
import { renderBerthedShipSvg, renderContainerSvg, renderHazardDiamondSvg } from '../components/ship-svg.js';

function renderHoldPanel(navio, cargasPatio, isFirst) {
  const cargas = navio.cargas || [];
  const eligibles = cargasPatio.filter((c) => Number(c.pesoCarga) <= Number(navio.capacidadeDisponivel) + 0.001);

  let holdBody = '';
  if (cargas.length === 0) {
    holdBody = `<div style="font-size:11.5px;color:var(--text-muted);margin-top:8px">Porão vazio · pronto para embarque no convés.</div>`;
  } else if (cargas.length === 1) {
    const c = cargas[0];
    const rateLabel = isSemCotacaoApi(c)
      ? 'Sem cotação API'
      : `R$ ${Math.round(c.precoPorTonelada || 0).toLocaleString('pt-BR')}/t`;
    holdBody = `<div class="hold-cargo-featured">
      <div style="width:94px;flex-shrink:0">${renderContainerSvg(c, { width: 94, height: 50, subtitle: '' })}</div>
      <div class="hold-cargo-featured-info">
        <strong>${escHtml(c.descricaoCarga)}</strong>
        <span class="${c.perigosa ? 'text-danger' : 'text-slate-blue'}">${escHtml(fmtNum(c.pesoCarga))} t · ${escHtml(rateLabel)}</span>
      </div>
    </div>`;
  } else {
    holdBody = `<div class="hold-cargo-list">
      ${cargas.slice(0, 3).map((c) => `
        <div class="hold-cargo-row">
          <strong>${escHtml(c.idCarga)} · ${escHtml(c.descricaoCarga)}</strong>
          <span>${escHtml(fmtTon(c.pesoCarga))}</span>
        </div>
      `).join('')}
      ${cargas.length > 3 ? `<div style="font-size:10.5px;color:var(--text-muted)">+ ${cargas.length - 3} outras cargas</div>` : ''}
    </div>`;
  }

  const eligText = eligibles.length
    ? eligibles.map((c) => `${c.idCarga} (${Math.round(c.pesoCarga)} t)`).join(' · ')
    : 'Nenhuma carga do pátio cabe no saldo atual';

  const openBtnClass = isFirst ? 'btn btn-primary btn-block' : 'btn btn-soft btn-block';
  const allNoQuote = cargas.length > 0 && cargas.every(isSemCotacaoApi);

  return `<div class="fleet-ship-right">
    <div>
      <div class="hold-head">
        <span>PORÃO · ${cargas.length} ${cargas.length === 1 ? 'CARGA' : 'CARGAS'}</span>
        <span class="hold-val">${allNoQuote ? 'Sem cotação API' : escHtml(fmtBrl(navio.valorTotalBrl))}</span>
      </div>
      ${holdBody}
      <div class="hold-eligible-box" style="margin-top:12px">
        <span>Elegíveis do pátio (90%):</span>
        <span class="hold-eligible-ids">${escHtml(eligText)}</span>
      </div>
    </div>

    <div class="hold-actions">
      <a class="${openBtnClass}" href="./conves.html?navio=${encodeURIComponent(navio.idNavio)}">Abrir convés →</a>
    </div>
  </div>`;
}

function renderShipCard(navio, cargasPatio, index) {
  const statusHtml = navio.possuiCargaPerigosa
    ? `<span style="display:inline-flex;align-items:center;gap:5px;font-size:11px;font-weight:700;color:var(--danger-dark)">${renderHazardDiamondSvg(13)} Carga IMO a bordo</span>`
    : `<span style="display:inline-flex;align-items:center;gap:5px;font-size:11px;font-weight:700;color:var(--sage)"><span class="dot dot-sm dot-sage"></span> Operação regular</span>`;

  return `<article class="fleet-ship-card">
    <div class="fleet-ship-left">
      <div class="fleet-ship-head">
        <div>
          <div style="display:flex;align-items:center;gap:7px">
            <span class="dot dot-md" style="background:${escHtml(navio.corCascoHex)}"></span>
            <span class="section-eyebrow">${escHtml(navio.berco)} · ${escHtml(navio.idNavio)}</span>
          </div>
          <div class="fleet-ship-title-row">
            <h2>${escHtml(navio.nome)}</h2>
            ${statusHtml}
          </div>
        </div>
        <div class="fleet-ship-metrics">
          <div class="m-ton">${escHtml(fmtNum(navio.pesoAtual))} / ${escHtml(fmtNum(navio.limiteSeguro))} t</div>
          <div class="m-free">${escHtml(fmtNum(navio.capacidadeDisponivel))} t livres · ${escHtml(fmtPct(navio.percentualOcupacao))}</div>
        </div>
      </div>

      ${renderBerthedShipSvg(navio, { compact: true })}
    </div>

    ${renderHoldPanel(navio, cargasPatio, index === 0)}
  </article>`;
}

function render(estado) {
  mountShell({ activePage: 'principal', estado });

  const root = document.getElementById('page-root');
  const navios = estado.navios || [];
  const patio = estado.cargasPatio || [];
  const res = estado.resumoTerminal || {};
  const nextSeq = navios.length ? Math.max(...navios.map((n) => n.numeroSequencial || 0)) + 1 : 1;

  root.innerHTML = `
    <div class="page-header">
      <div>
        <h1 class="page-title">Visão geral do porto</h1>
        <p class="page-subtitle">Frota atracada com margem de segurança 90% ativa · ${navios.length} ${navios.length === 1 ? 'navio ativo' : 'navios ativos'} · ${patio.length} contêineres no pátio</p>
      </div>
    </div>

    <section class="kpi-bar" aria-label="Resumo operacional">
      <div class="kpi-bar-item">
        <div class="kpi-label">VALOR EMBARCADO (API)</div>
        <div class="kpi-val text-slate-blue">${escHtml(fmtBrl(res.valorEmbarcadoBrl))}</div>
        <div class="kpi-sub">${escHtml(fmtTon(res.toneladasEmbarcadas))} em ${navios.length} navios</div>
      </div>
      <div class="kpi-bar-item">
        <div class="kpi-label">VALOR NO CAIS (PÁTIO)</div>
        <div class="kpi-val">${escHtml(fmtBrl(res.valorNoCaisBrl))}</div>
        <div class="kpi-sub">${escHtml(fmtTon(res.toneladasPatio))} · ${patio.length} contêineres</div>
      </div>
      <div class="kpi-bar-item">
        <div class="kpi-label">SALDO LIVRE ATÉ 90%</div>
        <div class="kpi-val text-sage">${escHtml(fmtTon(res.capacidadeLivreFrota))}</div>
        <div class="kpi-sub">Disponível somado na frota</div>
      </div>
      <div class="kpi-bar-item">
        <div class="kpi-label">VALOR TOTAL TERMINAL</div>
        <div class="kpi-val text-slate-blue">${escHtml(fmtBrl(res.valorTotalTerminalBrl))}</div>
        <div class="kpi-sub">${escHtml(fmtTon(res.toneladasTotais))} totais ativos</div>
      </div>
    </section>

    <section>
      ${navios.length
        ? navios.map((n, i) => renderShipCard(n, patio, i)).join('')
        : `<div class="empty-state" style="margin-bottom:16px">
            <strong>Nenhum navio atracado no momento</strong>
            <span>Use "+ Navio" na barra superior ou o berço livre abaixo para iniciar embarques.</span>
          </div>`
      }
    </section>

    <section class="berth-open-banner">
      <div>
        <div class="bo-eyebrow">BERÇO 0${nextSeq} · DÁRSENA LIVRE PARA ATRACAÇÃO</div>
        <div class="bo-title">Pronto para receber NAV-${nextSeq} com pintura naval e margem legal 90%</div>
      </div>
      <a class="btn btn-secondary" href="./cadastro-navio.html">Atracar NAV-${nextSeq} →</a>
    </section>
  `;
}

async function init() {
  const ctx = await requireAuth();
  if (!ctx) return;
  render(ctx.estado);
}

init();
