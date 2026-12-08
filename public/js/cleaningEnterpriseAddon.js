/**
 * Add-on for Cleaning Checklists, Recurring/Deep Schedules & Missed Cleaning Detection
 */
(function () {
  async function loadExtensions() {
    const host = document.getElementById('cleaning-enterprise-extensions');
    if (!host) return;

    const token = (window.SH && window.SH.getToken()) || '';
    if (!token) {
      setTimeout(loadExtensions, 600);
      return;
    }

    try {
      const [missedRes, schRes, chkRes] = await Promise.all([
        window.SH.apiFetch('/api/cleaning/missed'),
        window.SH.apiFetch('/api/cleaning/schedules'),
        window.SH.apiFetch('/api/cleaning/checklists')
      ]);

      const missed = missedRes.data || {};
      const schedules = schRes.data || [];
      const checklists = chkRes.data || [];

      host.innerHTML = `
        <div class="sh-card" style="margin-top:1.5rem;">
          <div class="sh-card-header">
            <h3>🕒 Recurring & Deep Cleaning Schedules + Missed SLA Monitor</h3>
            <div style="display:flex;gap:0.5rem;align-items:center;">
              <span class="sh-badge ${(missed.overdueTasksCount || 0) + (missed.overdueSchedulesCount || 0) > 0 ? 'sh-badge-danger' : 'sh-badge-ok'}">
                Missed: ${missed.overdueTasksCount || 0} Tasks / ${missed.overdueSchedulesCount || 0} Schedules
              </span>
              <button class="sh-btn sh-btn-primary" id="btn-add-clean-sch">+ Add Deep/Recurring Schedule</button>
            </div>
          </div>
          <div class="sh-table-wrap">
            <table class="sh-table">
              <thead><tr><th>Code</th><th>Schedule Name</th><th>Method</th><th>Deep Clean</th><th>Freq</th><th>Next Due</th><th>Last Run</th><th>Action</th></tr></thead>
              <tbody>
                ${schedules.map(s => `
                  <tr>
                    <td style="font-family:'JetBrains Mono',monospace;color:#38bdf8;">${window.SH.escapeHtml(s.scheduleCode)}</td>
                    <td><strong>${window.SH.escapeHtml(s.scheduleName)}</strong><br><small style="color:#94a3b8;">${window.SH.escapeHtml(s.wardName || s.roomNumber || 'Hospital')}</small></td>
                    <td>${window.SH.escapeHtml(s.cleaningMethod)}</td>
                    <td>${s.isDeepCleaning ? '<span class="sh-badge sh-badge-warn">DEEP CLEAN</span>' : 'Routine'}</td>
                    <td>Every ${s.frequencyHours}h</td>
                    <td style="color:${s.overdue ? '#f87171' : '#e2e8f0'};">${window.SH.formatDateTime(s.nextDueAt)}</td>
                    <td>${window.SH.formatDateTime(s.lastExecutedAt)}</td>
                    <td><button class="sh-btn sh-btn-success" onclick="window.__execCleanSchedule(${s.scheduleId})">Dispatch Now</button></td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          </div>
        </div>

        <div class="sh-card">
          <div class="sh-card-header">
            <h3>📋 Digital Cleaning Verification Checklists</h3>
            <button class="sh-btn sh-btn-primary" id="btn-submit-clean-chk">+ Submit Checklist</button>
          </div>
          <div class="sh-table-wrap">
            <table class="sh-table">
              <thead><tr><th>Code</th><th>Checklist Name</th><th>Items Passed</th><th>Completion</th><th>Compliance</th><th>Verified By</th><th>Action</th></tr></thead>
              <tbody>
                ${checklists.length ? checklists.map(c => `
                  <tr>
                    <td style="font-family:'JetBrains Mono',monospace;">${window.SH.escapeHtml(c.checklistCode)}</td>
                    <td><strong>${window.SH.escapeHtml(c.checklistName)}</strong></td>
                    <td>${c.completedItems} / ${c.totalItems}</td>
                    <td>${c.completionPercentage}%</td>
                    <td><span class="sh-badge ${c.allRequiredPassed ? 'sh-badge-ok' : 'sh-badge-danger'}">${c.allRequiredPassed ? 'PASSED' : 'INCOMPLETE'}</span></td>
                    <td>${window.SH.escapeHtml(c.verifiedByName || 'Pending Verification')}</td>
                    <td>${!c.verifiedAt ? `<button class="sh-btn sh-btn-secondary" onclick="window.__verifyChecklist(${c.checklistId})">Verify</button>` : 'Verified ✓'}</td>
                  </tr>
                `).join('') : '<tr><td colspan="7" class="sh-empty">No cleaning checklists submitted yet.</td></tr>'}
              </tbody>
            </table>
          </div>
        </div>
      `;

      document.getElementById('btn-add-clean-sch').addEventListener('click', async () => {
        const name = prompt('Schedule Name (e.g. OT Deep UV-C Fogging):');
        if (!name) return;
        const hrs = prompt('Frequency in hours:', '12');
        try {
          await window.SH.apiFetch('/api/cleaning/schedules', {
            method: 'POST',
            body: { scheduleName: name, frequencyHours: Number(hrs || 12), isDeepCleaning: true, cleaningMethod: 'UVC_IRRADIATION' }
          });
          window.SH.toast('Deep cleaning schedule created', 'success');
          loadExtensions();
        } catch (err) { window.SH.toast(err.message, 'error'); }
      });

      document.getElementById('btn-submit-clean-chk').addEventListener('click', async () => {
        const name = prompt('Checklist Title:', 'Room Terminal Sanitization Verification');
        if (!name) return;
        try {
          await window.SH.apiFetch('/api/cleaning/checklists', {
            method: 'POST',
            body: {
              checklistName: name,
              items: [
                { key: 'touch', label: 'High-touch surfaces disinfected', required: true, checked: true },
                { key: 'floor', label: 'Quaternary wet floor sterilization', required: true, checked: true },
                { key: 'waste', label: 'Biohazard bin sealed & liner replaced', required: true, checked: true },
                { key: 'uvc', label: 'ATP swab & odor audit passed', required: true, checked: true }
              ]
            }
          });
          window.SH.toast('Cleaning checklist recorded (100% passed)', 'success');
          loadExtensions();
        } catch (err) { window.SH.toast(err.message, 'error'); }
      });
    } catch (_) {}
  }

  window.__execCleanSchedule = async (id) => {
    try {
      await window.SH.apiFetch('/api/cleaning/schedules/' + id + '/execute', { method: 'POST' });
      window.SH.toast('Scheduled cleaning task dispatched!', 'success');
      loadExtensions();
    } catch (err) { window.SH.toast(err.message, 'error'); }
  };

  window.__verifyChecklist = async (id) => {
    try {
      await window.SH.apiFetch('/api/cleaning/checklists/' + id + '/verify', { method: 'POST', body: { notes: 'Supervisor quality certified' } });
      window.SH.toast('Checklist verified!', 'success');
      loadExtensions();
    } catch (err) { window.SH.toast(err.message, 'error'); }
  };

  document.addEventListener('DOMContentLoaded', () => setTimeout(loadExtensions, 450));
})();
