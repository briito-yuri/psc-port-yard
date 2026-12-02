/* ==================== PROTEÇÃO DE ROTA (GUARD) ==================== */

import { api } from './api.js';

export async function requireAuth() {
  const sessao = await api.getSession();
  if (!sessao || !sessao.autenticado) {
    window.location.replace('./login.html');
    return null;
  }
  const estado = await api.getEstado();
  return { sessao, estado };
}

export async function redirectIfAuthenticated() {
  const sessao = await api.getSession();
  if (sessao && sessao.autenticado) {
    window.location.replace('./principal.html');
    return true;
  }
  return false;
}
