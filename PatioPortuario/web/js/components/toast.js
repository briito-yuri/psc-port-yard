/* ==================== NOTIFICAÇÕES TOAST (V10) ==================== */

import { escHtml } from '../core/formatters.js';

function ensureContainer() {
  let el = document.getElementById('toast-container');
  if (!el) {
    el = document.createElement('div');
    el.id = 'toast-container';
    el.className = 'toast-container';
    el.setAttribute('aria-live', 'polite');
    document.body.appendChild(el);
  }
  return el;
}

/**
 * Exibe notificação toast discreta.
 * @param {string} message
 * @param {'info'|'success'|'error'|'warning'} type
 * @param {number} durationMs
 * @param {{ label: string, href: string } | null} action
 */
export function showToast(message, type = 'info', durationMs = 4200, action = null) {
  const container = ensureContainer();
  const item = document.createElement('div');
  item.className = `toast ${type}`;

  const actionHtml = action && action.href && action.label
    ? `<a class="toast-action-link" href="${escHtml(action.href)}">${escHtml(action.label)}</a>`
    : '';

  item.innerHTML = `<span>${escHtml(message)}</span>${actionHtml}`;
  container.appendChild(item);

  window.setTimeout(() => {
    item.style.opacity = '0';
    item.style.transition = 'opacity 0.2s ease';
    window.setTimeout(() => item.remove(), 220);
  }, durationMs);
}
