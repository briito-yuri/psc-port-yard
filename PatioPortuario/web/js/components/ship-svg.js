/* ==================== COMPONENTES SVG MARÍTIMOS V3 (ESCALA FIXA 20 t + ANIMAÇÕES VIVAS) ==================== */

import { escHtml, fmtNum, getHullBorder } from '../core/formatters.js';

/** Unidade física fixa por contêiner no convés (20 toneladas / módulo). */
export const CONTAINER_UNIT_TONS = 20;

/** Calcula o número físico fixo de contêineres (C-1..C-N) para o peso de uma carga. */
export function countCargoContainers(pesoCarga) {
  return Math.max(1, Math.round(Number(pesoCarga || 0) / CONTAINER_UNIT_TONS));
}

/**
 * Losango IMO vermelho com borda branca e exclamação branca (exato do Figcraft V9).
 */
export function renderHazardDiamondSvg(size = 14) {
  const s = Number(size) || 14;
  return `<svg width="${s}" height="${s}" viewBox="0 0 16 16" fill="none" aria-label="Carga Perigosa IMO" style="display:inline-block;vertical-align:middle;flex-shrink:0">
    <polygon points="8,0.9 15.1,8 8,15.1 0.9,8" fill="#DC2626" stroke="#FFFFFF" stroke-width="1.2"/>
    <rect x="7.2" y="4.2" width="1.6" height="4.8" rx="0.8" fill="#FFFFFF"/>
    <circle cx="8" cy="11.1" r="1.05" fill="#FFFFFF"/>
  </svg>`;
}

/**
 * Contêiner Corrugado Industrial isolado (Pátio, Doca de Espera, Cadastro/Personalização, Transbordo).
 */
export function renderContainerSvg(carga, opts = {}) {
  const width = opts.width || 172;
  const height = opts.height || 96;
  const color = carga?.corHex || '#0F766E';
  const id = carga?.idCarga || 'CX-0000';
  const subtitle = opts.subtitle !== undefined ? opts.subtitle : `${fmtNum(carga?.pesoCarga || 0)} t`;
  const perigosa = Boolean(carga?.perigosa);

  const ribs = [];
  for (let rx = 7; rx < width - 5; rx += 6) {
    ribs.push(`<rect x="${rx}" y="2" width="1.5" height="${height - 4}" fill="#FFFFFF" fill-opacity="0.14"/>`);
  }

  const hazEdge = perigosa
    ? `<rect x="0" y="0" width="4" height="${height}" fill="#DC2626"/>`
    : '';

  const dSize = Math.min(20, Math.max(14, Math.round(height * 0.22)));
  const dCx = width - dSize * 0.72 - 5;
  const dCy = height / 2;
  const dR = dSize / 2;
  const hazDiamond = perigosa
    ? `<g>
        <polygon points="${dCx},${dCy - dR} ${dCx + dR},${dCy} ${dCx},${dCy + dR} ${dCx - dR},${dCy}" fill="#DC2626" stroke="#FFFFFF" stroke-width="1.15"/>
        <rect x="${dCx - 0.8}" y="${dCy - dR * 0.45}" width="1.6" height="${dR * 0.56}" rx="0.8" fill="#FFFFFF"/>
        <circle cx="${dCx}" cy="${dCy + dR * 0.34}" r="1.0" fill="#FFFFFF"/>
      </g>`
    : '';

  const labelFont = height >= 110 ? 15 : height >= 80 ? 11 : 9.5;
  const subFont = height >= 110 ? 12 : height >= 80 ? 9.5 : 8.5;

  return `<svg viewBox="0 0 ${width} ${height}" width="${width}" height="${height}" style="display:block;max-width:100%;height:auto" role="img" aria-label="Contêiner ${escHtml(id)}">
    <rect x="0" y="0" width="${width}" height="${height}" rx="2.5" fill="${escHtml(color)}"/>
    <rect x="0" y="0" width="${width}" height="2.2" fill="#000000" fill-opacity="0.18"/>
    <rect x="0" y="${height - 2.2}" width="${width}" height="2.2" fill="#000000" fill-opacity="0.22"/>
    ${ribs.join('')}
    <rect x="0" y="0" width="3.5" height="3.5" fill="#000000" fill-opacity="0.25"/>
    <rect x="${width - 3.5}" y="0" width="3.5" height="3.5" fill="#000000" fill-opacity="0.25"/>
    <rect x="0" y="${height - 3.5}" width="3.5" height="3.5" fill="#000000" fill-opacity="0.25"/>
    <rect x="${width - 3.5}" y="${height - 3.5}" width="3.5" height="3.5" fill="#000000" fill-opacity="0.25"/>
    ${hazEdge}
    ${hazDiamond}
    <text x="${perigosa ? 11 : 9}" y="${labelFont + 7}" fill="#FFFFFF" font-family="IBM Plex Sans, sans-serif" font-weight="700" font-size="${labelFont}">${escHtml(id)}</text>
    ${subtitle ? `<text x="${perigosa ? 11 : 9}" y="${labelFont + subFont + 11}" fill="#E2E8F0" font-family="IBM Plex Sans, sans-serif" font-size="${subFont}">${escHtml(subtitle)}</text>` : ''}
  </svg>`;
}

/**
 * Distribui proporcionalmente `budget` slots visíveis entre itens garantindo ao menos 1 slot por item
 * quando houver espaço, preservando o número físico real de contêineres para rotulagem C-1..C-N.
 */
function allocateVisibleSlots(items, budget) {
  if (!items.length || budget <= 0) return items.map(() => 0);
  const totalPhysical = items.reduce((s, it) => s + it.physicalSlots, 0);
  if (totalPhysical <= budget) {
    return items.map((it) => it.physicalSlots);
  }

  const counts = items.map((it) => Math.max(1, Math.round((it.physicalSlots / totalPhysical) * budget)));
  let sum = counts.reduce((a, b) => a + b, 0);

  while (sum > budget) {
    let maxIdx = -1;
    let maxVal = 1;
    for (let i = 0; i < counts.length; i++) {
      if (counts[i] > maxVal) {
        maxVal = counts[i];
        maxIdx = i;
      }
    }
    if (maxIdx < 0) {
      // Mais itens do que slots visíveis disponíveis: reduz os últimos a 0
      for (let i = counts.length - 1; i >= 0 && sum > budget; i--) {
        if (counts[i] > 0) {
          counts[i] -= 1;
          sum -= 1;
        }
      }
      break;
    }
    counts[maxIdx] -= 1;
    sum -= 1;
  }

  while (sum < budget) {
    let bestIdx = 0;
    let bestGap = -Infinity;
    for (let i = 0; i < items.length; i++) {
      const gap = items[i].physicalSlots - counts[i];
      if (gap > bestGap) {
        bestGap = gap;
        bestIdx = i;
      }
    }
    if (bestGap <= 0) break;
    counts[bestIdx] += 1;
    sum += 1;
  }

  return counts;
}

/**
 * Gera rótulo compacto de unidade física (C-1, C-2, ..., ou C-k..N quando comprimido).
 */
function formatUnitLabel(slotIdx, visibleCount, physicalCount) {
  if (visibleCount >= physicalCount) {
    return `C-${slotIdx + 1}`;
  }
  if (visibleCount === 1) {
    return `C-1..${physicalCount}`;
  }
  if (slotIdx === visibleCount - 1) {
    return `C-${slotIdx + 1}..${physicalCount}`;
  }
  return `C-${slotIdx + 1}`;
}

/**
 * Monta os 36 slots úteis visíveis (9 colunas × 4 linhas = 90% útil) usando escala física fixa
 * de 20 t por contêiner (`CONTAINER_UNIT_TONS`), com suporte a multi-preview (`previewCargas`).
 */
function buildDeckPlan(navio, previewList = []) {
  const cap = Math.max(1, Number(navio?.capacidadeTransporte) || 1000);
  const limite = Number(navio?.limiteSeguro) || cap * 0.9;
  const pesoAtual = Number(navio?.pesoAtual) || 0;
  const cargas = navio?.cargas || [];
  const totalVisibleSlots = 36; // 9 colunas × 4 linhas (90% útil)
  const capacidadeSlotsUteis = Math.max(totalVisibleSlots, Math.floor(limite / CONTAINER_UNIT_TONS));

  const embarkedItems = cargas.map((c) => ({
    carga: c,
    physicalSlots: countCargoContainers(c.pesoCarga),
  }));
  const totalPhysicalUsed = embarkedItems.reduce((s, it) => s + it.physicalSlots, 0);

  const previewItems = previewList.filter(Boolean).map((c) => ({
    carga: c,
    physicalSlots: countCargoContainers(c.pesoCarga),
  }));
  const pesoPreviewTotal = previewItems.reduce((s, it) => s + (Number(it.carga.pesoCarga) || 0), 0);
  const fits = pesoAtual + pesoPreviewTotal <= limite + 0.001;

  let cargoBudget = totalPhysicalUsed;
  if (totalPhysicalUsed > totalVisibleSlots) {
    const usedRatio = Math.min(1, pesoAtual / Math.max(1, limite));
    let target = Math.min(totalVisibleSlots, Math.max(Math.min(embarkedItems.length, totalVisibleSlots), Math.round(usedRatio * totalVisibleSlots)));
    if (previewItems.length && fits) {
      const desiredPreview = Math.min(12, Math.max(previewItems.length, Math.round((pesoPreviewTotal / Math.max(1, limite)) * totalVisibleSlots)));
      const maxCargoBudget = Math.max(Math.min(embarkedItems.length, totalVisibleSlots - 1), totalVisibleSlots - desiredPreview);
      target = Math.min(target, maxCargoBudget);
    }
    cargoBudget = target;
  } else if (totalPhysicalUsed === totalVisibleSlots && previewItems.length && fits) {
    cargoBudget = Math.max(Math.min(embarkedItems.length, totalVisibleSlots - 1), totalVisibleSlots - Math.min(previewItems.length, 4));
  }

  const embarkedVisible = allocateVisibleSlots(embarkedItems, cargoBudget);
  const slots = [];

  for (let idx = 0; idx < embarkedItems.length; idx++) {
    const item = embarkedItems[idx];
    const visCount = embarkedVisible[idx];
    for (let i = 0; i < visCount && slots.length < totalVisibleSlots; i++) {
      slots.push({
        type: 'cargo',
        carga: item.carga,
        isFirst: i === 0,
        unitLabel: formatUnitLabel(i, visCount, item.physicalSlots),
        physicalTotal: item.physicalSlots,
      });
    }
  }

  const displayedCargoSlots = slots.length;
  const availForPreview = totalVisibleSlots - displayedCargoSlots;

  if (previewItems.length && availForPreview > 0) {
    const previewVisible = allocateVisibleSlots(previewItems, availForPreview);
    for (let idx = 0; idx < previewItems.length; idx++) {
      const item = previewItems[idx];
      const visCount = previewVisible[idx];
      for (let i = 0; i < visCount && slots.length < totalVisibleSlots; i++) {
        slots.push({
          type: fits ? 'preview-ok' : 'preview-bad',
          carga: item.carga,
          isFirst: i === 0,
          unitLabel: formatUnitLabel(i, visCount, item.physicalSlots),
          physicalTotal: item.physicalSlots,
        });
      }
    }
  }

  while (slots.length < totalVisibleSlots) {
    slots.push({ type: 'empty' });
  }

  const totalFreePhysical = Math.max(0, capacidadeSlotsUteis - totalPhysicalUsed);
  const visibleEmptyOnDeck = Math.max(0, totalVisibleSlots - displayedCargoSlots);
  const extraHoldSlots = Math.max(0, totalFreePhysical - visibleEmptyOnDeck);

  return {
    slots,
    capacidadeSlotsUteis,
    totalPhysicalUsed,
    extraHoldSlots,
    fits,
  };
}

/**
 * Constrói o markup SVG dos 40 slots do convés (36 úteis + 4 reserva 90%) e o texto de escala,
 * compartilhado entre a renderização completa e atualizações in-place sem reset da animação do casco.
 */
function buildDeckSlotsMarkup(navio, opts = {}) {
  const compact = Boolean(opts.compact);
  const previewList = Array.isArray(opts.previewList) ? opts.previewList : [];
  const clickableDeck = Boolean(opts.clickableDeck);
  const idNavio = navio?.idNavio || 'NAV-1';

  const shipH = compact ? 196 : 274;
  const deckX = 180;
  const deckY = 12;
  const deckW = 720;
  const deckH = shipH - 24;
  const padX = 7;
  const padY = 6;
  const cols = 10;
  const rows = 4;
  const gap = 4;
  const slotW = (deckW - padX * 2 - gap * (cols - 1)) / cols;
  const slotH = (deckH - padY * 2 - gap * (rows - 1)) / rows;

  const deckPlan = buildDeckPlan(navio, previewList);
  const deckSlots = deckPlan.slots;
  const slotEls = [];

  const line1Size = compact ? 8.1 : 9.1;
  const line2Size = compact ? 7.3 : 8.2;
  const line1OffsetY = compact ? 13.5 : 18.5;
  const line2OffsetY = compact ? 25.0 : 32.5;
  const hazRadius = compact ? 4.3 : 5.2;

  for (let col = 0; col < cols; col++) {
    for (let row = 0; row < rows; row++) {
      const sx = deckX + padX + col * (slotW + gap);
      const sy = deckY + padY + row * (slotH + gap);

      if (col === 9) {
        // Coluna de Reserva 10% (acima do limite 90%)
        slotEls.push(`<rect x="${sx.toFixed(1)}" y="${sy.toFixed(1)}" width="${slotW.toFixed(1)}" height="${slotH.toFixed(1)}" rx="2" fill="#FEF2F2" stroke="#F9C6C6" stroke-width="1"/>`);
        continue;
      }

      const idx = col * rows + row;
      const item = deckSlots[idx];

      if (!item || item.type === 'empty') {
        slotEls.push(`<rect x="${sx.toFixed(1)}" y="${sy.toFixed(1)}" width="${slotW.toFixed(1)}" height="${slotH.toFixed(1)}" rx="2" fill="#FFFFFF" stroke="#D5D5CE" stroke-width="1"/>`);
      } else if (item.type === 'preview-ok' || item.type === 'preview-bad') {
        const isOk = item.type === 'preview-ok';
        const c = item.carga;
        const fillBg = isOk ? '#EEF4F1' : '#F8EEEE';
        const strokeCol = isOk ? '#3F6B5C' : '#B84A4A';
        const textMain = isOk ? '#2F5347' : '#8E3636';
        const prefix = isOk ? '+' : '!';
        slotEls.push(`<g class="deck-slot-preview">
          <title>Prévia ${escHtml(c.idCarga)} · ${escHtml(item.unitLabel)} (${fmtNum(c.pesoCarga)} t · ${isOk ? 'APROVADO 90%' : 'EXCEDE 90%'})</title>
          <rect x="${sx.toFixed(1)}" y="${sy.toFixed(1)}" width="${slotW.toFixed(1)}" height="${slotH.toFixed(1)}" rx="2" fill="${fillBg}" stroke="${strokeCol}" stroke-width="1.3" stroke-dasharray="3 2"/>
          <text x="${(sx + 5).toFixed(1)}" y="${(sy + line1OffsetY).toFixed(1)}" fill="${textMain}" font-family="IBM Plex Sans, sans-serif" font-weight="700" font-size="${(line1Size - 0.6).toFixed(1)}">${prefix} ${escHtml(c.idCarga)}</text>
          <text x="${(sx + 5).toFixed(1)}" y="${(sy + line2OffsetY).toFixed(1)}" fill="${textMain}" fill-opacity="0.88" font-family="IBM Plex Sans, sans-serif" font-weight="500" font-size="${line2Size.toFixed(1)}">${escHtml(item.unitLabel)}</text>
        </g>`);
      } else {
        const c = item.carga;
        const ribs = [];
        for (let r = 6; r < slotW - 4; r += 6) {
          ribs.push(`<rect x="${(sx + r).toFixed(1)}" y="${(sy + 1.5).toFixed(1)}" width="1.3" height="${(slotH - 3).toFixed(1)}" fill="#FFFFFF" fill-opacity="0.14"/>`);
        }

        // Losango IMO compacto no canto inferior direito — ZERO colisão com as 2 linhas de texto!
        const dCx = sx + slotW - hazRadius - 3.5;
        const dCy = sy + slotH - hazRadius - 3.5;
        const hazMark = c.perigosa
          ? `<rect x="${sx.toFixed(1)}" y="${sy.toFixed(1)}" width="3" height="${slotH.toFixed(1)}" fill="#DC2626"/>
             <polygon points="${dCx.toFixed(1)},${(dCy - hazRadius).toFixed(1)} ${(dCx + hazRadius).toFixed(1)},${dCy.toFixed(1)} ${dCx.toFixed(1)},${(dCy + hazRadius).toFixed(1)} ${(dCx - hazRadius).toFixed(1)},${dCy.toFixed(1)}" fill="#DC2626" stroke="#FFFFFF" stroke-width="0.9"/>
             <rect x="${(dCx - 0.55).toFixed(1)}" y="${(dCy - hazRadius * 0.46).toFixed(1)}" width="1.1" height="${(hazRadius * 0.54).toFixed(1)}" rx="0.55" fill="#FFFFFF"/>
             <circle cx="${dCx.toFixed(1)}" cy="${(dCy + hazRadius * 0.34).toFixed(1)}" r="0.75" fill="#FFFFFF"/>`
          : '';

        const tx = sx + (c.perigosa ? 6.2 : 4.8);
        const clickAttrs = clickableDeck
          ? `class="deck-container-clickable" data-unload-carga="${escHtml(c.idCarga)}" data-unload-navio="${escHtml(idNavio)}"`
          : '';
        slotEls.push(`<g ${clickAttrs}>
          <title>${escHtml(c.idCarga)} · ${escHtml(item.unitLabel)} (${item.physicalTotal} ${item.physicalTotal === 1 ? 'contêiner' : 'contêineres'} de ${CONTAINER_UNIT_TONS} t) · ${escHtml(c.descricaoCarga)} (${fmtNum(c.pesoCarga)} t)${clickableDeck ? ' — Clique para descarregar' : ''}</title>
          <rect x="${sx.toFixed(1)}" y="${sy.toFixed(1)}" width="${slotW.toFixed(1)}" height="${slotH.toFixed(1)}" rx="2" fill="${escHtml(c.corHex || '#1E293B')}"/>
          <rect x="${sx.toFixed(1)}" y="${sy.toFixed(1)}" width="${slotW.toFixed(1)}" height="1.8" fill="#000000" fill-opacity="0.20"/>
          <rect x="${sx.toFixed(1)}" y="${(sy + slotH - 1.8).toFixed(1)}" width="${slotW.toFixed(1)}" height="1.8" fill="#000000" fill-opacity="0.22"/>
          ${ribs.join('')}
          ${hazMark}
          <text x="${tx.toFixed(1)}" y="${(sy + line1OffsetY).toFixed(1)}" fill="#FFFFFF" font-family="IBM Plex Sans, sans-serif" font-weight="700" font-size="${line1Size.toFixed(1)}">${escHtml(c.idCarga)}</text>
          <text x="${tx.toFixed(1)}" y="${(sy + line2OffsetY).toFixed(1)}" fill="#E2E8F0" font-family="IBM Plex Sans, sans-serif" font-weight="500" font-size="${line2Size.toFixed(1)}">${escHtml(item.unitLabel)}</text>
        </g>`);
      }
    }
  }

  let scaleCaptionText = '';
  if (deckPlan.capacidadeSlotsUteis > 36) {
    scaleCaptionText = deckPlan.extraHoldSlots > 0
      ? `Escala fixa: ${CONTAINER_UNIT_TONS} t/contêiner · +${deckPlan.extraHoldSlots.toLocaleString('pt-BR')} slots livres no porão`
      : `Escala fixa: ${CONTAINER_UNIT_TONS} t/contêiner · ${deckPlan.totalPhysicalUsed.toLocaleString('pt-BR')}/${deckPlan.capacidadeSlotsUteis.toLocaleString('pt-BR')} slots físicos`;
  }

  return {
    slotsMarkup: slotEls.join(''),
    scaleCaptionText,
    deckX,
    deckY,
    deckW,
    deckH,
    bulkheadX: deckX + padX + 9 * (slotW + gap) - 2.5,
  };
}

/**
 * Atualiza apenas os slots de convés in-place, preservando o <svg> e a animação contínua
 * de <g class="ship-hull-animated"> sem nenhum reset/tranco.
 */
export function updateBerthedShipDeckPreview(containerEl, navio, opts = {}) {
  if (!containerEl) return false;
  const slotsLayer = containerEl.querySelector('.ship-deck-slots-layer');
  if (!slotsLayer) return false;

  const compact = Boolean(opts.compact);
  const previewList = Array.isArray(opts.previewCargas) && opts.previewCargas.length
    ? opts.previewCargas.filter(Boolean)
    : (opts.previewCarga ? [opts.previewCarga] : []);
  const clickableDeck = Boolean(opts.clickableDeck);

  const { slotsMarkup, scaleCaptionText } = buildDeckSlotsMarkup(navio, {
    compact,
    previewList,
    clickableDeck,
  });

  const parser = new DOMParser();
  const doc = parser.parseFromString(
    `<svg xmlns="http://www.w3.org/2000/svg">${slotsMarkup}</svg>`,
    'image/svg+xml'
  );
  const parsedSvg = doc.documentElement;
  if (!parsedSvg || parsedSvg.querySelector('parsererror')) {
    return false;
  }

  const fragment = document.createDocumentFragment();
  while (parsedSvg.firstChild) {
    fragment.appendChild(document.importNode(parsedSvg.firstChild, true));
  }
  slotsLayer.replaceChildren(fragment);

  const captionEl = containerEl.querySelector('.ship-scale-caption');
  if (captionEl) {
    captionEl.textContent = scaleCaptionText;
  }

  return true;
}

/**
 * Réplica fiel do `Berth Water Basin` + `TopDown Ship` com escala física fixa (20 t/contêiner),
 * rótulo de 2 linhas (CX-XXXX + C-1..C-N), multi-preview (`previewCargas`) e animações marítimas V3.
 */
export function renderBerthedShipSvg(navio, opts = {}) {
  const compact = Boolean(opts.compact);
  const previewList = Array.isArray(opts.previewCargas) && opts.previewCargas.length
    ? opts.previewCargas.filter(Boolean)
    : (opts.previewCarga ? [opts.previewCarga] : []);
  const clickableDeck = Boolean(opts.clickableDeck);

  const hullColor = navio?.corCascoHex || '#1E3A5F';
  const hullBorder = getHullBorder(hullColor);
  const funnelColor = navio?.corChamineHex || hullColor;
  const idVertical = navio?.idVerticalPopa !== false;
  const idNavio = navio?.idNavio || 'NAV-1';
  const bercoLabel = String(navio?.berco || 'BERÇO 01').toUpperCase();

  // Geometria proporcional ao molde 1104×328 (full) ou 1104×242 (compact)
  const W = 1104;
  const H = compact ? 242 : 328;
  const shipX = 24;
  const shipY = compact ? 30 : 36;
  const shipW = 1056;
  const shipH = compact ? 196 : 274;

  // Juntas de concreto do cais (76px)
  const quaySeams = [];
  for (let qx = 76; qx < W; qx += 76) {
    quaySeams.push(`<rect x="${qx}" y="0" width="1" height="17" fill="#DFDDD4"/>`);
  }

  // Cabeços & Defensas (exato do Figcraft)
  const bollards = [19, 437, 702, 967].map((bx) => `
    <rect x="${bx}" y="5" width="10" height="9" rx="1.5" fill="#D5D7DB"/>
    <circle cx="${bx + 5}" cy="9.5" r="3" fill="#475569"/>
    <rect x="${bx - 4}" y="20" width="18" height="4.5" rx="1.5" fill="#334155"/>
  `).join('');

  // Curvas do casco Top-Down (popa arredondada à esquerda, proa pontiaguda à direita)
  const midY = shipH / 2;
  const hullPath = `M 28,2 L 892,2 C 958,2 1018,${(shipH * 0.20).toFixed(1)} 1054,${midY.toFixed(1)} C 1018,${(shipH * 0.80).toFixed(1)} 958,${shipH - 2} 892,${shipH - 2} L 28,${shipH - 2} C 8,${shipH - 2} 2,${shipH - 16} 2,${shipH - 36} L 2,36 C 2,16 8,2 28,2 Z`;

  // Ponte de comando (Bridge House) à esquerda
  const bridgeX = 36;
  const bridgeY = 14;
  const bridgeW = 134;
  const bridgeH = shipH - 28;
  const winStep = compact ? 14 : 13;
  const bridgeWindows = [];
  for (let wy = bridgeY + 10; wy < bridgeY + bridgeH - 10; wy += winStep) {
    bridgeWindows.push(`<rect x="${bridgeX + bridgeW - 10}" y="${wy}" width="4" height="6" rx="1" fill="#64748B"/>`);
  }

  // Convés de carga (10 colunas × 4 linhas = 40 slots; 9 úteis + 1 reserva 90%)
  const {
    slotsMarkup,
    scaleCaptionText,
    deckX,
    deckY,
    deckW,
    deckH,
    bulkheadX,
  } = buildDeckSlotsMarkup(navio, { compact, previewList, clickableDeck });

  // ID na popa (-90° vertical) ou horizontal na proa
  const idLabelSvg = idVertical
    ? `<text x="19" y="${midY.toFixed(1)}" transform="rotate(-90 19 ${midY.toFixed(1)})" text-anchor="middle" dominant-baseline="middle" fill="#FFFFFF" font-family="IBM Plex Sans, sans-serif" font-weight="700" font-size="12.5" letter-spacing="1.2">${escHtml(idNavio)}</text>`
    : `<text x="955" y="${(midY - 14).toFixed(1)}" text-anchor="middle" fill="#FFFFFF" font-family="IBM Plex Sans, sans-serif" font-weight="700" font-size="11.5" letter-spacing="0.8">${escHtml(idNavio)}</text>`;

  // Etiqueta limpa de escala fixa e capacidade extra do porão (quando > 36 slots úteis)
  const scaleCaptionSvg = `<text class="ship-scale-caption" x="${W - 16}" y="${H - 5.5}" text-anchor="end" fill="#34495E" font-family="IBM Plex Sans, sans-serif" font-weight="600" font-size="8.5" letter-spacing="0.2">${escHtml(scaleCaptionText)}</text>`;

  return `<div class="berth-svg-wrap">
    <svg viewBox="0 0 ${W} ${H}" role="img" aria-label="Navio ${escHtml(idNavio)} atracado no ${escHtml(bercoLabel)}">
      <!-- Bacia de Água -->
      <rect x="0.5" y="0.5" width="${W - 1}" height="${H - 1}" rx="10" fill="#D9EEF8" stroke="#B7D7EA" stroke-width="1"/>
      <rect x="1" y="20" width="${W - 2}" height="16" fill="#C9E3F3"/>
      <rect x="1" y="${H - 24}" width="${W - 2}" height="23" rx="8" fill="#E5F4FC"/>

      <!-- Ondinhas / Wavelets com Deriva Suave -->
      <g class="water-wavelets-a">
        <path d="M16,44 Q28,39 40,44" stroke="#FFFFFF" stroke-width="1.4" fill="none" stroke-linecap="round"/>
        <path d="M574,30 Q586,26 598,30" stroke="#FFFFFF" stroke-width="1.3" fill="none" stroke-linecap="round"/>
        <path d="M22,${H - 16} Q35,${H - 20} 48,${H - 16}" stroke="#9DC9E3" stroke-width="1.3" fill="none" stroke-linecap="round"/>
        <path d="M707,${H - 15} Q721,${H - 19} 735,${H - 15}" stroke="#9DC9E3" stroke-width="1.3" fill="none" stroke-linecap="round"/>
      </g>
      <g class="water-wavelets-b">
        <path d="M243,30 Q255,26 267,30" stroke="#FFFFFF" stroke-width="1.3" fill="none" stroke-linecap="round"/>
        <path d="M1046,42 Q1059,38 1072,42" stroke="#FFFFFF" stroke-width="1.4" fill="none" stroke-linecap="round"/>
        <path d="M397,${H - 13} Q412,${H - 17} 427,${H - 13}" stroke="#FFFFFF" stroke-width="1.4" fill="none" stroke-linecap="round"/>
        <path d="M1054,${H - 18} Q1068,${H - 22} 1082,${H - 18}" stroke="#FFFFFF" stroke-width="1.4" fill="none" stroke-linecap="round"/>
      </g>

      <!-- Cais de Concreto (Quay Apron) -->
      <path d="M1,10 Q1,1 10,1 L${W - 10},1 Q${W - 1},1 ${W - 1},10 L${W - 1},20 L1,20 Z" fill="#F0EFEA"/>
      ${quaySeams.join('')}
      <rect x="1" y="17" width="${W - 2}" height="3" fill="#EED59C"/>
      <rect x="1" y="19.5" width="${W - 2}" height="1" fill="#C9C5B8"/>
      ${bollards}
      <text x="42" y="12.5" fill="#6B6D6A" font-family="IBM Plex Sans, sans-serif" font-weight="700" font-size="8.5" letter-spacing="0.4">CAIS · ${escHtml(bercoLabel)} · ATRACADO</text>
      <!-- Boia Salva-Vidas no Cais -->
      <circle cx="1083" cy="9" r="5" fill="#F29B9B" stroke="#FFFFFF" stroke-width="1.4"/>
      <circle cx="1083" cy="9" r="2" fill="#F0EFEA"/>

      <!-- Cabos de Amarração (Popa e Proa) -->
      <line x1="24" y1="10" x2="${shipX + 26}" y2="${shipY + 26}" stroke="#64748B" stroke-width="1.4" stroke-dasharray="3 2"/>
      <line x1="442" y1="10" x2="${shipX + 380}" y2="${shipY + 8}" stroke="#64748B" stroke-width="1.2" opacity="0.7"/>
      <line x1="972" y1="10" x2="${shipX + 940}" y2="${shipY + 34}" stroke="#64748B" stroke-width="1.4" stroke-dasharray="3 2"/>

      <!-- Halo de Espuma & Bolhas ao Redor do Casco (Pulso Suave) -->
      <g class="water-foam-animated">
        <g transform="translate(${shipX - 7}, ${shipY - 6})">
          <path d="${hullPath}" transform="scale(1.013, 1.045)" fill="#FFFFFF" fill-opacity="0.65" stroke="#FFFFFF" stroke-width="3"/>
        </g>
        <circle cx="14" cy="${shipY + shipH * 0.35}" r="2.2" fill="#FFFFFF" opacity="0.9"/>
        <circle cx="16" cy="${shipY + shipH * 0.65}" r="1.8" fill="#FFFFFF" opacity="0.85"/>
        <circle cx="1090" cy="${shipY + shipH * 0.48}" r="2.4" fill="#FFFFFF" opacity="0.9"/>
        <circle cx="1086" cy="${shipY + shipH * 0.60}" r="1.8" fill="#FFFFFF" opacity="0.8"/>
        <circle cx="320" cy="${H - 9}" r="1.8" fill="#FFFFFF"/>
        <circle cx="605" cy="${H - 8}" r="2.0" fill="#FFFFFF"/>
        <circle cx="827" cy="${H - 9}" r="1.6" fill="#FFFFFF"/>
      </g>

      <!-- NAVIO TOP-DOWN COM BALANÇO MARÍTIMO NATURAL 60FPS -->
      <g transform="translate(${shipX}, ${shipY})">
        <g class="ship-settle-layer">
          <g class="ship-hull-animated">
            <!-- Casco -->
            <path d="${hullPath}" fill="${escHtml(hullColor)}" stroke="${escHtml(hullBorder)}" stroke-width="2"/>

            <!-- ID Vertical na Popa (-90°) ou Horizontal na Proa -->
            ${idLabelSvg}

            <!-- Ponte de Comando (Bridge House) & Chaminé -->
            <rect x="${bridgeX}" y="${bridgeY}" width="${bridgeW}" height="${bridgeH}" rx="6" fill="#FFFFFF" stroke="${escHtml(hullBorder)}" stroke-width="1.5"/>
            <rect x="${bridgeX + bridgeW - 13}" y="${bridgeY + 5}" width="9" height="${bridgeH - 10}" rx="2" fill="#ECEEF2"/>
            ${bridgeWindows.join('')}
            <rect x="${bridgeX + 10}" y="${(midY - 14).toFixed(1)}" width="24" height="28" rx="4" fill="#475569"/>
            <rect x="${bridgeX + 14}" y="${(midY - 10).toFixed(1)}" width="16" height="8" rx="2" fill="${escHtml(funnelColor)}"/>
            <circle cx="${bridgeX + 22}" cy="${(midY + 6).toFixed(1)}" r="4" fill="#1E293B"/>

            <!-- Convés de Carga (10×4 slots) -->
            <rect x="${deckX}" y="${deckY}" width="${deckW}" height="${deckH}" rx="4" fill="#F0F4F8" stroke="${escHtml(hullBorder)}" stroke-width="1.4"/>
            <g class="ship-deck-slots-layer">${slotsMarkup}</g>

            <!-- Antepara Vermelha 90% -->
            <rect x="${bulkheadX.toFixed(1)}" y="${deckY - 4}" width="2.5" height="${deckH + 8}" fill="#DC2626"/>
            <text x="${(bulkheadX - 4).toFixed(1)}" y="${deckY - 6}" text-anchor="end" fill="#DC2626" font-family="IBM Plex Sans, sans-serif" font-weight="700" font-size="9">90% LIMITE</text>

            <!-- Guincho de Proa -->
            <circle cx="955" cy="${midY.toFixed(1)}" r="6" fill="#FFFFFF" fill-opacity="0.92"/>
            <rect x="964" y="${(midY - 1).toFixed(1)}" width="42" height="2" rx="1" fill="#FFFFFF" fill-opacity="0.85"/>
          </g>
        </g>
      </g>

      ${scaleCaptionSvg}
    </svg>
  </div>`;
}

/**
 * Palco do Guindaste de Transbordo (Tela 03) com balanço suave pelo vento (crane-sway).
 */
export function renderCraneStageSvg(carga, origem, destino) {
  const color = carga?.corHex || '#0F766E';
  const id = carga?.idCarga || 'CX-1000';
  const perigosa = Boolean(carga?.perigosa);

  const ribs = [];
  for (let rx = 7; rx < 142; rx += 6) {
    ribs.push(`<rect x="${rx}" y="33" width="1.5" height="50" fill="#FFFFFF" fill-opacity="0.14"/>`);
  }

  return `<svg viewBox="0 0 430 162" width="100%" style="display:block;max-width:430px" role="img" aria-label="Guindaste em suspensão">
    <!-- Pill Origem -->
    <rect x="8" y="4" width="176" height="22" rx="5" fill="#ECFDF5" stroke="#A7F3D0"/>
    <text x="96" y="18.5" text-anchor="middle" fill="#1E4D45" font-family="IBM Plex Sans, sans-serif" font-weight="700" font-size="9">SAINDO DE: ${escHtml(origem?.idNavio || 'ORIGEM')}</text>
    <rect x="196" y="0" width="3" height="22" fill="#1E4D45"/>
    <polygon points="190,18 205,18 197.5,28" fill="#1E4D45"/>

    <!-- Pórtico do Guindaste -->
    <rect x="28" y="38" width="10" height="92" rx="2" fill="#1E293B"/>
    <rect x="392" y="38" width="10" height="92" rx="2" fill="#1E293B"/>
    <rect x="22" y="34" width="386" height="10" rx="3" fill="#F59E0B"/>
    <rect x="179" y="30" width="72" height="18" rx="4" fill="#1E293B"/>

    <!-- Arcos de Balanço pelo Vento -->
    <path d="M132,90 Q124,106 132,122" stroke="#94A3B8" stroke-width="1.5" fill="none" stroke-dasharray="3 2"/>
    <path d="M298,90 Q306,106 298,122" stroke="#94A3B8" stroke-width="1.5" fill="none" stroke-dasharray="3 2"/>

    <!-- Carga em Suspensão com Balanço Suave -->
    <g transform="translate(141, 48)">
      <g class="crane-sway-load" style="transform-box: fill-box; transform-origin: 50% 0%;">
        <rect x="52" y="0" width="2" height="26" fill="#1E293B"/>
        <rect x="94" y="0" width="2" height="26" fill="#1E293B"/>
        <rect x="0" y="26" width="148" height="5" rx="1" fill="#F59E0B"/>
        <rect x="0" y="31" width="148" height="54" rx="2" fill="${escHtml(color)}"/>
        <rect x="0" y="31" width="148" height="2" fill="#000000" fill-opacity="0.18"/>
        <rect x="0" y="83" width="148" height="2" fill="#000000" fill-opacity="0.22"/>
        ${ribs.join('')}
        ${perigosa ? `<rect x="0" y="31" width="4" height="54" fill="#DC2626"/>
          <polygon points="130,50 138,58 130,66 122,58" fill="#DC2626" stroke="#FFFFFF" stroke-width="1.1"/>
          <rect x="129.2" y="54.2" width="1.6" height="4.5" rx="0.8" fill="#FFFFFF"/>
          <circle cx="130" cy="60.6" r="1" fill="#FFFFFF"/>` : ''}
        <text x="10" y="48" fill="#FFFFFF" font-family="IBM Plex Sans, sans-serif" font-weight="700" font-size="11">${escHtml(id)}</text>
        <text x="10" y="63" fill="#E2E8F0" font-family="IBM Plex Sans, sans-serif" font-size="9.5">${escHtml(fmtNum(carga?.pesoCarga || 0))} t</text>
      </g>
    </g>

    <!-- Pill Destino -->
    <rect x="190" y="138" width="150" height="22" rx="5" fill="#EEF4F1" stroke="#CFE0D8"/>
    <text x="265" y="152.5" text-anchor="middle" fill="#2F5347" font-family="IBM Plex Sans, sans-serif" font-weight="700" font-size="9">INDO PARA: ${escHtml(destino?.idNavio || 'DESTINO')}</text>
    <rect x="358" y="138" width="3" height="16" fill="#3F6B5C"/>
    <polygon points="352,152 367,152 359.5,161" fill="#3F6B5C"/>
  </svg>`;
}
