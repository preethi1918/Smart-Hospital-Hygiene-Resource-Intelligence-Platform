/**
 * Live Database Dashboard Widget (Module 12) for index.html
 * Queries real Spring Boot DB metrics (/api/dashboard/summary) with ward & date-range filters.
 */
(function () {
  async function ensureTokenSilently() {
    let tok = window.SH && window.SH.getToken();
    if (tok) return tok;
    if (sessionStorage.getItem('sh_logged_out') === 'true') return '';
    try {
      const res = await fetch('/api/auth/login', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ email: 'admin@hospital.com', password: 'Admin@123456' })
      });
      if (res.ok) {
        const j = await res.json();
        if (j.data && j.data.token && window.SH) {
          window.SH.setSession(j.data);
          return j.data.token;
        }
      }
    } catch (_) {}
    return '';
  }

  async function loadDashboard() {
    const host = document.getElementById('live-db-dashboard-panel');
    if (!host) return;
    const tok = await ensureTokenSilently();
    if (!tok) {
      host.innerHTML = `<div class="sh-card"><p style="margin:0;color:#94a3b8;">Sign in via <a href="/login" style="color:#38bdf8;">Clinical Login</a> to view live hospital database KPIs.</p></div>`;
      return;
    }

    const wardSel = document.getElementById('dash-ward-filter');
    const startInp = document.getElementById('dash-start-date');
    const endInp = document.getElementById('dash-end-date');

    if (wardSel && wardSel.options.length <= 1) {
      try {
        const wr = await window.SH.apiFetch('/api/wards');
        (wr.data || []).forEach(w => {
          const opt = document.createElement('option');
          opt.value = w.wardId;
          opt.textContent = w.name;
          wardSel.appendChild(opt);
        });
      } catch (_) {}
    }

    const qs = new URLSearchParams();
    if (wardSel && wardSel.value) qs.set('wardId', wardSel.value);
    if (startInp && startInp.value) qs.set('startDate', startInp.value);
    if (endInp && endInp.value) qs.set('endDate', endInp.value);

    try {
      const res = await window.SH.apiFetch('/api/dashboard/summary?' + qs.toString());
      const d = res.data || {};
      const kpiContainer = document.getElementById('live-db-kpi-grid');
      const wardContainer = document.getElementById('live-db-ward-bars');

      if (kpiContainer) {
        kpiContainer.innerHTML = `
          <div class="sh-kpi-card"><div class="sh-kpi-label">Overall Hygiene Score</div><div class="sh-kpi-value" style="color:#34d399;">${d.overallHygieneScore ?? 0}%</div><div class="sh-kpi-sub">${d.totalWards ?? 0} Active Wards</div></div>
          <div class="sh-kpi-card"><div class="sh-kpi-label">Room Occupancy & Ready</div><div class="sh-kpi-value" style="color:#38bdf8;">${d.readyRooms ?? 0} / ${d.totalRooms ?? 0}</div><div class="sh-kpi-sub">${d.occupiedRooms ?? 0} Occupied • ${d.availableRooms ?? 0} Available</div></div>
          <div class="sh-kpi-card"><div class="sh-kpi-label">Pending Cleaning Tasks</div><div class="sh-kpi-value" style="color:${(d.pendingCleaningTasks || 0) > 0 ? '#fbbf24' : '#34d399'};">${d.pendingCleaningTasks ?? 0}</div><div class="sh-kpi-sub">Staff Task Completion: ${d.staffTaskCompletionRate ?? 100}%</div></div>
          <div class="sh-kpi-card"><div class="sh-kpi-label">Linen Availability</div><div class="sh-kpi-value">${d.linenAvailabilityPct ?? 100}%</div><div class="sh-kpi-sub">${d.linenCleanCount ?? 0} clean • ${d.linenInLaundryCount ?? 0} in laundry</div></div>
          <div class="sh-kpi-card"><div class="sh-kpi-label">Medical Equipment</div><div class="sh-kpi-value">${d.equipmentAvailabilityPct ?? 100}%</div><div class="sh-kpi-sub">${d.equipmentAvailableCount ?? 0}/${d.equipmentTotal ?? 0} ready • ${d.openMaintenanceRequests ?? 0} Open Maint</div></div>
          <div class="sh-kpi-card"><div class="sh-kpi-label">Inventory & Waste</div><div class="sh-kpi-value" style="color:${(d.inventoryLowStockCount || 0) > 0 ? '#f87171' : '#34d399'};">${d.inventoryLowStockCount ?? 0} Low SKUs</div><div class="sh-kpi-sub">Waste: ${d.wasteTotalKg ?? 0} kg (${d.wasteRecordsCount ?? 0} logs) • <a href="/alerts" style="color:#38bdf8;">${d.activeAlertsCount ?? 0} Alerts</a></div></div>
        `;
      }

      if (wardContainer) {
        const wards = d.wardHygieneBreakdown || [];
        wardContainer.innerHTML = wards.map(w => `
          <div style="margin-bottom:0.65rem;">
            <div style="display:flex;justify-content:space-between;font-size:0.8rem;margin-bottom:0.2rem;">
              <span><strong>${window.SH.escapeHtml(w.wardName)}</strong> <small style="color:#94a3b8;">(${w.wardType})</small></span>
              <span style="font-family:'JetBrains Mono',monospace;color:${w.meetsTarget ? '#34d399' : '#f87171'};font-weight:700;">${w.hygieneScore}% (Target ${w.hygieneTargetScore}%)</span>
            </div>
            <div class="sh-progress-track"><div class="sh-progress-fill" style="width:${w.hygieneScore}%;background:${w.meetsTarget ? '#10b981' : '#f59e0b'};"></div></div>
          </div>
        `).join('');
      }
    } catch (err) {
      console.warn('Live DB dashboard load skipped:', err.message);
    }
  }

  document.addEventListener('DOMContentLoaded', () => {
    const refreshBtn = document.getElementById('btn-dash-apply');
    if (refreshBtn) refreshBtn.addEventListener('click', loadDashboard);
    setTimeout(loadDashboard, 200);
  });
})();
