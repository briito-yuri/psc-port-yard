/* ==================== TELA 11: APIS DE COTAÇÃO & INTEGRAÇÕES (FULL-WIDTH, SEM SIDEBAR) ==================== */

import { api } from '../core/api.js';
import { requireAuth } from '../core/guard.js';
import { escHtml, isSemCotacaoApi } from '../core/formatters.js';
import { mountShell, resolveApiStatus } from '../components/shell.js';
import { showToast } from '../components/toast.js';

let currentEstado = null;
let currentApis = null;
let selectedUnit = 'REAIS_POR_TONELADA';
let lastTestPreview = {
  online: true,
  statusLine: 'HTTP 200 OK · Conectada · 118 ms',
  jsonLines: [
    '{ "soja": 2150.00, "minerio": 580.00, "arroz": 3400.00,',
    '  "cafe": 18600.00, "carne": 22400.00, "combustivel": 4800.00 }',
  ],
};

function renderProviderCard(p) {
  return `<article class="api-provider-card${p.ativa ? ' active' : ''}">
    <div style="display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap">
      <div style="display:flex;align-items:center;gap:8px">
        <span class="dot dot-md ${p.ativa ? 'dot-green' : 'dot-blue'}"></span>
        <strong style="font-size:14px">${escHtml(p.nome)}</strong>
        <span class="mono text-muted" style="font-size:10px">${escHtml(p.idApi)}</span>
      </div>
      <span class="pill ${p.ativa ? 'pill-accent' : ''}">${p.ativa ? 'FONTE ATIVA' : 'STANDBY'}</span>
    </div>

    <div class="api-provider-url">${escHtml(p.urlEndpoint)}</div>
    <div style="font-size:11px;color:var(--text-secondary);margin-top:6px">
      Unidade: <strong>${escHtml(p.unidadeSimbolo || 'R$/t')}</strong> · Campo JSON: <code class="mono">${escHtml(p.campoJsonValor || 'valor')}</code> · Latência: <strong class="mono">${p.ultimaLatenciaMs || 0} ms</strong> · Intervalo: ${p.intervaloMinutos || 15} min
    </div>

    <div class="api-provider-foot">
      <span class="pill ${p.conectada ? 'pill-success' : 'pill-warning'}">
        <span class="dot dot-sm ${p.conectada ? 'dot-green' : 'dot-amber'}"></span>
        <span>${p.conectada ? 'Conectada' : 'Fallback local'}</span>
      </span>

      <div style="display:flex;gap:8px;flex-wrap:wrap">
        <button type="button" class="btn btn-secondary btn-sm" data-test-api="${escHtml(p.idApi)}">Testar endpoint</button>
        ${!p.ativa ? `<button type="button" class="btn btn-primary btn-sm" data-activate-api="${escHtml(p.idApi)}">Ativar fonte</button>` : ''}
        <button type="button" class="btn btn-danger-outline btn-sm" data-remove-api="${escHtml(p.idApi)}">Remover</button>
      </div>
    </div>
  </article>`;
}

function render(estado, apisData) {
  currentEstado = estado;
  currentApis = apisData;
  mountShell({ activePage: 'apis', estado, fullWidth: true });

  const root = document.getElementById('page-root');
  const provedores = apisData?.provedores || estado.apis || [];
  const cotacoes = apisData?.cotacoes || estado.cotacoes || [];
  const ativa = provedores.find((p) => p.ativa) || provedores[0];
  const apiStatus = resolveApiStatus(estado);
  const cotacoesCodes = new Set(
    cotacoes.map((q) => String(q.codigoCommodity || '').trim().toUpperCase()).filter(Boolean),
  );
  const semCotacaoCargas = [
    ...(estado.cargasPatio || []),
    ...(estado.navios || []).flatMap((n) => n.cargas || []),
  ].filter((c) => isSemCotacaoApi(c) && !cotacoesCodes.has(String(c.codigoCommodity || '').trim().toUpperCase()));

  root.innerHTML = `
    <div class="page-header">
      <div>
        <h1 class="page-title">APIs de Cotação &amp; Fontes de Preço</h1>
        <p class="page-subtitle">Selecione de qual API o terminal puxa os preços por tonelada/kg ou cadastre um novo provedor personalizado</p>
      </div>
      <span class="topbar-api-pill ${apiStatus.cls}" style="height:30px;padding:0 12px" title="${escHtml(apiStatus.tooltip)}">
        <span class="api-status-dot"></span>
        <span>${escHtml(apiStatus.label)} · ${escHtml(ativa ? ativa.nome : 'Referência')}</span>
      </span>
    </div>

    <div class="apis-grid">
      <!-- Coluna Esquerda: Provedores Configurados + Mapeamento de Commodities -->
      <div>
        <div class="section-eyebrow" style="margin-bottom:10px">FONTES DE API CONFIGURADAS (ATIVAR OU TESTAR)</div>
        ${provedores.map(renderProviderCard).join('')}

        <section class="card-surface panel-pad" style="margin-top:16px">
          <div style="display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap">
            <span class="section-eyebrow" style="color:var(--text-secondary)">MATERIAIS SINCRONIZADOS NO TERMINAL (${cotacoes.length})</span>
            <span class="pill pill-success" style="height:22px;font-size:9px">Somente cargas cadastradas</span>
          </div>
          <div class="api-sync-grid">
            ${cotacoes.map((c) => {
              const noQuote = isSemCotacaoApi(c);
              return `
              <div class="api-map-card">
                <strong>${escHtml(c.nomeExibicao)}</strong>
                <div class="api-map-row">
                  <span class="text-muted">${escHtml(c.codigoCommodity)}</span>
                  <span class="${noQuote ? 'text-muted' : 'text-slate-blue'}" style="font-weight:700">${noQuote ? 'Sem cotação API' : `R$ ${Math.round(c.precoPorToneladaBrl || 0).toLocaleString('pt-BR')}/t`}</span>
                </div>
              </div>
            `;
            }).join('')}
            ${semCotacaoCargas.map((c) => `
              <div class="api-map-card" style="border-style:dashed">
                <strong>${escHtml(c.descricaoCarga)}</strong>
                <div class="api-map-row">
                  <span class="text-muted">${escHtml(c.idCarga)} · Fora do catálogo</span>
                  <span class="text-muted" style="font-weight:700">Sem cotação API</span>
                </div>
              </div>
            `).join('')}
          </div>
        </section>
      </div>

      <!-- Coluna Direita: Formulário de Nova Fonte de API + Prévia JSON Escura -->
      <div>
        <div class="section-eyebrow" style="margin-bottom:10px">CADASTRAR NOVA FONTE DE API</div>
        <form id="form-new-api" class="card-surface panel-pad form-stack">
          <div class="form-field">
            <label class="form-label" for="api-nome">Nome do provedor / API</label>
            <input id="api-nome" class="form-input" type="text" required placeholder="Ex.: API Cotação AgroPortos BR" />
          </div>

          <div class="form-field">
            <label class="form-label" for="api-url">URL do endpoint (GET)</label>
            <input id="api-url" class="form-input mono" style="font-size:12px;color:var(--accent-dark)" type="url" required placeholder="https://api.agroportos.com.br/v2/precos?moeda=BRL" />
          </div>

          <div class="form-field">
            <label class="form-label" for="api-token">Autenticação / API Key (Header Bearer)</label>
            <input id="api-token" class="form-input mono" style="font-size:12px" type="text" placeholder="Opcional — ex.: pk_live_..." />
          </div>

          <div class="form-field">
            <span class="form-label">Unidade de preço retornada</span>
            <div style="display:flex;gap:10px;flex-wrap:wrap">
              <button type="button" class="btn btn-sm ${selectedUnit === 'REAIS_POR_TONELADA' ? 'btn-accent-soft' : 'btn-secondary'}" id="btn-unit-ton" style="height:36px">
                Reais por Tonelada (R$/t)${selectedUnit === 'REAIS_POR_TONELADA' ? ' · Ativo' : ''}
              </button>
              <button type="button" class="btn btn-sm ${selectedUnit === 'REAIS_POR_QUILO' ? 'btn-accent-soft' : 'btn-secondary'}" id="btn-unit-kg" style="height:36px">
                Reais por Quilo (R$/kg)${selectedUnit === 'REAIS_POR_QUILO' ? ' · Ativo' : ''}
              </button>
            </div>
          </div>

          <div class="form-row-2">
            <div class="form-field">
              <label class="form-label" for="api-intervalo">Intervalo de sincronização (min)</label>
              <input id="api-intervalo" class="form-input" type="number" min="1" max="1440" value="15" />
            </div>
            <div class="form-field">
              <label class="form-label" for="api-campo">Campo JSON do valor</label>
              <input id="api-campo" class="form-input mono" style="font-size:12px" type="text" value="data.preco_tonelada_brl" />
            </div>
          </div>

          <div class="sidebar-divider"></div>

          <div class="section-eyebrow">PRÉVIA DA RESPOSTA JSON (TESTE DE CONEXÃO)</div>
          <div class="json-preview-box">
            <div class="${lastTestPreview.online ? 'json-status-ok' : 'json-status-warn'}">${escHtml(lastTestPreview.statusLine)}</div>
            ${lastTestPreview.jsonLines.map((l) => `<div>${escHtml(l)}</div>`).join('')}
            <div class="json-comment">// Apenas cargas cadastradas no terminal são consultadas</div>
          </div>

          <div style="display:flex;gap:10px;margin-top:6px">
            <button type="submit" class="btn btn-primary btn-lg" style="flex:1" id="btn-save-api">Testar conexão &amp; Salvar nova API</button>
            <button type="button" class="btn btn-secondary btn-lg" id="btn-clear-api">Limpar campos</button>
          </div>
        </form>
      </div>
    </div>
  `;

  document.getElementById('btn-unit-ton')?.addEventListener('click', () => {
    selectedUnit = 'REAIS_POR_TONELADA';
    render(currentEstado, currentApis);
  });
  document.getElementById('btn-unit-kg')?.addEventListener('click', () => {
    selectedUnit = 'REAIS_POR_QUILO';
    render(currentEstado, currentApis);
  });

  document.getElementById('btn-clear-api')?.addEventListener('click', () => {
    document.getElementById('form-new-api')?.reset();
  });

  document.getElementById('form-new-api')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const btn = document.getElementById('btn-save-api');
    btn.disabled = true;
    try {
      const resp = await api.cadastrarApi({
        nome: document.getElementById('api-nome').value.trim(),
        urlEndpoint: document.getElementById('api-url').value.trim(),
        tokenBearer: document.getElementById('api-token').value.trim(),
        unidadePreco: selectedUnit,
        intervaloMinutos: Number(document.getElementById('api-intervalo').value) || 15,
        campoJsonValor: document.getElementById('api-campo').value.trim(),
      });
      showToast(resp.mensagem || 'Nova API cadastrada!', 'success');
      const [est, apisData] = await Promise.all([api.getEstado(), api.getApis()]);
      render(est, apisData);
    } catch (err) {
      showToast(err.message || 'Erro ao cadastrar API.', 'error');
      btn.disabled = false;
    }
  });

  root.querySelectorAll('[data-activate-api]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const id = btn.dataset.activateApi;
      try {
        const resp = await api.ativarApi(id);
        showToast(resp.mensagem || 'API ativada!', 'success');
        render(resp.estado || await api.getEstado(), resp.apis || await api.getApis());
      } catch (err) {
        showToast(err.message || 'Erro ao ativar API.', 'error');
      }
    });
  });

  root.querySelectorAll('[data-test-api]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const id = btn.dataset.testApi;
      btn.disabled = true;
      btn.textContent = 'Testando…';
      try {
        const resp = await api.testarApi(id);
        lastTestPreview = {
          online: Boolean(resp.online),
          statusLine: resp.mensagem || 'Teste concluído',
          jsonLines: [
            `{ "provedor": "${resp.api?.nome || id}", "latencia_ms": ${resp.api?.ultimaLatenciaMs || 0},`,
            `  "unidade": "${resp.api?.unidadeSimbolo || 'R$/t'}", "status": "${resp.online ? 'ONLINE' : 'FALLBACK_LOCAL'}" }`,
          ],
        };
        showToast(resp.mensagem || 'Teste concluído.', resp.online ? 'success' : 'warning');
        render(await api.getEstado(), resp.apis || await api.getApis());
      } catch (err) {
        showToast(err.message || 'Erro ao testar endpoint.', 'error');
        btn.disabled = false;
        btn.textContent = 'Testar endpoint';
      }
    });
  });

  root.querySelectorAll('[data-remove-api]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const id = btn.dataset.removeApi;
      if (!window.confirm(`Remover o provedor de API ${id}?`)) return;
      try {
        const resp = await api.removerApi(id);
        showToast(resp.mensagem || 'API removida.', 'success');
        render(await api.getEstado(), resp.apis || await api.getApis());
      } catch (err) {
        showToast(err.message || 'Erro ao remover API.', 'error');
      }
    });
  });
}

async function init() {
  const ctx = await requireAuth();
  if (!ctx) return;
  const apisData = await api.getApis();
  render(ctx.estado, apisData);
}

init();
