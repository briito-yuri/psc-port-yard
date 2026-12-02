/* ==================== TELA 13: GESTÃO DE FUNCIONÁRIOS & TURNOS (+ FUNCIONÁRIO · V3) ==================== */

import { api } from '../core/api.js';
import { requireAuth } from '../core/guard.js';
import { escHtml } from '../core/formatters.js';
import { mountShell } from '../components/shell.js';
import { showToast } from '../components/toast.js';

let currentEstado = null;
let currentData = null;

function formatTurnoLabel(turno) {
  if (!turno) return '';
  if (turno.labelCompleto) return String(turno.labelCompleto);
  if (turno.descricaoCompleta) return String(turno.descricaoCompleta);
  const nome = String(turno.nome || '').trim();
  const patio = String(turno.patioTerminal || '').trim();
  const ini = String(turno.horarioInicio || '').trim();
  const fim = String(turno.horarioFim || '').trim();
  const horario = ini && fim ? ` · ${ini}–${fim}` : '';
  if (patio && nome) return `${patio} (${nome}${horario})`;
  return `${nome}${horario}` || patio;
}

function formatTurnoShort(turno) {
  const nome = String(turno?.nome || 'Turno').trim();
  const ini = String(turno?.horarioInicio || '').trim();
  const fim = String(turno?.horarioFim || '').trim();
  return ini && fim ? `${nome} · ${ini}–${fim}` : nome;
}

function suggestNextMatricula(funcionarios = []) {
  const maxNum = funcionarios.reduce((mx, f) => {
    const m = String(f.matricula || '').match(/(\d+)$/);
    return m ? Math.max(mx, Number(m[1])) : mx;
  }, 0);
  return `PSC-${String(maxNum + 1).padStart(3, '0')}`;
}

function perfilBadgeClass(perfil) {
  const p = String(perfil || 'OPERADOR').toUpperCase();
  if (p === 'ADMINISTRADOR') return 'pill-dark';
  if (p === 'SUPERVISOR') return 'pill-slate-blue';
  return 'pill-accent';
}

function renderTurnoItem(turno, totalTurnos) {
  const id = turno.idTurno || turno.id || '';
  const disableRemove = totalTurnos <= 1;
  return `<div style="display:flex;align-items:center;justify-content:space-between;gap:10px;padding:10px 12px;border:1px solid var(--border);border-radius:9px;background:var(--bg-subtle)">
    <div style="min-width:0">
      <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap">
        <strong style="font-size:12.5px;color:var(--text-primary)">${escHtml(turno.nome || 'Turno')}</strong>
        <span class="mono" style="font-size:10.5px;color:var(--text-secondary)">${escHtml(turno.horarioInicio || '--:--')}–${escHtml(turno.horarioFim || '--:--')}</span>
      </div>
      <div style="font-size:11px;color:var(--text-muted);margin-top:2px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis" title="${escHtml(turno.patioTerminal || '')}">
        ${escHtml(turno.patioTerminal || 'Terminal Portuário')}
      </div>
    </div>
    <button
      type="button"
      class="btn btn-danger-outline btn-sm"
      data-remove-turno="${escHtml(id)}"
      ${disableRemove ? 'disabled title="Mantenha ao menos 1 turno cadastrado"' : ''}
    >
      Remover
    </button>
  </div>`;
}

function renderFuncionarioItem(func, turnos, matriculaLogada) {
  const mat = String(func.matricula || '');
  const isLogged = Boolean(matriculaLogada) && mat.toUpperCase() === String(matriculaLogada).toUpperCase();
  const ativo = func.ativo !== false;
  const perfil = String(func.perfil || 'OPERADOR').toUpperCase();
  const turnoAtual = String(func.patioTurno || '');

  const turnoOptions = turnos.map((t) => {
    const label = formatTurnoLabel(t);
    const selected = label === turnoAtual || (turnoAtual && label.toLowerCase() === turnoAtual.toLowerCase());
    return `<option value="${escHtml(label)}" ${selected ? 'selected' : ''}>${escHtml(formatTurnoShort(t))} — ${escHtml(t.patioTerminal || 'Terminal')}</option>`;
  });

  const hasExactMatch = turnos.some((t) => formatTurnoLabel(t).toLowerCase() === turnoAtual.toLowerCase());
  if (turnoAtual && !hasExactMatch) {
    turnoOptions.unshift(`<option value="${escHtml(turnoAtual)}" selected>${escHtml(turnoAtual)}</option>`);
  }

  return `<article style="border:1px solid ${isLogged ? 'var(--text-ink)' : 'var(--border)'};border-radius:11px;padding:14px 16px;background:var(--bg-surface);display:flex;flex-direction:column;gap:12px">
    <div style="display:flex;align-items:flex-start;justify-content:space-between;gap:10px;flex-wrap:wrap">
      <div style="min-width:0">
        <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap">
          <span class="mono" style="font-size:11.5px;font-weight:700;color:var(--text-ink);background:var(--bg-muted);border:1px solid var(--border);padding:2px 7px;border-radius:5px">${escHtml(mat)}</span>
          <strong style="font-size:14px;color:var(--text-primary)">${escHtml(func.nome || 'Sem nome')}</strong>
          ${isLogged ? `<span class="pill pill-accent" style="height:22px;font-size:10px">Sessão atual</span>` : ''}
        </div>
        <div style="font-size:12px;color:var(--text-secondary);margin-top:4px;word-break:break-word">
          ${escHtml(func.email || '—')}
        </div>
      </div>

      <div style="display:flex;align-items:center;gap:6px;flex-wrap:wrap">
        <span class="pill ${perfilBadgeClass(perfil)}" style="height:24px;font-size:10px">${escHtml(perfil)}</span>
        <span class="pill ${ativo ? 'pill-sage' : ''}" style="height:24px;font-size:10px">
          <span class="dot dot-sm ${ativo ? 'dot-sage' : ''}" style="${ativo ? '' : 'background:#A1A1AA'}"></span>
          <span>${ativo ? 'Ativo' : 'Inativo'}</span>
        </span>
      </div>
    </div>

    <div style="display:flex;align-items:center;gap:10px;flex-wrap:wrap;padding-top:10px;border-top:1px solid var(--border-subtle)">
      <div style="flex:1;min-width:210px">
        <label class="form-hint" for="turno-${escHtml(mat)}" style="display:block;margin-bottom:4px;font-weight:600;color:var(--text-secondary)">Turno atribuído (salva automaticamente em Usuarios.xlsx)</label>
        <select
          id="turno-${escHtml(mat)}"
          class="form-select"
          style="height:34px;font-size:12px;padding:0 10px"
          data-change-turno="${escHtml(mat)}"
          aria-label="Alterar turno de ${escHtml(func.nome || mat)}"
        >
          ${turnoOptions.join('')}
        </select>
      </div>

      <div style="display:flex;align-items:flex-end;gap:8px;flex-wrap:wrap;padding-top:16px">
        <button
          type="button"
          class="btn ${ativo ? 'btn-secondary' : 'btn-sage'} btn-sm"
          style="height:34px"
          data-toggle-ativo="${escHtml(mat)}"
          data-next-ativo="${ativo ? '0' : '1'}"
          ${isLogged && ativo ? 'disabled title="Não é possível desativar o operador logado"' : ''}
        >
          ${ativo ? 'Desativar' : 'Ativar'}
        </button>

        <button
          type="button"
          class="btn btn-danger-outline btn-sm"
          style="height:34px"
          data-remove-func="${escHtml(mat)}"
          ${isLogged ? 'disabled title="Operador atualmente logado não pode ser removido"' : ''}
        >
          ${isLogged ? 'Logado' : 'Remover'}
        </button>
      </div>
    </div>
  </article>`;
}

function render(estado, data) {
  currentEstado = estado;
  currentData = data;
  mountShell({ activePage: 'funcionarios', estado });

  const root = document.getElementById('page-root');
  const funcionarios = data?.funcionarios || [];
  const turnos = data?.turnos || [];
  const resumo = data?.resumo || {};
  const matriculaLogada = data?.matriculaLogada || estado?.sessao?.operador?.matricula || '';

  const totalFuncionarios = Number(resumo.total ?? funcionarios.length);
  const totalAtivos = Number(resumo.ativos ?? funcionarios.filter((f) => f.ativo !== false).length);
  const totalTurnos = Number(resumo.totalTurnos ?? turnos.length);
  const suggestedMat = suggestNextMatricula(funcionarios);

  root.innerHTML = `
    <div class="page-header">
      <div>
        <h1 class="page-title">Funcionários &amp; Turnos</h1>
        <p class="page-subtitle">Gestão corporativa de operadores, perfis de acesso e escalas de turno sincronizados em Usuarios.xlsx</p>
      </div>
      <span class="pill pill-accent">Usuarios.xlsx · AES-256</span>
    </div>

    <section class="patio-summary-strip" aria-label="Resumo da equipe e turnos">
      <div class="patio-summary-cell">
        <span class="patio-summary-label">TOTAL FUNCIONÁRIOS</span>
        <strong class="patio-summary-value">${totalFuncionarios} ${totalFuncionarios === 1 ? 'cadastrado' : 'cadastrados'}</strong>
      </div>
      <div class="patio-summary-cell">
        <span class="patio-summary-label">ATIVOS</span>
        <strong class="patio-summary-value text-sage">${totalAtivos} ${totalAtivos === 1 ? 'ativo' : 'ativos'}</strong>
      </div>
      <div class="patio-summary-cell">
        <span class="patio-summary-label">TURNOS CADASTRADOS</span>
        <strong class="patio-summary-value">${totalTurnos} ${totalTurnos === 1 ? 'turno' : 'turnos'}</strong>
      </div>
      <div class="patio-summary-cell">
        <span class="patio-summary-label">BASE PROTEGIDA</span>
        <strong class="patio-summary-value is-slate-blue" style="font-size:14.5px">Usuarios.xlsx · AES-256</strong>
      </div>
    </section>

    <div class="split-2col">
      <!-- Coluna Esquerda: 1) Cadastrar Funcionário + 2) Cadastrar / Gerenciar Turnos -->
      <div class="form-stack" style="gap:18px">
        <form id="form-new-func" class="card-surface panel-pad form-stack">
          <div>
            <div class="section-eyebrow">NOVO ACESSO CORPORATIVO</div>
            <h2 style="margin:4px 0 0;font-size:17px;font-weight:700">Cadastrar Funcionário</h2>
          </div>

          <div class="form-row-2">
            <div class="form-field">
              <label class="form-label" for="func-matricula">Matrícula</label>
              <input id="func-matricula" class="form-input mono" type="text" required value="${escHtml(suggestedMat)}" placeholder="PSC-003" />
            </div>
            <div class="form-field">
              <label class="form-label" for="func-perfil">Perfil</label>
              <select id="func-perfil" class="form-select">
                <option value="OPERADOR">OPERADOR</option>
                <option value="SUPERVISOR">SUPERVISOR</option>
                <option value="ADMINISTRADOR">ADMINISTRADOR</option>
              </select>
            </div>
          </div>

          <div class="form-field">
            <label class="form-label" for="func-nome">Nome Completo</label>
            <input id="func-nome" class="form-input" type="text" required placeholder="Ex.: Carlos Henrique Souza" />
          </div>

          <div class="form-field">
            <label class="form-label" for="func-email">E-mail Corporativo</label>
            <input id="func-email" class="form-input" type="email" required placeholder="carlos.estiva@pscporto.com.br" />
          </div>

          <div class="form-field">
            <label class="form-label" for="func-senha">Senha Inicial</label>
            <div class="input-with-action">
              <input id="func-senha" class="form-input" type="password" required minlength="4" placeholder="Mínimo 4 caracteres" />
              <button type="button" class="input-action-btn" id="btn-toggle-func-pass">Mostrar</button>
            </div>
          </div>

          <div class="form-field">
            <label class="form-label" for="func-turno">Turno Atribuído</label>
            <select id="func-turno" class="form-select" required>
              ${turnos.length
                ? turnos.map((t) => `<option value="${escHtml(formatTurnoLabel(t))}">${escHtml(formatTurnoShort(t))} — ${escHtml(t.patioTerminal || 'Terminal')}</option>`).join('')
                : `<option value="Pátio Principal — Terminal de Exportação (Turno A · 06:00–14:00)">Turno A · 06:00–14:00</option>`
              }
            </select>
            <span class="form-hint">Preenchido dinamicamente a partir dos turnos oficiais em Usuarios.xlsx.</span>
          </div>

          <button type="submit" class="btn btn-primary btn-lg btn-block" id="btn-save-func">
            + Cadastrar Funcionário
          </button>
        </form>

        <section class="card-surface panel-pad form-stack">
          <div style="display:flex;align-items:center;justify-content:space-between;gap:8px;flex-wrap:wrap">
            <div>
              <div class="section-eyebrow">ESCALAS &amp; PÁTIOS</div>
              <h2 style="margin:4px 0 0;font-size:17px;font-weight:700">Cadastrar / Gerenciar Turnos</h2>
            </div>
            <span class="pill">${turnos.length} ${turnos.length === 1 ? 'turno' : 'turnos'}</span>
          </div>

          <div class="form-stack" style="gap:8px">
            ${turnos.length
              ? turnos.map((t) => renderTurnoItem(t, turnos.length)).join('')
              : `<div class="inline-alert">Nenhum turno cadastrado ainda.</div>`
            }
          </div>

          <div class="sidebar-divider"></div>

          <form id="form-new-turno" class="form-stack" style="gap:10px">
            <div class="section-eyebrow">ADICIONAR NOVO TURNO</div>
            <div class="form-field">
              <label class="form-label" for="turno-nome">Nome do Turno</label>
              <input id="turno-nome" class="form-input" type="text" required placeholder="Ex.: Turno D" />
            </div>
            <div class="form-field">
              <label class="form-label" for="turno-patio">Pátio / Terminal</label>
              <input id="turno-patio" class="form-input" type="text" required placeholder="Ex.: Pátio Principal — Terminal de Exportação" />
            </div>
            <div class="form-row-2">
              <div class="form-field">
                <label class="form-label" for="turno-inicio">Início</label>
                <input id="turno-inicio" class="form-input mono" type="time" required value="06:00" />
              </div>
              <div class="form-field">
                <label class="form-label" for="turno-fim">Fim</label>
                <input id="turno-fim" class="form-input mono" type="time" required value="14:00" />
              </div>
            </div>
            <button type="submit" class="btn btn-graphite btn-block" style="height:40px" id="btn-save-turno">
              + Novo Turno
            </button>
          </form>
        </section>
      </div>

      <!-- Coluna Direita: Funcionários Cadastrados (Usuarios.xlsx) -->
      <section class="card-surface panel-pad form-stack">
        <div style="display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap">
          <div>
            <div class="section-eyebrow">EQUIPE AUTORIZADA</div>
            <h2 style="margin:4px 0 0;font-size:17px;font-weight:700">Funcionários Cadastrados (<span class="mono" style="font-size:15px">Usuarios.xlsx</span>)</h2>
          </div>
          <span class="pill pill-sage">${totalAtivos}/${totalFuncionarios} ativos</span>
        </div>

        <div class="form-stack" style="gap:12px">
          ${funcionarios.length
            ? funcionarios.map((f) => renderFuncionarioItem(f, turnos, matriculaLogada)).join('')
            : `<div class="empty-state">
                <strong>Nenhum funcionário encontrado</strong>
                <span>Utilize o formulário ao lado para cadastrar o primeiro operador.</span>
              </div>`
          }
        </div>
      </section>
    </div>
  `;

  bindEvents();
}

async function reloadAll() {
  const [estado, data] = await Promise.all([
    api.getEstado(),
    api.getFuncionarios(),
  ]);
  render(estado, data);
}

function bindEvents() {
  const btnTogglePass = document.getElementById('btn-toggle-func-pass');
  const inputPass = document.getElementById('func-senha');
  btnTogglePass?.addEventListener('click', () => {
    if (!inputPass) return;
    const isPass = inputPass.type === 'password';
    inputPass.type = isPass ? 'text' : 'password';
    btnTogglePass.textContent = isPass ? 'Ocultar' : 'Mostrar';
  });

  document.getElementById('form-new-func')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const btn = document.getElementById('btn-save-func');
    if (btn) btn.disabled = true;
    try {
      const resp = await api.cadastrarFuncionario({
        matricula: document.getElementById('func-matricula').value.trim().toUpperCase(),
        nome: document.getElementById('func-nome').value.trim(),
        email: document.getElementById('func-email').value.trim(),
        senha: document.getElementById('func-senha').value,
        perfil: document.getElementById('func-perfil').value,
        patioTurno: document.getElementById('func-turno').value,
      });
      showToast(resp.mensagem || 'Funcionário cadastrado em Usuarios.xlsx!', 'success');
      await reloadAll();
    } catch (err) {
      showToast(err.message || 'Erro ao cadastrar funcionário.', 'error');
      if (btn) btn.disabled = false;
    }
  });

  document.getElementById('form-new-turno')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const btn = document.getElementById('btn-save-turno');
    if (btn) btn.disabled = true;
    try {
      const resp = await api.cadastrarTurno({
        nome: document.getElementById('turno-nome').value.trim(),
        patioTerminal: document.getElementById('turno-patio').value.trim(),
        horarioInicio: document.getElementById('turno-inicio').value,
        horarioFim: document.getElementById('turno-fim').value,
      });
      showToast(resp.mensagem || 'Turno cadastrado com sucesso!', 'success');
      await reloadAll();
    } catch (err) {
      showToast(err.message || 'Erro ao cadastrar turno.', 'error');
      if (btn) btn.disabled = false;
    }
  });

  document.querySelectorAll('[data-remove-turno]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const idTurno = btn.dataset.removeTurno;
      if (!idTurno) return;
      if (!window.confirm('Remover este turno da lista de escalas em Usuarios.xlsx?')) return;
      btn.disabled = true;
      try {
        const resp = await api.removerTurno(idTurno);
        showToast(resp.mensagem || 'Turno removido.', 'success');
        await reloadAll();
      } catch (err) {
        showToast(err.message || 'Erro ao remover turno.', 'error');
        btn.disabled = false;
      }
    });
  });

  document.querySelectorAll('[data-change-turno]').forEach((sel) => {
    sel.addEventListener('change', async () => {
      const matricula = sel.dataset.changeTurno;
      const patioTurno = sel.value;
      sel.disabled = true;
      try {
        const resp = await api.atualizarFuncionario(matricula, { patioTurno });
        showToast(resp.mensagem || `Turno de ${matricula} atualizado em Usuarios.xlsx!`, 'success');
        await reloadAll();
      } catch (err) {
        showToast(err.message || 'Erro ao atualizar turno do funcionário.', 'error');
        render(currentEstado, currentData);
      }
    });
  });

  document.querySelectorAll('[data-toggle-ativo]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const matricula = btn.dataset.toggleAtivo;
      const ativo = btn.dataset.nextAtivo === '1';
      btn.disabled = true;
      try {
        const resp = await api.atualizarFuncionario(matricula, { ativo });
        showToast(resp.mensagem || `Status de ${matricula} atualizado.`, 'success');
        await reloadAll();
      } catch (err) {
        showToast(err.message || 'Erro ao alterar status do funcionário.', 'error');
        btn.disabled = false;
      }
    });
  });

  document.querySelectorAll('[data-remove-func]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const matricula = btn.dataset.removeFunc;
      if (!window.confirm(`Remover permanentemente o funcionário ${matricula} de Usuarios.xlsx?`)) return;
      btn.disabled = true;
      try {
        const resp = await api.removerFuncionario(matricula);
        showToast(resp.mensagem || `Funcionário ${matricula} removido.`, 'success');
        await reloadAll();
      } catch (err) {
        showToast(err.message || 'Erro ao remover funcionário.', 'error');
        btn.disabled = false;
      }
    });
  });
}

async function init() {
  const ctx = await requireAuth();
  if (!ctx) return;
  try {
    const data = await api.getFuncionarios();
    render(ctx.estado, data);
  } catch (err) {
    showToast(err.message || 'Erro ao carregar funcionários.', 'error');
    render(ctx.estado, { funcionarios: [], turnos: [], resumo: {} });
  }
}

init();
