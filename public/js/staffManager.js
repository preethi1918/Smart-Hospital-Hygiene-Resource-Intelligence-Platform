(function () {
  let tasks = [];
  let staffList = [];

  async function init() {
    if (!window.SH.ensureAuthOrRedirect()) return;
    bindEvents();
    await reloadAll();
  }

  async function reloadAll() {
    await Promise.all([loadWorkload(), loadTasks(), loadStaff(), loadWards()]);
  }

  function bindEvents() {
    document.querySelectorAll('.sh-tab-btn').forEach(btn => {
      btn.addEventListener('click', () => {
        document.querySelectorAll('.sh-tab-btn').forEach(b => b.classList.remove('active'));
        btn.classList.add('active');
        ['tasks', 'workload', 'directory'].forEach(t => {
          document.getElementById('tab-' + t).style.display = t === btn.dataset.tab ? 'block' : 'none';
        });
      });
    });

    document.getElementById('btn-staff-refresh').addEventListener('click', reloadAll);
    document.getElementById('task-status-filter').addEventListener('change', renderTasks);
    document.getElementById('task-prio-filter').addEventListener('change', renderTasks);

    document.getElementById('btn-open-staff-modal').addEventListener('click', () => {
      document.getElementById('staff-modal').style.display = 'flex';
    });
    document.getElementById('btn-close-staff-modal').addEventListener('click', () => {
      document.getElementById('staff-modal').style.display = 'none';
    });
    document.getElementById('btn-open-task-modal').addEventListener('click', () => {
      document.getElementById('task-modal').style.display = 'flex';
    });
    document.getElementById('btn-close-task-modal').addEventListener('click', () => {
      document.getElementById('task-modal').style.display = 'none';
    });
    document.getElementById('btn-close-act-modal').addEventListener('click', () => {
      document.getElementById('activity-modal').style.display = 'none';
    });

    document.getElementById('staff-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      try {
        await window.SH.apiFetch('/api/staff', {
          method: 'POST',
          body: {
            employeeId: document.getElementById('st-empid').value.trim(),
            email: document.getElementById('st-email').value.trim(),
            firstName: document.getElementById('st-first').value.trim(),
            lastName: document.getElementById('st-last').value.trim(),
            department: document.getElementById('st-dept').value.trim(),
            roleCode: document.getElementById('st-role').value,
            password: document.getElementById('st-pass').value
          }
        });
        document.getElementById('staff-modal').style.display = 'none';
        e.target.reset();
        window.SH.toast('Staff member registered', 'success');
        await reloadAll();
      } catch (err) { window.SH.toast(err.message, 'error'); }
    });

    document.getElementById('task-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      try {
        await window.SH.apiFetch('/api/tasks', {
          method: 'POST',
          body: {
            taskType: document.getElementById('tk-type').value,
            priority: document.getElementById('tk-prio').value,
            assignedToUserId: document.getElementById('tk-staff').value || null,
            wardId: document.getElementById('tk-ward').value || null,
            locationName: document.getElementById('tk-loc').value.trim(),
            specialInstructions: document.getElementById('tk-instr').value.trim()
          }
        });
        document.getElementById('task-modal').style.display = 'none';
        e.target.reset();
        window.SH.toast('Task dispatched to staff queue', 'success');
        await reloadAll();
      } catch (err) { window.SH.toast(err.message, 'error'); }
    });
  }

  async function loadWorkload() {
    try {
      const s = (await window.SH.apiFetch('/api/tasks/workload')).data || {};
      document.getElementById('staff-kpis').innerHTML = `
        <div class="sh-kpi-card"><div class="sh-kpi-label">Total Tasks</div><div class="sh-kpi-value">${s.totalTasks || 0}</div><div class="sh-kpi-sub">${s.pendingTasks || 0} pending • ${s.inProgressTasks || 0} active</div></div>
        <div class="sh-kpi-card"><div class="sh-kpi-label">Completion Rate</div><div class="sh-kpi-value" style="color:#34d399;">${s.completionRate || 0}%</div><div class="sh-kpi-sub">${s.completedTasks || 0} completed</div></div>
        <div class="sh-kpi-card"><div class="sh-kpi-label">Overdue SLA Tasks</div><div class="sh-kpi-value" style="color:#f87171;">${s.overdueTasks || 0}</div><div class="sh-kpi-sub">Needs escalation</div></div>
        <div class="sh-kpi-card"><div class="sh-kpi-label">Active Personnel</div><div class="sh-kpi-value" style="color:#38bdf8;">${(s.staffWorkload || []).length}</div><div class="sh-kpi-sub">Multi-role hospital ops</div></div>
      `;
      document.getElementById('workload-body').innerHTML = (s.staffWorkload || []).map(w => `
        <tr>
          <td><strong>${window.SH.escapeHtml(w.fullName)}</strong></td>
          <td><span class="sh-badge sh-badge-info">${w.roleCode}</span></td>
          <td>${window.SH.escapeHtml(w.department || '—')}</td>
          <td style="font-family:'JetBrains Mono',monospace;">${w.activeTasks}</td>
          <td style="font-family:'JetBrains Mono',monospace;color:${w.overdueTasks > 0 ? '#f87171' : '#94a3b8'};">${w.overdueTasks}</td>
          <td style="font-family:'JetBrains Mono',monospace;color:#34d399;">${w.completedTasks}</td>
          <td><span class="${window.SH.badgeClassFor(w.workloadLevel)}">${w.workloadLevel}</span></td>
        </tr>
      `).join('');
    } catch (_) {}
  }

  async function loadTasks() {
    try {
      tasks = (await window.SH.apiFetch('/api/tasks')).data || [];
      renderTasks();
    } catch (_) {}
  }

  function renderTasks() {
    const st = document.getElementById('task-status-filter').value;
    const pr = document.getElementById('task-prio-filter').value;
    const rows = tasks.filter(t => (!st || t.status === st) && (!pr || t.priority === pr));
    document.getElementById('tasks-body').innerHTML = rows.length ? rows.map(t => `
      <tr>
        <td style="font-family:'JetBrains Mono',monospace;font-weight:700;color:#38bdf8;">${window.SH.escapeHtml(t.taskCode)}</td>
        <td><strong>${window.SH.escapeHtml(t.taskType)}</strong><br><small style="color:#94a3b8;">${window.SH.escapeHtml(t.locationName || t.wardName || '—')}</small></td>
        <td>${window.SH.escapeHtml(t.assignedStaffName)}</td>
        <td><span class="${window.SH.badgeClassFor(t.priority)}">${t.priority}</span></td>
        <td>${window.SH.formatDateTime(t.deadlineAt)}${t.overdue ? ' <span class="sh-badge sh-badge-danger">OVERDUE</span>' : ''}</td>
        <td><span class="${window.SH.badgeClassFor(t.status)}">${t.status}</span></td>
        <td>
          <div style="display:flex;gap:0.35rem;flex-wrap:wrap;">
            ${t.status === 'PENDING' || t.status === 'ASSIGNED' || t.status === 'OVERDUE' ? `<button class="sh-btn sh-btn-warning" onclick="window.__taskStep(${t.taskId}, 'IN_PROGRESS')">Start</button>` : ''}
            ${t.status !== 'COMPLETED' && t.status !== 'VERIFIED' ? `<button class="sh-btn sh-btn-success" onclick="window.__taskStep(${t.taskId}, 'COMPLETED')">Complete</button>` : ''}
            ${t.status === 'COMPLETED' ? `<button class="sh-btn sh-btn-primary" onclick="window.__taskStep(${t.taskId}, 'VERIFIED')">Verify</button>` : ''}
          </div>
        </td>
      </tr>
    `).join('') : '<tr><td colspan="7" class="sh-empty">No tasks match filter.</td></tr>';
  }

  window.__taskStep = async (id, status) => {
    try {
      await window.SH.apiFetch('/api/tasks/' + id + '/status', { method: 'PATCH', body: { status } });
      window.SH.toast('Task status -> ' + status, 'success');
      await reloadAll();
    } catch (err) { window.SH.toast(err.message, 'error'); }
  };

  async function loadStaff() {
    try {
      staffList = (await window.SH.apiFetch('/api/staff')).data || [];
      document.getElementById('tk-staff').innerHTML = '<option value="">— Auto / Unassigned —</option>' +
        staffList.map(u => `<option value="${u.userId}">${window.SH.escapeHtml(u.fullName)} (${u.roleCode})</option>`).join('');
      document.getElementById('staff-dir-body').innerHTML = staffList.map(u => `
        <tr>
          <td style="font-family:'JetBrains Mono',monospace;">${window.SH.escapeHtml(u.employeeId)}</td>
          <td><strong>${window.SH.escapeHtml(u.fullName)}</strong><br><small style="color:#94a3b8;">${window.SH.escapeHtml(u.email)}</small></td>
          <td>${window.SH.escapeHtml(u.department || '—')}</td>
          <td><span class="sh-badge sh-badge-info">${u.roleCode}</span></td>
          <td style="font-family:'JetBrains Mono',monospace;">${u.activeTaskCount} active / ${u.completedTaskCount} done</td>
          <td><span class="${window.SH.badgeClassFor(u.status)}">${u.status}</span></td>
          <td><button class="sh-btn sh-btn-secondary" onclick="window.__viewStaffActivity(${u.userId}, '${window.SH.escapeHtml(u.fullName)}')">History</button></td>
        </tr>
      `).join('');
    } catch (_) {}
  }

  window.__viewStaffActivity = async (id, name) => {
    try {
      const res = (await window.SH.apiFetch('/api/staff/' + id)).data;
      document.getElementById('act-modal-title').textContent = 'Activity History — ' + name;
      const acts = res.recentActivities || [];
      const tasksArr = res.recentTasks || [];
      document.getElementById('act-modal-body').innerHTML = `
        <p style="font-size:0.84rem;color:#94a3b8;">Cleaning Logs: <strong>${res.recentCleaningLogsCount}</strong> | Audit Actions: <strong>${res.recentAuditEventsCount}</strong></p>
        <h4 style="color:#38bdf8;margin:0.75rem 0 0.4rem;">Recent Tasks</h4>
        ${tasksArr.length ? tasksArr.map(t => `<div style="padding:0.45rem 0;border-bottom:1px solid rgba(148,163,184,0.1);font-size:0.8rem;"><strong>${t.taskCode}</strong> (${t.status}) — ${window.SH.escapeHtml(t.locationName)}</div>`).join('') : '<div class="sh-empty">No recent tasks</div>'}
        <h4 style="color:#38bdf8;margin:0.9rem 0 0.4rem;">Audit Activity</h4>
        ${acts.length ? acts.map(a => `<div style="padding:0.45rem 0;border-bottom:1px solid rgba(148,163,184,0.1);font-size:0.8rem;"><strong>${a.actionType}</strong>: ${window.SH.escapeHtml(a.description)} <br><small style="color:#94a3b8;">${window.SH.formatDateTime(a.timestamp)}</small></div>`).join('') : '<div class="sh-empty">No audit activity logged yet</div>'}
      `;
      document.getElementById('activity-modal').style.display = 'flex';
    } catch (err) { window.SH.toast(err.message, 'error'); }
  };

  async function loadWards() {
    try {
      const wards = (await window.SH.apiFetch('/api/wards')).data || [];
      document.getElementById('tk-ward').innerHTML = '<option value="">— Hospital-Wide —</option>' +
        wards.map(w => `<option value="${w.wardId}">${window.SH.escapeHtml(w.name)}</option>`).join('');
    } catch (_) {}
  }

  document.addEventListener('DOMContentLoaded', init);
})();
