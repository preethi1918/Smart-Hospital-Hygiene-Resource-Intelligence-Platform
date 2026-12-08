(function () {
  let alerts = [];

  async function init() {
    if (!window.SH.ensureAuthOrRedirect()) return;
    document.getElementById('btn-eval-alerts').addEventListener('click', evaluateNow);
    document.getElementById('btn-al-refresh').addEventListener('click', reloadAll);
    ['al-status', 'al-severity', 'al-type'].forEach(id => {
      document.getElementById(id).addEventListener('change', renderTable);
    });
    await reloadAll();
  }

  async function reloadAll() {
    await Promise.all([loadStats(), loadAlerts()]);
  }

  async function evaluateNow() {
    const btn = document.getElementById('btn-eval-alerts');
    btn.disabled = true;
    try {
      const res = await window.SH.apiFetch('/api/system-alerts/evaluate', { method: 'POST' });
      window.SH.toast('Rule engine scan complete. New alerts triggered: ' + (res.data?.newlyTriggered || 0), 'success');
      await reloadAll();
    } catch (err) {
      window.SH.toast(err.message, 'error');
    } finally {
      btn.disabled = false;
    }
  }

  async function loadStats() {
    try {
      const s = (await window.SH.apiFetch('/api/system-alerts/stats')).data || {};
      document.getElementById('alert-kpis').innerHTML = `
        <div class="sh-kpi-card"><div class="sh-kpi-label">Active Unacked</div><div class="sh-kpi-value" style="color:#f87171;">${s.activeCount || 0}</div><div class="sh-kpi-sub">${s.criticalOpenCount || 0} CRITICAL severity</div></div>
        <div class="sh-kpi-card"><div class="sh-kpi-label">Acknowledged</div><div class="sh-kpi-value" style="color:#fbbf24;">${s.acknowledgedCount || 0}</div><div class="sh-kpi-sub">In remediation</div></div>
        <div class="sh-kpi-card"><div class="sh-kpi-label">Resolved</div><div class="sh-kpi-value" style="color:#34d399;">${s.resolvedCount || 0}</div><div class="sh-kpi-sub">Closed incidents</div></div>
        <div class="sh-kpi-card"><div class="sh-kpi-label">Total Logged</div><div class="sh-kpi-value">${s.totalAlerts || 0}</div><div class="sh-kpi-sub">All 9 operational rules</div></div>
      `;
    } catch (_) {}
  }

  async function loadAlerts() {
    try {
      alerts = (await window.SH.apiFetch('/api/system-alerts')).data || [];
      renderTable();
    } catch (err) {
      document.getElementById('alerts-body').innerHTML = `<tr><td colspan="8" class="sh-empty">${window.SH.escapeHtml(err.message)}</td></tr>`;
    }
  }

  function renderTable() {
    const st = document.getElementById('al-status').value;
    const sv = document.getElementById('al-severity').value;
    const tp = document.getElementById('al-type').value;
    const rows = alerts.filter(a => (!st || a.status === st) && (!sv || a.severity === sv) && (!tp || a.alertType === tp));
    document.getElementById('alerts-body').innerHTML = rows.length ? rows.map(a => `
      <tr>
        <td style="font-family:'JetBrains Mono',monospace;color:#38bdf8;font-weight:700;">${window.SH.escapeHtml(a.alertCode)}</td>
        <td><span class="sh-badge sh-badge-muted">${a.alertType}</span></td>
        <td><span class="${window.SH.badgeClassFor(a.severity)}">${a.severity}</span></td>
        <td><strong>${window.SH.escapeHtml(a.title)}</strong><br><small style="color:#94a3b8;">${window.SH.escapeHtml(a.message)}</small></td>
        <td>${window.SH.escapeHtml(a.wardName || a.resourceCode || 'Hospital-Wide')}</td>
        <td><span class="${window.SH.badgeClassFor(a.status)}">${a.status}</span>${a.acknowledgedByName ? `<br><small style="color:#94a3b8;">By ${window.SH.escapeHtml(a.acknowledgedByName)}</small>` : ''}</td>
        <td>${window.SH.formatDateTime(a.createdAt)}</td>
        <td>
          <div style="display:flex;gap:0.35rem;flex-wrap:wrap;">
            ${a.status === 'ACTIVE' ? `<button class="sh-btn sh-btn-warning" onclick="window.__ackAlert(${a.alertId})">Ack</button>` : ''}
            ${a.status !== 'RESOLVED' ? `<button class="sh-btn sh-btn-success" onclick="window.__resolveAlert(${a.alertId})">Resolve</button>` : ''}
          </div>
        </td>
      </tr>
    `).join('') : '<tr><td colspan="8" class="sh-empty">No operational alerts match the selected filters.</td></tr>';
  }

  window.__ackAlert = async (id) => {
    try {
      await window.SH.apiFetch('/api/system-alerts/' + id + '/acknowledge', { method: 'PATCH' });
      window.SH.toast('Alert acknowledged', 'info');
      await reloadAll();
    } catch (err) { window.SH.toast(err.message, 'error'); }
  };

  window.__resolveAlert = async (id) => {
    const notes = prompt('Resolution verification note:', 'Corrective action verified');
    if (notes === null) return;
    try {
      await window.SH.apiFetch('/api/system-alerts/' + id + '/resolve', { method: 'PATCH', body: { resolutionNotes: notes } });
      window.SH.toast('Alert resolved & archived', 'success');
      await reloadAll();
    } catch (err) { window.SH.toast(err.message, 'error'); }
  };

  document.addEventListener('DOMContentLoaded', init);
})();
