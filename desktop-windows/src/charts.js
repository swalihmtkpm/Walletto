// Pure SVG Charts for Wallettoᵐᵗ Desktop Analytics & Dashboard (100% offline, zero external CDN)
window.WallettoCharts = (() => {
  const esc = (s) =>
    String(s ?? "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;");

  function groupedBarChart(items, formatVal) {
    // items: [{ label, income, expense }]
    if (!items.length) return `<div class="empty-state">No data yet</div>`;
    const maxVal = Math.max(1, ...items.flatMap((d) => [d.income, d.expense]));
    const w = 520;
    const h = 210;
    const padL = 12;
    const padB = 28;
    const padT = 18;
    const chartH = h - padB - padT;
    const slotW = (w - padL * 2) / items.length;
    const barW = Math.min(20, Math.max(8, slotW * 0.28));

    const gridLines = [0.25, 0.5, 0.75, 1]
      .map((f) => {
        const y = padT + chartH * (1 - f);
        return `<line x1="${padL}" y1="${y}" x2="${w - padL}" y2="${y}" stroke="currentColor" stroke-opacity="0.1" stroke-dasharray="3 3" />`;
      })
      .join("");

    const bars = items
      .map((d, idx) => {
        const cx = padL + idx * slotW + slotW / 2;
        const incH = Math.max(2, (d.income / maxVal) * chartH);
        const expH = Math.max(2, (d.expense / maxVal) * chartH);
        const incY = padT + chartH - incH;
        const expY = padT + chartH - expH;
        return `
          <g>
            <rect x="${cx - barW - 2}" y="${incY}" width="${barW}" height="${incH}" rx="4" fill="#00B04F">
              <title>${esc(d.label)} Income: ${esc(formatVal(d.income))}</title>
            </rect>
            <rect x="${cx + 2}" y="${expY}" width="${barW}" height="${expH}" rx="4" fill="#F26161">
              <title>${esc(d.label)} Expense: ${esc(formatVal(d.expense))}</title>
            </rect>
            <text x="${cx}" y="${h - 8}" text-anchor="middle" font-size="11" fill="var(--muted)">${esc(d.label)}</text>
          </g>`;
      })
      .join("");

    return `
      <div style="width:100%">
        <svg viewBox="0 0 ${w} ${h}" style="width:100%;height:210px;display:block">
          ${gridLines}
          ${bars}
        </svg>
        <div class="chart-legend">
          <span class="legend-item"><span class="legend-dot" style="background:#00B04F"></span>Income</span>
          <span class="legend-item"><span class="legend-dot" style="background:#F26161"></span>Expense</span>
        </div>
      </div>`;
  }

  function donutChart(slices, formatVal, centerLabel = "Total") {
    // slices: [{ label, value, color }]
    const clean = slices.filter((s) => s.value > 0);
    const total = clean.reduce((a, b) => a + b.value, 0);
    if (!clean.length || total <= 0) {
      return `<div class="empty-state">No records in this period</div>`;
    }
    const r = 64;
    const cx = 86;
    const cy = 86;
    const circ = 2 * Math.PI * r;
    let offset = 0;

    const segs = clean
      .map((s) => {
        const frac = s.value / total;
        const dash = frac * circ;
        const seg = `<circle cx="${cx}" cy="${cy}" r="${r}" fill="none" stroke="${esc(s.color)}" stroke-width="22"
          stroke-dasharray="${dash} ${circ - dash}" stroke-dashoffset="${-offset}" transform="rotate(-90 ${cx} ${cy})">
          <title>${esc(s.label)}: ${esc(formatVal(s.value))} (${Math.round(frac * 100)}%)</title>
        </circle>`;
        offset += dash;
        return seg;
      })
      .join("");

    const legend = clean
      .slice(0, 8)
      .map((s) => {
        const pct = Math.round((s.value / total) * 100);
        return `
          <div class="row-between" style="font-size:12.5px;padding:3px 0">
            <span class="legend-item"><span class="legend-dot" style="background:${esc(s.color)}"></span>${esc(s.label)}</span>
            <span style="font-weight:700">${esc(formatVal(s.value))} <span class="muted">(${pct}%)</span></span>
          </div>`;
      })
      .join("");

    return `
      <div style="display:flex;align-items:center;gap:20px;flex-wrap:wrap;width:100%">
        <svg viewBox="0 0 172 172" style="width:168px;height:168px;flex-shrink:0">
          ${segs}
          <text x="${cx}" y="${cy - 4}" text-anchor="middle" font-size="11" fill="var(--muted)">${esc(centerLabel)}</text>
          <text x="${cx}" y="${cy + 15}" text-anchor="middle" font-size="13" font-weight="800" fill="var(--text)">${esc(formatVal(total))}</text>
        </svg>
        <div style="flex:1;min-width:170px">${legend}</div>
      </div>`;
  }

  function lineChart(points, formatVal, strokeColor = "#00E676") {
    // points: [{ label, value }]
    if (!points.length) return `<div class="empty-state">No trend data yet</div>`;
    const maxV = Math.max(1, ...points.map((p) => p.value));
    const minV = Math.min(0, ...points.map((p) => p.value));
    const span = Math.max(1, maxV - minV);
    const w = 520;
    const h = 195;
    const padX = 28;
    const padT = 18;
    const padB = 28;
    const ch = h - padT - padB;
    const stepX = points.length > 1 ? (w - padX * 2) / (points.length - 1) : 0;

    const coords = points.map((p, i) => ({
      x: padX + i * stepX,
      y: padT + ch - ((p.value - minV) / span) * ch,
      ...p
    }));

    const pathD = coords.map((c, i) => `${i === 0 ? "M" : "L"}${c.x.toFixed(1)},${c.y.toFixed(1)}`).join(" ");
    const areaD = `${pathD} L${coords[coords.length - 1].x.toFixed(1)},${(padT + ch).toFixed(1)} L${coords[0].x.toFixed(1)},${(padT + ch).toFixed(1)} Z`;

    const dots = coords
      .map(
        (c) => `
        <circle cx="${c.x}" cy="${c.y}" r="4.5" fill="${strokeColor}" stroke="var(--surface)" stroke-width="2">
          <title>${esc(c.label)}: ${esc(formatVal(c.value))}</title>
        </circle>
        <text x="${c.x}" y="${h - 8}" text-anchor="middle" font-size="11" fill="var(--muted)">${esc(c.label)}</text>`
      )
      .join("");

    return `
      <svg viewBox="0 0 ${w} ${h}" style="width:100%;height:195px;display:block">
        <defs>
          <linearGradient id="lineGrad_${strokeColor.replace("#", "")}" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stop-color="${strokeColor}" stop-opacity="0.32" />
            <stop offset="100%" stop-color="${strokeColor}" stop-opacity="0.01" />
          </linearGradient>
        </defs>
        <path d="${areaD}" fill="url(#lineGrad_${strokeColor.replace("#", "")})" />
        <path d="${pathD}" fill="none" stroke="${strokeColor}" stroke-width="2.6" stroke-linejoin="round" stroke-linecap="round" />
        ${dots}
      </svg>`;
  }

  function horizontalBars(rows, formatVal) {
    // rows: [{ label, value, color }]
    const clean = rows.filter((r) => r.value > 0);
    if (!clean.length) return `<div class="empty-state">No records yet</div>`;
    const maxV = Math.max(1, ...clean.map((r) => r.value));
    return `<div class="col-gap" style="width:100%">${clean
      .map((r) => {
        const pct = Math.max(3, Math.round((r.value / maxV) * 100));
        return `
          <div>
            <div class="row-between" style="font-size:12.5px;margin-bottom:4px">
              <span>${esc(r.label)}</span>
              <strong>${esc(formatVal(r.value))}</strong>
            </div>
            <div class="progress-track" style="margin:0;height:8px">
              <div class="progress-fill" style="width:${pct}%;background:${esc(r.color || "#00B04F")}"></div>
            </div>
          </div>`;
      })
      .join("")}</div>`;
  }

  return { groupedBarChart, donutChart, lineChart, horizontalBars };
})();
