(function () {
  let requests = [];

  async function init() {
    if (!window.SH.ensureAuthOrRedirect()) return;
    bindEvents();
    await Promise.all([loadStats(), loadEquipmentOptions(), loadRequests(), loadPreventive(), loadDowntime()]);
  }

  function bindEvents() {
    document.querySelectorAll('.sh-tab-btn').forEach(btn => {
      btn.addEventListener('click', () => {
        document.querySelectorAll('.sh-tab-btn').forEach(b => b.classList.remove('active'));
        btn.classList.add('active');
        ['requests', 'preventive', 'downtime'].forEach(t => {
          document.getElementById('tab-' + t).style.display = t === btn.dataset.tab ? 'block' : 'none';
        });
      });
    });

    document.getElementById('btn-maint-refresh').addEventListener('click', () => {
      loadStats(); loadRequests(); loadPreventive(); loadDowntime();
    });
    ['maint-search', 'maint-status-filter', 'maint-priority-filter'].forEach(id => {
      document.getElementById(id).addEventListener('input', renderRequests);
    });

    document.getElementById('btn-open-request-modal').addEventListener('click', () => openCreateModal(false));
    document.getElementById('btn-open-fault-modal').addEventListener('click', () => openCreateModal(true));
    document.getElementById('btn-close-create-modal').addEventListener('click', () => {
      document.getElementById('maint-create-modal').style.display = 'none';
    });
    document.getElementById('btn-close-complete-modal').addEventListener('click', () => {
      document.getElementById('maint-complete-modal').style.display = 'none';
    });

    document.getElementById('maint-create-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      const isFault = document.getElementById('maint-is-fault').value === 'true';
      const eqVal = document.getElementById('maint-equipment-id').value;
      const schedVal = document.getElementById('maint-scheduled-date').value;
      const body = {
        equipmentId: eqVal ? Number(eqVal) : null,
        title: document.getElementById('maint-title').value.trim(),
        problemDescription: document.getElementById('maint-desc').value.trim(),
        maintenanceType: document.getElementById('maint-type').value,
        priority: document.getElementById('maint-priority').value,
        assignedTechnicianName: document.getElementById('maint-tech-name').value.trim() || null,
        scheduledDate: schedVal || null,
        faultReport: isFault
      };
      try {
        await window.SH.apiFetch(isFault ? '/api/maintenance/fault' : '/api/maintenance/requests', {
          method: 'POST',
          body
        });
        document.getElementById('maint-create-modal').style.display = 'none';
        window.SH.toast(isFault ? 'Equipment fault reported & flagged' : 'Maintenance request scheduled', 'success');
        await Promise.all([loadStats(), loadRequests(), loadPreventive()]);
      } catch (err) {
        window.SH.toast(err.message, 'error');
      }
    });

    document.getElementById('maint-complete-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      const id = document.getElementById('complete-req-id').value;
      const nextDate = document.getElementById('complete-next-date').value;
      const body = {
        partsReplaced: document.getElementById('complete-parts').value.trim(),
        cost: Number(document.getElementById('complete-cost').value || 0),
        downtimeMinutes: Number(document.getElementById('complete-downtime').value || 30),
        conditionAfter: document.getElementById('complete-condition').value,
        nextScheduledDate: nextDate || null,
        resolutionNotes: document.getElementById('complete-notes').value.trim()
      };
      try {
        await window.SH.apiFetch('/api/maintenance/' + id + '/complete', { method: 'PATCH', body });
        document.getElementById('maint-complete-modal').style.display = 'none';
        window.SH.toast('Maintenance completed & equipment certified AVAILABLE', 'success');
        await Promise.all([loadStats(), loadRequests(), loadPreventive(), loadDowntime()]);
      } catch (err) {
        window.SH.toast(err.message, 'error');
      }
    });
  }

  function openCreateModal(isFault) {
    document.getElementById('maint-is-fault').value = String(isFault);
    document.getElementById('maint-modal-title').textContent = isFault ? '⚠️ Report Equipment Fault / Malfunction' : '+ Schedule Maintenance Request';
    document.getElementById('maint-priority').value = isFault ? 'HIGH' : 'MEDIUM';
    document.getElementById('maint-type').value = isFault ? 'CORRECTIVE_BREAKDOWN' : 'PREVENTIVE_PLANNED';
    document.getElementById('maint-create-form').reset();
    document.getElementById('maint-is-fault').value = String(isFault);
    document.getElementById('maint-create-modal').style.display = 'flex';
  }

  async function loadStats() {
    try {
      const res = await window.SH.apiFetch('/api/maintenance/stats');
      const s = res.data || {};
      document.getElementById('maint-kpis').innerHTML = `
        <div class="sh-kpi-card"><div class="sh-kpi-label">Total Work Orders</div><div class="sh-kpi-value">${s.totalRequests || 0}</div><div class="sh-kpi-sub">All tracked maintenance</div></div>
        <div class="sh-kpi-card"><div class="sh-kpi-label">Open Backlog</div><div class="sh-kpi-value" style="color:#fbbf24;">${s.openRequests || 0}</div><div class="sh-kpi-sub">${s.inProgressRequests || 0} in progress</div></div>
        <div class="sh-kpi-card"><div class="sh-kpi-label">Completed Repairs</div><div class="sh-kpi-value" style="color:#34d399;">${s.completedRequests || 0}</div><div class="sh-kpi-sub">${s.totalMaintenanceLogs || 0} service logs</div></div>
        <div class="sh-kpi-card"><div class="sh-kpi-label">Total Downtime</div><div class="sh-kpi-value" style="color:#f87171;">${s.totalDowntimeMinutes || 0}m</div><div class="sh-kpi-sub">${s.overduePreventiveEquipment || 0} overdue preventive units</div></div>
      `;
    } catch (err) {
      window.SH.toast('Failed to load maintenance stats: ' + err.message, 'error');
    }
  }

  async function loadEquipmentOptions() {
    try {
      const res = await window.SH.apiFetch('/api/equipment');
      const sel = document.getElementById('maint-equipment-id');
      sel.innerHTML = '<option value="">— Facility / Non-Equipment Issue —</option>' +
        (res.data || []).map(e => `<option value="${e.equipmentId}">${window.SH.escapeHtml(e.equipmentCode)} — ${window.SH.escapeHtml(e.name)}</option>`).join('');
    } catch (_) {}
  }

  async function loadRequests() {
    try {
      const res = await window.SH.apiFetch('/api/maintenance');
      requests = res.data || [];
      renderRequests();
    } catch (err) {
      document.getElementById('maint-requests-body').innerHTML = `<tr><td colspan="9" class="sh-empty">${window.SH.escapeHtml(err.message)}</td></tr>`;
    }
  }

  function renderRequests() {
    const q = document.getElementById('maint-search').value.trim().toLowerCase();
    const st = document.getElementById('maint-status-filter').value;
    const pr = document.getElementById('maint-priority-filter').value;
    const rows = requests.filter(r =>
      (!st || r.status === st) &&
      (!pr || r.priority === pr) &&
      (!q || (r.requestCode + ' ' + r.title + ' ' + (r.equipmentCode || '') + ' ' + (r.equipmentName || '')).toLowerCase().includes(q))
    );
    const tbody = document.getElementById('maint-requests-body');
    if (!rows.length) {
      tbody.innerHTML = '<tr><td colspan="9" class="sh-empty">No maintenance work orders match the active filter.</td></tr>';
      return;
    }
    tbody.innerHTML = rows.map(r => `
      <tr>
        <td style="font-family:'JetBrains Mono',monospace;font-weight:700;color:#38bdf8;">${window.SH.escapeHtml(r.requestCode)}</td>
        <td>${r.equipmentCode ? `<strong>${window.SH.escapeHtml(r.equipmentCode)}</strong><br><small style="color:#94a3b8;">${window.SH.escapeHtml(r.equipmentName)}</small>` : window.SH.escapeHtml(r.wardName || 'General Facility')}</td>
        <td><strong>${window.SH.escapeHtml(r.title)}</strong><br><small style="color:#94a3b8;">${window.SH.escapeHtml(r.problemDescription)}</small></td>
        <td><span class="sh-badge sh-badge-muted">${window.SH.escapeHtml(r.maintenanceType)}</span></td>
        <td><span class="${window.SH.badgeClassFor(r.priority)}">${r.priority}</span></td>
        <td>${window.SH.escapeHtml(r.assignedTechnicianName || 'Unassigned')}<br><small style="color:#94a3b8;">${r.scheduledDate || 'Unscheduled'}</small></td>
        <td style="font-family:'JetBrains Mono',monospace;">${r.downtimeMinutes || 0} min</td>
        <td><span class="${window.SH.badgeClassFor(r.status)}">${r.status}</span></td>
        <td>
          <div style="display:flex;gap:0.35rem;flex-wrap:wrap;">
            ${r.status === 'REQUESTED' || r.status === 'ASSIGNED' ? `<button class="sh-btn sh-btn-secondary" onclick="window.__maintAssign(${r.requestId})">Schedule</button>` : ''}
            ${r.status !== 'IN_PROGRESS' && r.status !== 'COMPLETED' ? `<button class="sh-btn sh-btn-warning" onclick="window.__maintStart(${r.requestId})">Start</button>` : ''}
            ${r.status !== 'COMPLETED' ? `<button class="sh-btn sh-btn-success" onclick="window.__maintOpenComplete(${r.requestId})">Complete</button>` : ''}
          </div>
        </td>
      </tr>
    `).join('');
  }

  window.__maintAssign = async (id) => {
    const tech = prompt('Assign technician name:', 'Ananya Menon');
    if (!tech) return;
    const date = prompt('Scheduled date (YYYY-MM-DD):', new Date().toISOString().slice(0, 10));
    try {
      await window.SH.apiFetch('/api/maintenance/' + id + '/assign', {
        method: 'PATCH',
        body: { assignedTechnicianName: tech, scheduledDate: date || null }
      });
      window.SH.toast('Technician scheduled', 'success');
      loadRequests();
    } catch (err) { window.SH.toast(err.message, 'error'); }
  };

  window.__maintStart = async (id) => {
    try {
      await window.SH.apiFetch('/api/maintenance/' + id + '/start', { method: 'PATCH' });
      window.SH.toast('Repair started', 'info');
      loadStats(); loadRequests();
    } catch (err) { window.SH.toast(err.message, 'error'); }
  };

  window.__maintOpenComplete = (id) => {
    document.getElementById('complete-req-id').value = id;
    const dt = new Date();
    dt.setDate(dt.getDate() + 90);
    document.getElementById('complete-next-date').value = dt.toISOString().slice(0, 10);
    document.getElementById('maint-complete-modal').style.display = 'flex';
  };

  async function loadPreventive() {
    try {
      const res = await window.SH.apiFetch('/api/maintenance/preventive');
      const rows = res.data || [];
      document.getElementById('maint-preventive-body').innerHTML = rows.length ? rows.map(r => `
        <tr>
          <td style="font-family:'JetBrains Mono',monospace;">${window.SH.escapeHtml(r.equipmentCode)}</td>
          <td>${window.SH.escapeHtml(r.equipmentName)}</td>
          <td>${window.SH.escapeHtml(r.category)}</td>
          <td>${window.SH.escapeHtml(r.locationName || '—')}</td>
          <td>${r.lastMaintenanceDate || '—'}</td>
          <td style="font-family:'JetBrains Mono',monospace;font-weight:700;">${r.nextMaintenanceDue || '—'}</td>
          <td><span class="${window.SH.badgeClassFor(r.condition)}">${r.condition}</span></td>
          <td><span class="sh-badge ${r.overdue ? 'sh-badge-danger' : (r.dueSoon ? 'sh-badge-warn' : 'sh-badge-ok')}">${r.overdue ? 'OVERDUE' : (r.dueSoon ? 'DUE SOON' : 'ON TRACK')}</span></td>
        </tr>
      `).join('') : '<tr><td colspan="8" class="sh-empty">No preventive schedules found.</td></tr>';
    } catch (_) {}
  }

  async function loadDowntime() {
    try {
      const res = await window.SH.apiFetch('/api/maintenance/downtime');
      const rows = res.data || [];
      document.getElementById('maint-downtime-body').innerHTML = rows.length ? rows.map(r => `
        <tr>
          <td style="font-family:'JetBrains Mono',monospace;">${window.SH.escapeHtml(r.requestCode)}</td>
          <td>${window.SH.escapeHtml(r.equipmentCode)} — ${window.SH.escapeHtml(r.equipmentName)}</td>
          <td>${window.SH.escapeHtml(r.maintenanceType)}</td>
          <td>${window.SH.formatDateTime(r.startedAt)}</td>
          <td>${window.SH.formatDateTime(r.completedAt)}</td>
          <td style="font-weight:700;color:#fbbf24;">${r.downtimeMinutes} min</td>
          <td>${window.SH.escapeHtml(r.technician || '—')}</td>
          <td><span class="${window.SH.badgeClassFor(r.status)}">${r.status}</span></td>
        </tr>
      `).join('') : '<tr><td colspan="8" class="sh-empty">No recorded equipment downtime events yet.</td></tr>';
    } catch (_) {}
  }

  document.addEventListener('DOMContentLoaded', init);
})();
