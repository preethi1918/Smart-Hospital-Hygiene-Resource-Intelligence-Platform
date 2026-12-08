(function () {
  let page = 0;
  let totalPages = 1;

  async function init() {
    if (!window.SH.ensureAuthOrRedirect()) return;
    document.getElementById('btn-au-search').addEventListener('click', () => { page = 0; loadLogs(); });
    document.getElementById('btn-au-prev').addEventListener('click', () => { if (page > 0) { page--; loadLogs(); } });
    document.getElementById('btn-au-next').addEventListener('click', () => { if (page + 1 < totalPages) { page++; loadLogs(); } });
    await Promise.all([loadStats(), loadLogs()]);
  }

  async function loadStats() {
    try {
      const s = (await window.SH.apiFetch('/api/audit/stats')).data || {};
      document.getElementById('audit-kpis').innerHTML = `
        <div class="sh-kpi-card"><div class="sh-kpi-label">Total Audit Entries</div><div class="sh-kpi-value">${s.totalEntries || 0}</div><div class="sh-kpi-sub">Tamper-resistant ledger</div></div>
        <div class="sh-kpi-card"><div class="sh-kpi-label">Last 24 Hours</div><div class="sh-kpi-value" style="color:#38bdf8;">${s.last24HoursEntries || 0}</div><div class="sh-kpi-sub">Operational trace events</div></div>
        <div class="sh-kpi-card"><div class="sh-kpi-label">Audited Entity Domains</div><div class="sh-kpi-value">${Object.keys(s.byEntityType || {}).length}</div><div class="sh-kpi-sub">Hospital-wide coverage</div></div>
      `;
    } catch (_) {}
  }

  async function loadLogs() {
    const qs = new URLSearchParams({ page: String(page), size: '25' });
    const search = document.getElementById('au-search').value.trim();
    const entity = document.getElementById('au-entity').value;
    const start = document.getElementById('au-start').value;
    const end = document.getElementById('au-end').value;
    if (search) qs.set('search', search);
    if (entity) qs.set('entityType', entity);
    if (start) qs.set('startDate', start);
    if (end) qs.set('endDate', end);

    try {
      const res = (await window.SH.apiFetch('/api/audit?' + qs.toString())).data || {};
      totalPages = Math.max(1, res.totalPages || 1);
      document.getElementById('audit-page-info').textContent = `Page ${page + 1} of ${totalPages} (${res.totalElements || 0} total entries)`;
      const rows = res.content || [];
      document.getElementById('audit-body').innerHTML = rows.length ? rows.map(a => `
        <tr>
          <td style="white-space:nowrap;">${window.SH.formatDateTime(a.createdAt)}</td>
          <td>${window.SH.escapeHtml(a.actorName || 'System')}</td>
          <td><span class="sh-badge sh-badge-info">${window.SH.escapeHtml(a.actionType)}</span></td>
          <td style="font-family:'JetBrains Mono',monospace;"><strong>${window.SH.escapeHtml(a.entityType)}</strong><br><small style="color:#38bdf8;">${window.SH.escapeHtml(a.entityId)}</small></td>
          <td>${window.SH.escapeHtml(a.description)}</td>
          <td style="font-family:'JetBrains Mono',monospace;font-size:0.73rem;color:#94a3b8;">
            ${a.oldValues ? 'Old: ' + window.SH.escapeHtml(a.oldValues) + '<br>' : ''}
            ${a.newValues ? 'New: ' + window.SH.escapeHtml(a.newValues) : '—'}
          </td>
        </tr>
      `).join('') : '<tr><td colspan="6" class="sh-empty">No audit trail entries match your filter.</td></tr>';
    } catch (err) {
      document.getElementById('audit-body').innerHTML = `<tr><td colspan="6" class="sh-empty">${window.SH.escapeHtml(err.message)}</td></tr>`;
    }
  }

  document.addEventListener('DOMContentLoaded', init);
})();
