(function () {
  async function init() {
    if (!window.SH.ensureAuthOrRedirect()) return;
    document.querySelectorAll('.sh-tab-btn').forEach(btn => {
      btn.addEventListener('click', () => {
        document.querySelectorAll('.sh-tab-btn').forEach(b => b.classList.remove('active'));
        btn.classList.add('active');
        ['matrix', 'history'].forEach(t => {
          document.getElementById('tab-' + t).style.display = t === btn.dataset.tab ? 'block' : 'none';
        });
      });
    });
    document.getElementById('btn-readiness-refresh').addEventListener('click', () => { loadMatrix(); loadHistory(); });
    document.getElementById('readiness-ward-filter').addEventListener('change', loadMatrix);
    await loadWards();
    await Promise.all([loadMatrix(), loadHistory()]);
  }

  async function loadWards() {
    try {
      const wards = (await window.SH.apiFetch('/api/wards')).data || [];
      document.getElementById('readiness-ward-filter').innerHTML = '<option value="">All Wards</option>' +
        wards.map(w => `<option value="${w.wardId}">${window.SH.escapeHtml(w.name)}</option>`).join('');
    } catch (_) {}
  }

  async function loadMatrix() {
    const wardId = document.getElementById('readiness-ward-filter').value;
    try {
      const rows = (await window.SH.apiFetch('/api/readiness' + (wardId ? '?wardId=' + wardId : ''))).data || [];
      const ready = rows.filter(r => r.computedReady).length;
      const blocked = rows.filter(r => r.missingRequirements && r.missingRequirements.length > 0).length;
      const avg = rows.length ? Math.round(rows.reduce((a, b) => a + (b.readinessScore || 0), 0) / rows.length) : 100;

      document.getElementById('readiness-kpis').innerHTML = `
        <div class="sh-kpi-card"><div class="sh-kpi-label">Evaluated Rooms</div><div class="sh-kpi-value">${rows.length}</div><div class="sh-kpi-sub">Live hospital capacity</div></div>
        <div class="sh-kpi-card"><div class="sh-kpi-label">Certified Ready</div><div class="sh-kpi-value" style="color:#34d399;">${ready}</div><div class="sh-kpi-sub">All 5 gates passed</div></div>
        <div class="sh-kpi-card"><div class="sh-kpi-label">Readiness Blockers</div><div class="sh-kpi-value" style="color:#f87171;">${blocked}</div><div class="sh-kpi-sub">Blocked from READY_FOR_USE</div></div>
        <div class="sh-kpi-card"><div class="sh-kpi-label">Average Readiness Score</div><div class="sh-kpi-value" style="color:#38bdf8;">${avg}%</div><div class="sh-kpi-sub">Weighted compliance</div></div>
      `;

      const pill = (ok, lbl) => `<span class="sh-badge ${ok ? 'sh-badge-ok' : 'sh-badge-danger'}" style="margin-right:3px;">${ok ? '✓' : '✕'} ${lbl}</span>`;
      document.getElementById('readiness-body').innerHTML = rows.length ? rows.map(r => `
        <tr>
          <td><strong>Room ${window.SH.escapeHtml(r.roomNumber)}</strong><br><small style="font-family:'JetBrains Mono',monospace;color:#38bdf8;">${window.SH.escapeHtml(r.qrCodeIdentifier)}</small></td>
          <td>${window.SH.escapeHtml(r.wardName || '—')}<br><small style="color:#94a3b8;">${r.roomType}</small></td>
          <td><span class="${window.SH.badgeClassFor(r.currentStatus)}">${r.currentStatus}</span></td>
          <td style="font-family:'JetBrains Mono',monospace;font-weight:800;color:${r.readinessScore >= 100 ? '#34d399' : '#fbbf24'};">${r.readinessScore}%</td>
          <td>${pill(r.cleaningComplete, 'Clean')}${pill(r.hygienePassed, 'Hyg')}${pill(r.linenReady, 'Linen')}${pill(r.equipmentReady, 'Equip')}${pill(r.wasteCleared, 'Waste')}</td>
          <td>${r.missingRequirements && r.missingRequirements.length ? r.missingRequirements.map(m => `<div style="color:#fca5a5;font-size:0.78rem;">• ${window.SH.escapeHtml(m)}</div>`).join('') : '<span style="color:#34d399;">All checks passed</span>'}</td>
          <td><button class="sh-btn ${r.computedReady ? 'sh-btn-secondary' : 'sh-btn-primary'}" onclick="window.__certifyReady(${r.roomId})">Certify Ready</button></td>
        </tr>
      `).join('') : '<tr><td colspan="7" class="sh-empty">No rooms match filter.</td></tr>';
    } catch (err) {
      document.getElementById('readiness-body').innerHTML = `<tr><td colspan="7" class="sh-empty">${window.SH.escapeHtml(err.message)}</td></tr>`;
    }
  }

  window.__certifyReady = async (roomId) => {
    try {
      await window.SH.apiFetch('/api/readiness/rooms/' + roomId + '/mark-ready', { method: 'POST' });
      window.SH.toast('Room certified READY_FOR_USE and audit logged', 'success');
      await Promise.all([loadMatrix(), loadHistory()]);
    } catch (err) {
      window.SH.toast('Blocked: ' + err.message, 'error');
      await loadHistory();
    }
  };

  async function loadHistory() {
    try {
      const rows = (await window.SH.apiFetch('/api/readiness/history')).data || [];
      document.getElementById('readiness-history-body').innerHTML = rows.length ? rows.map(h => `
        <tr>
          <td>${window.SH.formatDateTime(h.evaluatedAt)}</td>
          <td><strong>Room ${window.SH.escapeHtml(h.roomNumber)}</strong></td>
          <td>${window.SH.escapeHtml(h.wardName || '—')}</td>
          <td><span class="${window.SH.badgeClassFor(h.readinessStatus)}">${h.readinessStatus}</span></td>
          <td style="font-family:'JetBrains Mono',monospace;">${h.readinessScore}%</td>
          <td>${window.SH.escapeHtml(h.evaluatedByName || '—')}</td>
          <td><small>${window.SH.escapeHtml(h.missingRequirements || '—')}</small></td>
        </tr>
      `).join('') : '<tr><td colspan="7" class="sh-empty">No readiness certification evaluations logged yet.</td></tr>';
    } catch (_) {}
  }

  document.addEventListener('DOMContentLoaded', init);
})();
