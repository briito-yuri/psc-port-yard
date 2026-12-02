/* ==================== TELA 09: AUDITORIA & DESPACHO (V10 MONOCROMÁTICO FLUIDO) ==================== */

import { api } from '../core/api.js';
import { requireAuth } from '../core/guard.js';
import { escHtml, fmtBrl, fmtNum, fmtPct, fmtTon } from '../core/formatters.js';
import { mountShell } from '../components/shell.js';
import { showToast } from '../components/toast.js';

function eventColorClass(evento) {
  const ev = String(evento || '').toUpperCase();
  if (ev.includes('BLOQ')) return 'text-danger';
  if (ev.includes('TRANSB') || ev.includes('API')) return 'text-slate-blue';
  if (ev.includes('DESC') && !ev.includes('DESP')) return 'text-warning';
  if (ev.includes('DESP') || ev.includes('EMBARQ')) return 'text-sage';
  return '';
}

function render(estado) {
  mountShell({ activePage: 'auditoria', estado });
  const root = document.getElementById('page-root');

  const audit = estado.auditoria || {};
  const navios = estado.navios || [];
  const patio = estado.cargasPatio || [];
  const extrato = audit.extrato || [];

  const totalImo = [
    ...patio,
    ...navios.flatMap((n) => n.cargas || []),
  ].filter((c) => c.perigosa).length;

  root.innerHTML = `
    <div class="page-header">
      <div>
        <h1 class="page-title">Auditoria &amp; Despacho</h1>
        <p class="page-subtitle">Controle consolidado da AuditoriaPorto · Margem legal fixa em 90,0%</p>
      </div>
    </div>

    <section class="kpi-bar" aria-label="Resumo de conformidade">
      <div class="kpi-bar-item">
        <div class="kpi-label">MARGEM LEGAL</div>
        <div class="kpi-val text-danger">90,0% máx.</div>
      </div>
      <div class="kpi-bar-item">
        <div class="kpi-label">TOTAL TRANSPORTADO</div>
        <div class="kpi-val">${escHtml(fmtTon(audit.transportadoPortoTotal || 0))}</div>
      </div>
      <div class="kpi-bar-item">
        <div class="kpi-label">NAVIOS DESPACHADOS</div>
        <div class="kpi-val text-sage">${String(audit.naviosDespachadosTotal || 0).padStart(2, '0')} navio(s)</div>
      </div>
      <div class="kpi-bar-item">
        <div class="kpi-label">CARGAS PERIGOSAS</div>
        <div class="kpi-val text-danger">${String(totalImo).padStart(2, '0')} ativas</div>
      </div>
      <div class="kpi-bar-item">
        <div class="kpi-label">ESTORNOS DESCARGA</div>
        <div class="kpi-val text-warning">${escHtml(fmtTon(audit.estornosDescargaTotal || 0))}</div>
      </div>
    </section>

    <div class="audit-grid">
      <div>
        <div class="section-eyebrow" style="margin-bottom:8px">EXTRATO CRONOLÓGICO DA AUDITORIAPORTO</div>
        <div class="card" style="overflow:hidden">
          <table class="data-table">
            <thead>
              <tr>
                <th>HORA</th>
                <th>EVENTO</th>
                <th>OPERAÇÃO</th>
                <th class="col-right">DELTA</th>
              </tr>
            </thead>
            <tbody>
              ${extrato.length ? extrato.map((r) => {
                const cls = eventColorClass(r.evento);
                return `<tr>
                  <td class="mono text-muted" style="font-size:11px;white-space:nowrap">${escHtml(r.hora || '--:--')}</td>
                  <td class="mono ${cls}" style="font-size:10px;font-weight:700;white-space:nowrap">${escHtml(r.evento)}</td>
                  <td>${escHtml(r.operacao)}</td>
                  <td class="col-right mono ${cls}" style="font-size:11px;font-weight:700;white-space:nowrap">${escHtml(r.deltaTexto || 'ok')}</td>
                </tr>`;
              }).join('') : `<tr><td colspan="4" style="text-align:center;color:var(--text-muted);padding:24px">Nenhum evento registrado na sessão atual.</td></tr>`}
            </tbody>
          </table>
        </div>
      </div>

      <div>
        <div class="section-eyebrow" style="margin-bottom:8px">DESPACHO SEGURO &amp; GESTÃO DE BERÇOS</div>
        <div class="form-stack">
          ${navios.length ? navios.map((n) => {
            const hasCargo = (n.quantidadeCargas || 0) > 0;
            return `<article class="dispatch-card">
              <div style="display:flex;align-items:center;justify-content:space-between;gap:8px">
                <span style="display:inline-flex;align-items:center;gap:8px;font-weight:700">
                  <span class="dot dot-md" style="background:${escHtml(n.corCascoHex)}"></span>
                  ${escHtml(n.idNavio)} · ${escHtml(n.nome)}
                </span>
                <span class="pill ${hasCargo ? 'pill-sage' : ''}">${hasCargo ? 'PRONTO P/ DESPACHO' : 'BERÇO VAZIO'}</span>
              </div>
              <div class="mono" style="font-size:11px;color:var(--text-secondary)">
                ${escHtml(fmtNum(n.pesoAtual))} / ${escHtml(fmtNum(n.limiteSeguro))} t (${escHtml(fmtPct(n.percentualOcupacao))}) · <span class="text-slate-blue" style="font-weight:700">${escHtml(fmtBrl(n.valorTotalBrl))}</span>
              </div>
              <div style="display:flex;gap:8px">
                ${hasCargo
                  ? `<button type="button" class="btn btn-dark btn-sm" style="flex:1" data-audit-dispatch="${escHtml(n.idNavio)}">Despachar ${escHtml(n.idNavio)} →</button>`
                  : `<button type="button" class="btn btn-danger-outline btn-sm" style="flex:1" data-audit-remove="${escHtml(n.idNavio)}">Remover navio vazio</button>`
                }
                <a class="btn btn-secondary btn-sm" href="./conves.html?navio=${encodeURIComponent(n.idNavio)}">Convés</a>
              </div>
            </article>`;
          }).join('') : `<div class="empty-state"><strong>Nenhum navio atracado</strong><span>Todos os navios já foram despachados.</span></div>`}

          <div class="inline-alert">
            <strong>Bloqueios pela regra 90%:</strong> <span class="mono" style="font-weight:700">${audit.bloqueiosMargemTotal || 0}</span> tentativa(s) recusada(s) automaticamente nesta operação.
          </div>
        </div>
      </div>
    </div>
  `;

  root.querySelectorAll('[data-audit-dispatch]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const id = btn.dataset.auditDispatch;
      if (!window.confirm(`Confirmar despacho oficial de ${id}?`)) return;
      try {
        const resp = await api.despacharNavio(id);
        showToast(resp.mensagem || `Navio ${id} despachado!`, 'success');
        render(resp.estado || await api.getEstado());
      } catch (err) {
        showToast(err.message || 'Erro ao despachar navio.', 'error');
      }
    });
  });

  root.querySelectorAll('[data-audit-remove]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const id = btn.dataset.auditRemove;
      if (!window.confirm(`Remover o navio vazio ${id} do berço?`)) return;
      try {
        const resp = await api.removerNavioVazio(id);
        showToast(resp.mensagem || `Navio ${id} removido.`, 'success');
        render(resp.estado || await api.getEstado());
      } catch (err) {
        showToast(err.message || 'Erro ao remover navio.', 'error');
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
