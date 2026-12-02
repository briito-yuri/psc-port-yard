/* ==================== TELA 03: TRANSBORDO COM GUINDASTE ==================== */

import { api } from '../core/api.js';
import { requireAuth } from '../core/guard.js';
import { escHtml, fmtBrl, fmtBrlCompact, fmtNum, fmtTon, isSemCotacaoApi } from '../core/formatters.js';
import { mountShell } from '../components/shell.js';
import { renderBerthedShipSvg, renderCraneStageSvg, renderHazardDiamondSvg } from '../components/ship-svg.js';
import { showToast } from '../components/toast.js';

let currentEstado = null;
let origemId = '';
let destinoId = '';
let cargaId = '';

function syncSelection(estado) {
  const navios = estado.navios || [];
  if (navios.length < 2) return { origem: navios[0] || null, destino: null, carga: null };

  // Preferir um navio com carga como origem padrão (ex.: NAV-2 -> NAV-1 como no molde V9)
  let origem = navios.find((n) => n.idNavio === origemId);
  if (!origem) {
    const withLoads = navios.filter((n) => (n.cargas || []).length > 0);
    origem = withLoads.length > 1 ? withLoads[1] : (withLoads[0] || navios[0]);
    origemId = origem.idNavio;
  }

  let destino = navios.find((n) => n.idNavio === destinoId && n.idNavio !== origem.idNavio);
  if (!destino) {
    destino = navios.find((n) => n.idNavio !== origem.idNavio) || null;
    destinoId = destino ? destino.idNavio : '';
  }

  const cargasOrigem = origem.cargas || [];
  let carga = cargasOrigem.find((c) => c.idCarga === cargaId) || cargasOrigem[0] || null;
  cargaId = carga ? carga.idCarga : '';

  return { origem, destino, carga };
}

function render(estado) {
  currentEstado = estado;
  mountShell({ activePage: 'transbordo', estado });
  const root = document.getElementById('page-root');
  const navios = estado.navios || [];

  if (navios.length < 2) {
    root.innerHTML = `<div class="page-header">
        <div>
          <h1 class="page-title">Transbordo com guindaste</h1>
          <p class="page-subtitle">Transferência direta entre navios atracados com validação 90%</p>
        </div>
      </div>
      <div class="empty-state">
        <strong>São necessários pelo menos 2 navios atracados para operar transbordo</strong>
        <span>Cadastre outra embarcação para habilitar a ponte do guindaste entre berços.</span>
        <div style="margin-top:14px"><a class="btn btn-primary" href="./cadastro-navio.html">+ Cadastrar navio</a></div>
      </div>`;
    return;
  }

  const { origem, destino, carga } = syncSelection(estado);
  const pesoCarga = carga ? Number(carga.pesoCarga) : 0;
  const origAfter = +(Number(origem.pesoAtual) - pesoCarga).toFixed(2);
  const destAfter = +(Number(destino.pesoAtual) + pesoCarga).toFixed(2);
  const aprovado = Boolean(carga) && destAfter <= Number(destino.limiteSeguro) + 0.001;
  const destFreeAfter = +Math.max(0, Number(destino.limiteSeguro) - destAfter).toFixed(2);
  const destValAfter = +(Number(destino.valorTotalBrl) + (carga ? Number(carga.valorTotalBrl) : 0)).toFixed(2);

  // Simulação inversa para exibir alerta educativo como no molde V9
  const inverseCarga = (destino.cargas || [])[0] || null;
  const inverseBlocked = inverseCarga && (Number(origem.pesoAtual) + Number(inverseCarga.pesoCarga) > Number(origem.limiteSeguro) + 0.001);

  root.innerHTML = `
    <div class="page-header">
      <div>
        <h1 class="page-title">Transbordo com guindaste</h1>
        <p class="page-subtitle">${escHtml(origem.idNavio)} ${escHtml(origem.nome)} (Origem) → ${escHtml(destino.idNavio)} ${escHtml(destino.nome)} (Destino)${carga ? ` · Contêiner ${escHtml(carga.idCarga)} (${escHtml(fmtTon(carga.pesoCarga))})` : ''}</p>
      </div>
      <div>
        ${carga
          ? `<span class="pill ${aprovado ? 'pill-sage' : 'pill-danger'}">${aprovado ? 'APROVADO 90%' : 'BLOQUEADO 90%'}</span>`
          : `<span class="pill">SELECIONE UMA CARGA</span>`
        }
      </div>
    </div>

    <div class="transbordo-grid">
      <div>
        <div class="section-eyebrow" style="color:${escHtml(origem.corCascoHex)};margin-bottom:6px">
          ORIGEM · ${escHtml(origem.idNavio)} ${escHtml(origem.nome.toUpperCase())} · ${escHtml(fmtNum(origem.pesoAtual))} → ${escHtml(fmtNum(Math.max(0, origAfter)))} t
        </div>
        ${renderBerthedShipSvg(origem, { compact: true })}

        <!-- Palco do Guindaste -->
        <section class="crane-stage">
          <div>
            ${carga
              ? renderCraneStageSvg(carga, origem, destino)
              : `<div class="empty-state" style="padding:20px"><strong>Navio origem sem cargas</strong><span>Selecione outro navio de origem ou inverta a direção.</span></div>`
            }
          </div>
          <div class="crane-info-panel">
            <span class="crane-info-eyebrow">GUINDASTE · EM SUSPENSÃO</span>
            <div class="crane-info-route">
              ${escHtml(origem.idNavio)} → ${escHtml(destino.idNavio)} ${carga ? `<span class="text-slate-blue">(${isSemCotacaoApi(carga) ? 'Sem cotação API' : escHtml(fmtBrl(carga.valorTotalBrl))})</span>` : ''}
            </div>
            ${carga ? `
              <div class="crane-info-calc ${aprovado ? 'text-sage' : 'text-danger'}">
                ${escHtml(fmtNum(destino.pesoAtual))} + ${escHtml(fmtNum(pesoCarga))} = ${escHtml(fmtNum(destAfter))} t ${aprovado ? '≤' : '>'} ${escHtml(fmtNum(destino.limiteSeguro))} t · ${escHtml(destino.idNavio)} → ${escHtml(fmtBrlCompact(destValAfter))}
              </div>
              <div style="font-size:10.5px;color:var(--text-secondary)">Balanço suave pelo vento · trava automaticamente ao confirmar</div>
            ` : ''}
            <div class="crane-info-actions">
              <button type="button" class="btn btn-primary btn-sm" id="btn-confirm-transfer" ${!carga ? 'disabled' : ''}>
                Confirmar transbordo ↓
              </button>
              <button type="button" class="btn btn-secondary btn-sm" id="btn-invert-transfer">
                Inverter
              </button>
            </div>
          </div>
        </section>

        <div class="section-eyebrow" style="color:${escHtml(destino.corCascoHex)};margin:10px 0 6px">
          DESTINO · ${escHtml(destino.idNavio)} ${escHtml(destino.nome.toUpperCase())} · ${escHtml(fmtNum(destino.pesoAtual))} → ${escHtml(fmtNum(destAfter))} t (${escHtml(fmtNum(destFreeAfter))} t livres até 90%)
        </div>
        ${renderBerthedShipSvg(destino, { compact: true, previewCarga: carga })}

        ${inverseBlocked ? `<div class="inverse-warn-box">
          ${renderHazardDiamondSvg(16)}
          <div>
            <strong>Simulação inversa bloqueada (regra 90%)</strong>
            <span>${escHtml(inverseCarga.idCarga)} (${escHtml(fmtTon(inverseCarga.pesoCarga))}) de ${escHtml(destino.idNavio)} para ${escHtml(origem.idNavio)} somaria ${escHtml(fmtTon(Number(origem.pesoAtual) + Number(inverseCarga.pesoCarga)))} &gt; ${escHtml(fmtTon(origem.limiteSeguro))}.</span>
          </div>
        </div>` : ''}
      </div>

      <!-- Painel Lateral de Controle da Operação -->
      <aside class="card-surface panel-pad form-stack">
        <div class="section-eyebrow">CONFIGURAR TRANSBORDO</div>

        <div class="form-field">
          <label class="form-label" for="sel-origem">Navio de origem</label>
          <select id="sel-origem" class="form-select">
            ${navios.map((n) => `<option value="${escHtml(n.idNavio)}" ${n.idNavio === origem.idNavio ? 'selected' : ''}>${escHtml(n.idNavio)} · ${escHtml(n.nome)} (${n.quantidadeCargas} cargas)</option>`).join('')}
          </select>
        </div>

        <div class="form-field">
          <label class="form-label" for="sel-carga">Contêiner no porão de origem</label>
          <select id="sel-carga" class="form-select" ${(origem.cargas || []).length === 0 ? 'disabled' : ''}>
            ${(origem.cargas || []).length
              ? origem.cargas.map((c) => `<option value="${escHtml(c.idCarga)}" ${carga && c.idCarga === carga.idCarga ? 'selected' : ''}>${escHtml(c.idCarga)} · ${escHtml(c.descricaoCarga)} (${escHtml(fmtTon(c.pesoCarga))})</option>`).join('')
              : `<option value="">Sem cargas embarcadas</option>`
            }
          </select>
        </div>

        <div class="form-field">
          <label class="form-label" for="sel-destino">Navio de destino</label>
          <select id="sel-destino" class="form-select">
            ${navios.filter((n) => n.idNavio !== origem.idNavio).map((n) => `<option value="${escHtml(n.idNavio)}" ${n.idNavio === destino.idNavio ? 'selected' : ''}>${escHtml(n.idNavio)} · ${escHtml(n.nome)} (livre ${escHtml(fmtTon(n.capacidadeDisponivel))})</option>`).join('')}
          </select>
        </div>

        <div class="sidebar-divider"></div>

        <div class="api-calc-box">
          <div class="api-calc-rate">BALANÇO DE MARGEM 90%</div>
          <div class="api-calc-total">${escHtml(destino.idNavio)}: ${escHtml(fmtNum(destino.pesoAtual))} → ${escHtml(fmtNum(destAfter))} t</div>
          <div class="api-calc-note">Limite seguro do destino: ${escHtml(fmtTon(destino.limiteSeguro))} · ${aprovado ? 'Operação liberada' : 'Excede limite legal'}</div>
        </div>
      </aside>
    </div>
  `;

  document.getElementById('sel-origem')?.addEventListener('change', (e) => {
    origemId = e.target.value;
    cargaId = '';
    if (destinoId === origemId) destinoId = '';
    render(currentEstado);
  });

  document.getElementById('sel-destino')?.addEventListener('change', (e) => {
    destinoId = e.target.value;
    render(currentEstado);
  });

  document.getElementById('sel-carga')?.addEventListener('change', (e) => {
    cargaId = e.target.value;
    render(currentEstado);
  });

  document.getElementById('btn-invert-transfer')?.addEventListener('click', () => {
    const tmp = origemId;
    origemId = destinoId;
    destinoId = tmp;
    cargaId = '';
    render(currentEstado);
  });

  document.getElementById('btn-confirm-transfer')?.addEventListener('click', async () => {
    if (!carga) return;
    const btn = document.getElementById('btn-confirm-transfer');
    if (btn) btn.disabled = true;

    const swayEl = root.querySelector('.crane-sway-load');
    if (swayEl) {
      swayEl.classList.add('is-settling');
    }

    try {
      const [resp] = await Promise.all([
        api.transbordo(origem.idNavio, destino.idNavio, carga.idCarga),
        new Promise((resolve) => window.setTimeout(resolve, 450)),
      ]);
      showToast(resp.mensagem || 'Transbordo concluído!', 'success');
      cargaId = '';
      render(resp.estado || await api.getEstado());
    } catch (err) {
      if (swayEl) swayEl.classList.remove('is-settling');
      showToast(err.message || 'Transbordo recusado pela regra 90%.', 'error');
      if (err.estado) {
        render(err.estado);
      } else if (btn) {
        btn.disabled = false;
      }
    }
  });
}

async function init() {
  const ctx = await requireAuth();
  if (!ctx) return;
  render(ctx.estado);
}

init();
