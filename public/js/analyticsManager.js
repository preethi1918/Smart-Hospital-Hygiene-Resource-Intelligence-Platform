(function () {
  async function init() {
    if (!window.SH.ensureAuthOrRedirect()) return;
    const end = new Date();
    const start = new Date();
    start.setDate(end.getDate() - 30);
    document.getElementById('an-start').value = start.toISOString().slice(0, 10);
    document.getElementById('an-end').value = end.toISOString().slice(0, 10);

    document.getElementById('btn-an-apply').addEventListener('click', loadAll);
    document.getElementById('btn-hyg-snapshot').addEventListener('click', takeSnapshot);

    await loadWards();
    await loadAll();
  }

  async function loadWards() {
    try {
      const wards = (await window.SH.apiFetch('/api/wards')).data || [];
      document.getElementById('an-ward').innerHTML = '<option value="">All Wards</option>' +
        wards.map(w => `<option value="${w.wardId}">${window.SH.escapeHtml(w.name)}</option>`).join('');
    } catch (_) {}
  }

  async function takeSnapshot() {
    try {
      await window.SH.apiFetch('/api/ward-hygiene/snapshot', { method: 'POST' });
      window.SH.toast('Ward hygiene snapshot persisted to historical trends', 'success');
      await loadAll();
    } catch (err) { window.SH.toast(err.message, 'error'); }
  }

  async function loadAll() {
    const wardId = document.getElementById('an-ward').value;
    const start = document.getElementById('an-start').value;
    const end = document.getElementById('an-end').value;
    const qs = new URLSearchParams();
    if (wardId) qs.set('wardId', wardId);
    if (start) qs.set('startDate', start);
    if (end) qs.set('endDate', end);

    try {
      const d = (await window.SH.apiFetch('/api/analytics/overview?' + qs.toString())).data || {};
      renderWardComparison(d.wardHygiene?.wardComparison || []);
      drawTrendChart(d.wardHygiene?.dailyTrend || []);
      drawWasteChart(d.wasteGeneration?.kgByCategory || {});
      renderDomainCards(d);
      renderStaffProductivity(d.staffProductivity?.staffLeaderboard || []);
    } catch (err) {
      window.SH.toast('Failed to load analytics: ' + err.message, 'error');
    }
  }

  function renderWardComparison(rows) {
    document.getElementById('ward-hyg-body').innerHTML = rows.length ? rows.map(w => `
      <tr>
        <td><strong>${window.SH.escapeHtml(w.wardName)}</strong><br><small style="color:#94a3b8;">${window.SH.escapeHtml(w.wardCode)}</small></td>
        <td><span class="sh-badge sh-badge-info">${w.wardType}</span></td>
        <td style="font-family:'JetBrains Mono',monospace;">
          <strong style="color:${w.meetsTarget ? '#34d399' : '#f87171'};">${w.hygieneScore}%</strong> / ${w.hygieneTargetScore}%
        </td>
        <td>${w.cleaningCompletionRate}%</td>
        <td>${w.pendingCleaningTasks}</td>
        <td style="color:${w.hygieneViolations > 0 ? '#f87171' : '#34d399'};font-weight:700;">${w.hygieneViolations}</td>
        <td>${w.linenAvailabilityRate}%</td>
        <td>${w.equipmentReadinessRate}%</td>
        <td>${w.readyRoomsCount} / ${w.totalRoomsCount}</td>
      </tr>
    `).join('') : '<tr><td colspan="9" class="sh-empty">No ward hygiene records found.</td></tr>';
  }

  function renderDomainCards(d) {
    const cp = d.cleaningPerformance || {};
    const lu = d.linenUsage || {};
    const eu = d.equipmentUtilization || {};
    const ic = d.inventoryConsumption || {};
    const ma = d.maintenanceAnalytics || {};
    const wg = d.wasteGeneration || {};
    const sp = d.staffProductivity || {};
    document.getElementById('analytics-domain-cards').innerHTML = `
      <div class="sh-kpi-card"><div class="sh-kpi-label">1. Cleaning Performance</div><div class="sh-kpi-value" style="color:#34d399;">${cp.completionRate ?? 0}%</div><div class="sh-kpi-sub">Avg clean: ${cp.avgTurnaroundMinutes ?? 0}m • Checklist pass: ${cp.checklistPassRate ?? 100}%</div></div>
      <div class="sh-kpi-card"><div class="sh-kpi-label">3. Linen Usage</div><div class="sh-kpi-value" style="color:#38bdf8;">${lu.totalAssets ?? 0} sets</div><div class="sh-kpi-sub">Avg wash: ${lu.avgWashCycles ?? 0} cycles • Damaged: ${lu.damagedOrRetiredCount ?? 0}</div></div>
      <div class="sh-kpi-card"><div class="sh-kpi-label">4. Equipment Utilization</div><div class="sh-kpi-value" style="color:#a78bfa;">${eu.operationalAvailabilityRate ?? 100}%</div><div class="sh-kpi-sub">${eu.totalEquipment ?? 0} units • Active util: ${eu.utilizationRate ?? 0}%</div></div>
      <div class="sh-kpi-card"><div class="sh-kpi-label">5. Inventory Flow</div><div class="sh-kpi-value">${ic.stockOutUnitsPeriod ?? 0} out</div><div class="sh-kpi-sub">+${ic.stockInUnitsPeriod ?? 0} restocked (${ic.transactionCountPeriod ?? 0} tx)</div></div>
      <div class="sh-kpi-card"><div class="sh-kpi-label">6. Maintenance Cost & Downtime</div><div class="sh-kpi-value" style="color:#fbbf24;">${ma.totalDowntimeMinutes ?? 0}m</div><div class="sh-kpi-sub">${ma.totalRequests ?? 0} orders • Cost: $${ma.totalMaintenanceCost ?? 0}</div></div>
      <div class="sh-kpi-card"><div class="sh-kpi-label">7. Biomedical Waste</div><div class="sh-kpi-value" style="color:#f87171;">${wg.totalWeightKg ?? 0} kg</div><div class="sh-kpi-sub">${wg.totalManifests ?? 0} chain-of-custody manifests</div></div>
      <div class="sh-kpi-card"><div class="sh-kpi-label">8. Staff Productivity</div><div class="sh-kpi-value" style="color:#34d399;">${sp.overallCompletionRate ?? 100}%</div><div class="sh-kpi-sub">${sp.completedTasks ?? 0} / ${sp.tasksEvaluated ?? 0} period tasks</div></div>
    `;
  }

  function renderStaffProductivity(list) {
    document.getElementById('an-staff-body').innerHTML = list.length ? list.map(s => `
      <tr>
        <td><strong>${window.SH.escapeHtml(s.staffName)}</strong></td>
        <td><span class="sh-badge sh-badge-info">${s.roleCode}</span></td>
        <td style="font-family:'JetBrains Mono',monospace;color:#34d399;font-weight:700;">${s.completedTasks}</td>
        <td style="font-family:'JetBrains Mono',monospace;">${s.activeTasks}</td>
      </tr>
    `).join('') : '<tr><td colspan="4" class="sh-empty">No staff productivity records in window.</td></tr>';
  }

  function drawTrendChart(points) {
    const canvas = document.getElementById('hygiene-trend-canvas');
    const ctx = canvas.getContext('2d');
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    if (!points.length) {
      ctx.fillStyle = '#94a3b8';
      ctx.font = '13px sans-serif';
      ctx.fillText('No historical points yet — click Snapshot Ward Hygiene to capture.', 24, 110);
      return;
    }
    const pad = 34;
    const w = canvas.width - pad * 2;
    const h = canvas.height - pad * 2;
    ctx.strokeStyle = 'rgba(148,163,184,0.2)';
    ctx.beginPath();
    ctx.moveTo(pad, pad); ctx.lineTo(pad, pad + h); ctx.lineTo(pad + w, pad + h);
    ctx.stroke();

    ctx.strokeStyle = '#06b6d4';
    ctx.lineWidth = 2.5;
    ctx.beginPath();
    points.forEach((pt, idx) => {
      const x = pad + (points.length === 1 ? w / 2 : (idx / (points.length - 1)) * w);
      const val = Math.max(50, Math.min(100, pt.avgHygieneScore || 90));
      const y = pad + ((100 - val) / 50) * h;
      if (idx === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y);
    });
    ctx.stroke();

    ctx.fillStyle = '#38bdf8';
    ctx.font = '11px monospace';
    points.forEach((pt, idx) => {
      const x = pad + (points.length === 1 ? w / 2 : (idx / (points.length - 1)) * w);
      const val = Math.max(50, Math.min(100, pt.avgHygieneScore || 90));
      const y = pad + ((100 - val) / 50) * h;
      ctx.beginPath(); ctx.arc(x, y, 4, 0, Math.PI * 2); ctx.fill();
      ctx.fillText(String(pt.date || '').slice(5), x - 16, pad + h + 16);
      ctx.fillText(val.toFixed(1) + '%', x - 14, y - 9);
    });
  }

  function drawWasteChart(kgByCat) {
    const canvas = document.getElementById('waste-bar-canvas');
    const ctx = canvas.getContext('2d');
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    const entries = Object.entries(kgByCat);
    const maxVal = Math.max(10, ...entries.map(([, v]) => Number(v) || 0));
    const colors = {
      YELLOW_INFECTIOUS: '#f59e0b',
      RED_SHARPS_PLASTICS: '#ef4444',
      BLUE_GLASSWARE_METALLIC: '#3b82f6',
      BLACK_GENERAL_NONHAZARDOUS: '#64748b',
      PURPLE_CYTOTOXIC: '#a855f7'
    };
    const barW = 68;
    const gap = 22;
    entries.forEach(([k, v], i) => {
      const val = Number(v) || 0;
      const x = 28 + i * (barW + gap);
      const barH = Math.max(4, (val / maxVal) * 145);
      const y = 175 - barH;
      ctx.fillStyle = colors[k] || '#06b6d4';
      ctx.fillRect(x, y, barW, barH);
      ctx.fillStyle = '#e2e8f0';
      ctx.font = '11px monospace';
      ctx.fillText(val + 'kg', x + 10, y - 6);
      ctx.fillStyle = '#94a3b8';
      ctx.fillText(k.split('_')[0], x + 8, 195);
    });
  }

  document.addEventListener('DOMContentLoaded', init);
})();
