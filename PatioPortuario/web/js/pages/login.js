/* ==================== TELA 00: LOGIN CORPORATIVO (SOMENTE MATRÍCULA/E-MAIL + SENHA) ==================== */

import { api, isDemoMode } from '../core/api.js';
import { redirectIfAuthenticated } from '../core/guard.js';
import { renderBerthedShipSvg } from '../components/ship-svg.js';
import { showToast } from '../components/toast.js';

const PREVIEW_SHIP = {
  idNavio: 'NAV-1',
  nome: 'Navio Azul',
  berco: 'Berço 01',
  capacidadeTransporte: 1000,
  limiteSeguro: 900,
  pesoAtual: 800,
  corCascoHex: '#1E3A5F',
  corChamineHex: '#1E3A5F',
  idVerticalPopa: true,
  cargas: [
    {
      idCarga: 'CX-1002',
      descricaoCarga: 'Minério de ferro',
      pesoCarga: 800,
      perigosa: true,
      corHex: '#1E293B',
    },
  ],
};

function renderPreview() {
  const slot = document.getElementById('login-ship-preview');
  if (slot) {
    slot.innerHTML = renderBerthedShipSvg(PREVIEW_SHIP, { compact: true });
  }
}

function renderDemoNoticeIfNeeded() {
  if (!isDemoMode()) return;
  const slot = document.getElementById('login-demo-banner');
  if (slot) {
    slot.innerHTML = `<div class="demo-banner" role="status">
      <span><strong>Modo Demonstração Local:</strong> servidor Java não detectado em <code>localhost:8080</code>. Login padrão habilitado em memória.</span>
      <button type="button" class="btn-link-inline" id="btn-retry-login">Reconectar</button>
    </div>`;
    document.getElementById('btn-retry-login')?.addEventListener('click', () => window.location.reload());
  }
}

async function init() {
  renderPreview();

  const alreadyLogged = await redirectIfAuthenticated();
  if (alreadyLogged) return;

  renderDemoNoticeIfNeeded();

  const form = document.getElementById('form-login');
  const inputUser = document.getElementById('login-usuario');
  const inputPass = document.getElementById('login-senha');
  const errBox = document.getElementById('login-error');
  const btnSubmit = document.getElementById('btn-submit-login');
  const btnTogglePass = document.getElementById('btn-toggle-pass');
  const btnForgot = document.getElementById('btn-forgot-hint');

  btnTogglePass?.addEventListener('click', () => {
    const isPass = inputPass.type === 'password';
    inputPass.type = isPass ? 'text' : 'password';
    btnTogglePass.textContent = isPass ? 'Ocultar' : 'Mostrar';
  });

  btnForgot?.addEventListener('click', () => {
    showToast('Solicite redefinição ao supervisor de turno ou utilize a credencial corporativa em Usuarios.xlsx.', 'info');
  });

  form?.addEventListener('submit', async (e) => {
    e.preventDefault();
    errBox.classList.add('hidden');
    btnSubmit.disabled = true;
    btnSubmit.textContent = 'Autenticando…';

    try {
      // Não envia patioTurno: o back-end preserva o turno oficial cadastrado em Usuarios.xlsx
      await api.login({
        login: inputUser.value.trim(),
        senha: inputPass.value,
      });
      window.location.replace('./principal.html');
    } catch (err) {
      errBox.textContent = err.message || 'Falha na autenticação.';
      errBox.classList.remove('hidden');
      btnSubmit.disabled = false;
      btnSubmit.textContent = 'Entrar no Sistema';
    }
  });
}

init();
