/* ==================== SHELL GLOBAL V10 (TOPBAR + SIDEBAR RETRÁTIL + MOBILE TABBAR 6 ABAS) ==================== */

import { api, isDemoMode } from '../core/api.js';
import { escHtml, fmtBrlCompact, fmtNum, fmtTon } from '../core/formatters.js';
import { renderHazardDiamondSvg } from './ship-svg.js';
import { showToast } from './toast.js';

const SIDEBAR_STORAGE_KEY = 'psc_porto_sidebar_collapsed';
let fullWidthSidebarOpen = false;
let activeDrawerKeyHandler = null;
let activeDrawerResizeHandler = null;

const ANCHOR_SVG = `<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
  <circle cx="12" cy="5" r="2.5"/>
  <line x1="12" y1="7.5" x2="12" y2="21"/>
  <path d="M5 12H2a10 10 0 0 0 20 0h-3"/>
  <line x1="9" y1="10" x2="15" y2="10"/>
</svg>`;

const ICONS = {
  grid: `<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/></svg>`,
  ship: `<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M2 20c2 0 3-1 5-1s3 1 5 1 3-1 5-1 3 1 5 1"/><path d="M4 17l2-7h12l2 7"/><path d="M9 10V6h6v4"/></svg>`,
  transfer: `<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M7 16V4m0 0L3 8m4-4l4 4"/><path d="M17 8v12m0 0l4-4m-4 4l-4-4"/></svg>`,
  box: `<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M21 8l-9-5-9 5v8l9 5 9-5V8z"/><path d="M3 8l9 5 9-5"/><path d="M12 13v9"/></svg>`,
  chart: `<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M4 20h16"/><rect x="5" y="11" width="3.5" height="6" rx="1"/><rect x="10.25" y="6" width="3.5" height="11" rx="1"/><rect x="15.5" y="9" width="3.5" height="8" rx="1"/></svg>`,
  shield: `<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/></svg>`,
  menu: `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><line x1="3" y1="6" x2="21" y2="6"/><line x1="3" y1="12" x2="21" y2="12"/><line x1="3" y1="18" x2="21" y2="18"/></svg>`,
  logout: `<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><polyline points="16 17 21 12 16 7"/><line x1="21" y1="12" x2="9" y2="12"/></svg>`,
};

/* Ordem oficial V10: Principal · Pátio · Convés · Transbordo · Dashboard · Auditoria */
const TOPBAR_TABS = [
  { id: 'principal', label: 'Principal', href: './principal.html' },
  { id: 'patio', label: 'Pátio', href: './patio.html' },
  { id: 'conves', label: 'Convés', href: './conves.html' },
  { id: 'transbordo', label: 'Transbordo', href: './transbordo.html' },
  { id: 'dashboard', label: 'Dashboard', href: './dashboard.html' },
  { id: 'auditoria', label: 'Auditoria', href: './auditoria.html' },
];

/* 6 abas limpas na Tabbar Mobile V10 */
const MOBILE_TABS = [
  { id: 'principal', label: 'Principal', href: './principal.html', icon: 'grid' },
  { id: 'patio', label: 'Pátio', href: './patio.html', icon: 'box' },
  { id: 'conves', label: 'Convés', href: './conves.html', icon: 'ship' },
  { id: 'transbordo', label: 'Transb.', href: './transbordo.html', icon: 'transfer' },
  { id: 'dashboard', label: 'Dash', href: './dashboard.html', icon: 'chart' },
  { id: 'auditoria', label: 'Audit.', href: './auditoria.html', icon: 'shield' },
];

function readOperationalCollapsed() {
  try {
    return localStorage.getItem(SIDEBAR_STORAGE_KEY) === '1';
  } catch {
    return false;
  }
}

function writeOperationalCollapsed(collapsed) {
  try {
    localStorage.setItem(SIDEBAR_STORAGE_KEY, collapsed ? '1' : '0');
  } catch {
    // ignore storage quota errors
  }
}

/**
 * Calcula o estado real do Semáforo Sóbrio da API (● Online / ● Instável / ● Offline).
 */
export function resolveApiStatus(estado) {
  const apiAtiva = estado?.apiAtiva || null;
  const curto = String(estado?.statusApiCurto || '').trim();
  const completo = String(estado?.statusApiCompleto || curto || 'Sem sincronização recente').trim();
  const lower = curto.toLowerCase();
  const latencia = Number(apiAtiva?.ultimaLatenciaMs) || 0;
  const apiName = apiAtiva?.nome || 'API de Cotações';

  const isOffline = (apiAtiva && apiAtiva.conectada === false)
    || lower.includes('desconectada')
    || lower.includes('offline');

  if (isOffline) {
    return {
      state: 'offline',
      label: 'Offline',
      cls: 'status-offline',
      tooltip: `${apiName} · Offline (${completo})`,
    };
  }

  const isUnstable = isDemoMode()
    || lower.includes('fallback')
    || lower.includes('demo')
    || lower.includes('instável')
    || lower.includes('instavel')
    || latencia > 1500;

  if (isUnstable) {
    const reason = isDemoMode()
      ? 'Modo demonstração local'
      : latencia > 1500
        ? `Latência elevada (${latencia} ms)`
        : 'Fallback local ativo';
    return {
      state: 'instavel',
      label: 'Instável',
      cls: 'status-instavel',
      tooltip: `${apiName} · ${reason} · ${completo}`,
    };
  }

  return {
    state: 'online',
    label: 'Online',
    cls: 'status-online',
    tooltip: `${apiName} · ${completo}${latencia ? ` (${latencia} ms)` : ''}`,
  };
}

function renderDemoBanner() {
  if (!isDemoMode()) return '';
  return `<div class="demo-banner" role="status">
    <span><strong>Modo Demonstração Local:</strong> servidor Java não detectado em <code>localhost:8080</code>. Regras oficiais (90%, API de cotações e paleta naval V10) ativas em memória.</span>
    <button type="button" class="btn-link-inline" id="btn-retry-server">Reconectar</button>
  </div>`;
}

function renderTopbar(activePage, estado, fullWidth) {
  const apiStatus = resolveApiStatus(estado);

  const tabsHtml = TOPBAR_TABS.map((t) => {
    const active = t.id === activePage ? ' active' : '';
    return `<a class="nav-switch-link${active}" href="${t.href}">${t.label}</a>`;
  }).join('');

  const openSidebarBtn = fullWidth
    ? `<button type="button" class="topbar-sidebar-open-btn" id="btn-topbar-open-sidebar" title="Abrir barra lateral" aria-label="Abrir barra lateral">» Barra lateral</button>`
    : '';

  return `<header class="topbar">
    <div class="topbar-left-group">
      <button type="button" class="mobile-menu-btn" id="btn-mobile-menu" title="Abrir menu" aria-label="Abrir menu lateral" aria-expanded="false">
        ${ICONS.menu}
      </button>
      ${openSidebarBtn}
      <a class="topbar-brand-zone" href="./principal.html">
        <span class="brand-icon-box">${ANCHOR_SVG}</span>
        <span class="brand-text">
          <strong>PSC Porto</strong>
          <small>Mesa de Estiva</small>
        </span>
      </a>
    </div>

    <nav class="nav-switcher" aria-label="Navegação principal">
      ${tabsHtml}
    </nav>

    <div class="topbar-right">
      <a class="topbar-api-pill ${apiStatus.cls}" href="./apis.html" title="${escHtml(apiStatus.tooltip)}">
        <span class="api-status-dot" aria-hidden="true"></span>
        <span>${escHtml(apiStatus.label)}</span>
      </a>
      <div class="topbar-actions">
        <a class="topbar-btn primary-dark${activePage === 'apis' ? ' active' : ''}" href="./apis.html">+ APIs</a>
        <a class="topbar-btn btn-white${activePage === 'cadastro-navio' ? ' active' : ''}" href="./cadastro-navio.html">+ Navio</a>
        <a class="topbar-btn primary-dark${activePage === 'cadastro-carga' ? ' active' : ''}" href="./cadastro-carga.html">+ Carga</a>
        <a class="topbar-btn btn-white${activePage === 'funcionarios' ? ' active' : ''}" href="./funcionarios.html">+ Funcionário</a>
        <button type="button" class="topbar-btn logout-btn" id="btn-shell-logout" title="Salvar e travar PatioPortuario.xlsx" aria-label="Encerrar sessão">
          ${ICONS.logout}
        </button>
      </div>
    </div>
  </header>`;
}

function renderFleetSidebar(activePage, estado, activeNavioId = '') {
  const navios = estado?.navios || [];
  const resumo = estado?.resumoTerminal || {};
  const audit = estado?.auditoria || {};
  const op = estado?.sessao?.operador || null;
  const nextSeq = navios.length ? Math.max(...navios.map((n) => n.numeroSequencial || 0)) + 1 : 1;

  const shipsHtml = navios.map((n) => {
    const isSel = activePage === 'conves' && activeNavioId === n.idNavio;
    const pct = Math.round(n.percentualOcupacao || 0);
    const pctColor = pct >= 85 ? 'text-danger' : 'text-sage';
    return `<a class="side-ship-item${isSel ? ' active' : ''}" href="./conves.html?navio=${encodeURIComponent(n.idNavio)}">
      <div class="side-ship-row">
        <span class="side-ship-name">
          <span class="dot dot-md" style="background:${escHtml(n.corCascoHex || '#1E3A5F')}"></span>
          <span>${escHtml(n.idNavio)} · ${escHtml(n.nome)}</span>
        </span>
        <span class="side-ship-pct ${pctColor}">${pct}%</span>
      </div>
      <div class="side-ship-meta">
        <span>${Math.round(n.pesoAtual || 0)}/${Math.round(n.limiteSeguro || 0)} t · <span class="side-ship-val">${escHtml(fmtBrlCompact(n.valorTotalBrl))}</span></span>
        ${n.possuiCargaPerigosa ? renderHazardDiamondSvg(12) : ''}
      </div>
    </a>`;
  }).join('');

  const railShipsHtml = navios.map((n) => {
    const isSel = activePage === 'conves' && activeNavioId === n.idNavio;
    const pct = Math.round(n.percentualOcupacao || 0);
    return `<a class="sidebar-rail-ship${isSel ? ' active' : ''}" href="./conves.html?navio=${encodeURIComponent(n.idNavio)}" title="${escHtml(n.idNavio)} · ${escHtml(n.nome)} (${pct}%)">
      <span class="sidebar-rail-ship-dot" style="background:${escHtml(n.corCascoHex || '#1E3A5F')}"></span>
    </a>`;
  }).join('');

  const freeBreakdown = navios
    .slice(0, 3)
    .map((n) => `${n.idNavio}: ${fmtNum(n.capacidadeDisponivel).replace(',00', '')} t`)
    .join(' · ');

  const embarcadasCount = navios.reduce((s, n) => s + (n.quantidadeCargas || 0), 0);

  return `<div class="mobile-drawer-backdrop" id="mobile-drawer-backdrop" aria-hidden="true"></div>
  <aside class="fleet-sidebar" aria-label="Frota no Porto">
    <!-- Faixa fina de 56px quando recolhida nas telas operacionais -->
    <div class="sidebar-rail-collapsed">
      <button type="button" class="sidebar-toggle-btn" id="btn-sidebar-expand" title="Abrir barra lateral" aria-label="Abrir barra lateral">»</button>
      <div class="sidebar-rail-divider"></div>
      <a class="sidebar-rail-btn${activePage === 'principal' ? ' active' : ''}" href="./principal.html" title="Todos os navios" aria-label="Todos os navios">
        ${ICONS.grid}
      </a>
      ${railShipsHtml}
      <div class="sidebar-rail-divider"></div>
      <a class="sidebar-rail-btn${activePage === 'personalizar-navio' ? ' active' : ''}" href="./personalizar-navio.html" title="Personalizar navio" aria-label="Personalizar navio">
        ${ICONS.ship}
      </a>
      <a class="sidebar-rail-btn${activePage === 'personalizar-carga' ? ' active' : ''}" href="./personalizar-carga.html" title="Personalizar contêiner" aria-label="Personalizar contêiner">
        ${ICONS.box}
      </a>
    </div>

    <!-- Conteúdo completo da Barra Lateral (272px Desktop / Drawer Mobile) -->
    <div class="sidebar-expanded-content">
      <div class="mobile-drawer-head">
        <a class="mobile-drawer-brand" href="./principal.html">
          <span class="brand-icon-box">${ANCHOR_SVG}</span>
          <span class="brand-text">
            <strong>PSC Porto</strong>
          </span>
        </a>
        <button type="button" class="mobile-drawer-close" id="btn-drawer-close" aria-label="Fechar menu">×</button>
      </div>

      <div class="mobile-drawer-quick" aria-label="Ações rápidas">
        <a class="side-action-link${activePage === 'apis' ? ' active' : ''}" href="./apis.html">+ APIs</a>
        <a class="side-action-link${activePage === 'cadastro-navio' ? ' active' : ''}" href="./cadastro-navio.html">+ Navio</a>
        <a class="side-action-link${activePage === 'cadastro-carga' ? ' active' : ''}" href="./cadastro-carga.html">+ Carga</a>
        <a class="side-action-link${activePage === 'funcionarios' ? ' active' : ''}" href="./funcionarios.html">+ Funcionário</a>
      </div>

      <div class="sidebar-head-row">
        <div class="sidebar-label">Frota no Porto</div>
        <button type="button" class="sidebar-toggle-btn" id="btn-sidebar-collapse" title="Recolher barra lateral" aria-label="Recolher barra lateral">«</button>
      </div>

      <a class="side-all-btn${activePage === 'principal' ? ' active' : ''}" href="./principal.html">
        <span class="side-all-icon">${ICONS.grid}</span>
        <span>Todos os navios</span>
        <span class="side-all-pill">${navios.length} ${navios.length === 1 ? 'ativo' : 'ativos'}</span>
      </a>

      <div class="sidebar-fleet-list">
        ${shipsHtml}
        <a class="side-berth-free" href="./cadastro-navio.html">
          Berço 0${nextSeq} · Livre (+ Cadastrar)
        </a>
      </div>

      <div class="sidebar-divider"></div>
      <div class="sidebar-label">Personalização</div>

      <a class="side-action-link${activePage === 'personalizar-navio' ? ' active' : ''}" href="./personalizar-navio.html">
        ${ICONS.ship}
        <span>Personalizar navio</span>
      </a>
      <a class="side-action-link${activePage === 'personalizar-carga' ? ' active' : ''}" href="./personalizar-carga.html">
        ${ICONS.box}
        <span>Personalizar contêiner</span>
      </a>

      <div class="sidebar-divider"></div>
      <div class="sidebar-label">Resumo da Frota</div>

      <div class="side-fleet-card">
        <span class="sf-label">Saldo livre até 90%</span>
        <strong class="sf-value">${escHtml(fmtTon(resumo.capacidadeLivreFrota || 0))}</strong>
        <span class="sf-sub">${escHtml(freeBreakdown || 'Nenhum navio atracado')}</span>
        <span class="sf-count">${embarcadasCount} ${embarcadasCount === 1 ? 'carga embarcada' : 'cargas embarcadas'}</span>
      </div>

      <div class="sidebar-bottom">
        <div class="imo-legend">
          ${renderHazardDiamondSvg(12)}
          <span>Losango = Carga Perigosa (IMO)</span>
        </div>
        <div class="sidebar-divider"></div>
        <div class="sidebar-audit-box">
          <span class="sa-title">AUDITORIAPORTO</span>
          <strong class="sa-total">${escHtml(fmtTon(audit.transportadoPortoTotal || resumo.toneladasEmbarcadas || 0))}</strong>
          <span class="sa-values">Embarcado: <span class="sa-emb">${escHtml(fmtBrlCompact(resumo.valorEmbarcadoBrl))}</span> · Cais: ${escHtml(fmtBrlCompact(resumo.valorNoCaisBrl))}</span>
          <a class="sa-status" href="./dashboard.html">API Cotações ativa · Regra 90% →</a>
        </div>
        ${op ? `<div class="sidebar-operator" title="${escHtml(op.patioTurno || '')}">
          <div style="min-width:0">
            <strong>${escHtml(op.nome)}</strong>
            <span>${escHtml(op.matricula)} · ${escHtml(op.perfil || 'OPERADOR')}</span>
            ${op.patioTurno ? `<span style="display:block;font-family:var(--font-sans);color:var(--text-secondary);white-space:nowrap;overflow:hidden;text-overflow:ellipsis;margin-top:2px">${escHtml(op.patioTurno)}</span>` : ''}
          </div>
          <button type="button" class="btn btn-secondary btn-sm" id="btn-sidebar-logout">Sair</button>
        </div>` : `<div class="mobile-drawer-logout-fallback">
          <button type="button" class="btn btn-secondary btn-sm btn-block" id="btn-sidebar-logout">Sair</button>
        </div>`}
      </div>
    </div>
  </aside>`;
}

function renderMobileTabbar(activePage) {
  return `<nav class="mobile-tabbar" aria-label="Navegação mobile">
    ${MOBILE_TABS.map((t) => `
      <a class="mob-tab${t.id === activePage ? ' active' : ''}" href="${t.href}">
        ${ICONS[t.icon]}
        <span>${t.label}</span>
      </a>
    `).join('')}
  </nav>`;
}

function applySidebarState(fullWidth, collapsed) {
  document.body.classList.remove('no-sidebar');
  document.body.classList.toggle('fullwidth-page', Boolean(fullWidth));
  document.body.classList.toggle('sidebar-collapsed', Boolean(collapsed));
}

async function handleLogout() {
  try {
    await api.logout();
    window.location.replace('./login.html');
  } catch (err) {
    showToast(err.message || 'Erro ao encerrar sessão.', 'error');
  }
}

/**
 * Monta o Shell V10 Monocromático Fluido na página atual.
 * @param {object} config { activePage, estado, fullWidth, activeNavioId }
 */
export function mountShell({ activePage, estado, fullWidth = false, activeNavioId = '' }) {
  const isCollapsed = fullWidth ? !fullWidthSidebarOpen : readOperationalCollapsed();
  applySidebarState(fullWidth, isCollapsed);

  const topSlot = document.getElementById('shell-topbar');
  if (topSlot) {
    topSlot.innerHTML = renderDemoBanner() + renderTopbar(activePage, estado, fullWidth);
  }

  const sideSlot = document.getElementById('shell-sidebar');
  if (sideSlot) {
    sideSlot.innerHTML = renderFleetSidebar(activePage, estado, activeNavioId);
  }

  const mobSlot = document.getElementById('shell-mobile-nav');
  if (mobSlot) {
    mobSlot.innerHTML = renderMobileTabbar(activePage);
  }

  const collapseSidebar = () => {
    if (fullWidth) {
      fullWidthSidebarOpen = false;
    } else {
      writeOperationalCollapsed(true);
    }
    applySidebarState(fullWidth, true);
  };

  const expandSidebar = () => {
    if (fullWidth) {
      fullWidthSidebarOpen = true;
    } else {
      writeOperationalCollapsed(false);
    }
    applySidebarState(fullWidth, false);
  };

  const openMobileDrawer = () => {
    document.body.classList.add('mobile-drawer-open');
    document.body.style.overflow = 'hidden';
    document.getElementById('btn-mobile-menu')?.setAttribute('aria-expanded', 'true');
  };

  const closeMobileDrawer = () => {
    document.body.classList.remove('mobile-drawer-open');
    document.body.style.overflow = '';
    document.getElementById('btn-mobile-menu')?.setAttribute('aria-expanded', 'false');
  };

  closeMobileDrawer();

  if (activeDrawerKeyHandler) {
    document.removeEventListener('keydown', activeDrawerKeyHandler);
  }
  activeDrawerKeyHandler = (e) => {
    if (e.key === 'Escape' && document.body.classList.contains('mobile-drawer-open')) {
      closeMobileDrawer();
    }
  };
  document.addEventListener('keydown', activeDrawerKeyHandler);

  if (activeDrawerResizeHandler) {
    window.removeEventListener('resize', activeDrawerResizeHandler);
  }
  activeDrawerResizeHandler = () => {
    if (window.innerWidth > 900 && document.body.classList.contains('mobile-drawer-open')) {
      closeMobileDrawer();
    }
  };
  window.addEventListener('resize', activeDrawerResizeHandler);

  document.getElementById('btn-mobile-menu')?.addEventListener('click', openMobileDrawer);
  document.getElementById('btn-drawer-close')?.addEventListener('click', closeMobileDrawer);
  document.getElementById('mobile-drawer-backdrop')?.addEventListener('click', closeMobileDrawer);
  document.getElementById('btn-sidebar-collapse')?.addEventListener('click', collapseSidebar);
  document.getElementById('btn-sidebar-expand')?.addEventListener('click', expandSidebar);
  document.getElementById('btn-topbar-open-sidebar')?.addEventListener('click', expandSidebar);
  document.getElementById('btn-shell-logout')?.addEventListener('click', handleLogout);
  document.getElementById('btn-sidebar-logout')?.addEventListener('click', handleLogout);
  document.getElementById('btn-retry-server')?.addEventListener('click', () => window.location.reload());
}
