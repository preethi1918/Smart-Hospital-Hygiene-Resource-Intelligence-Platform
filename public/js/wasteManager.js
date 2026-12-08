(function () {
  async function init() {
    if (!window.SH.ensureAuthOrRedirect()) return;
    bindEvents();
    await Promise.all([loadStats(), loadWards(), loadBins(), loadLogs(), loadCategories()]);
  }

  function bindEvents() {
    document.querySelectorAll('.sh-tab-btn').forEach(btn => {
      btn.addEventListener('click', () => {
        document.querySelectorAll('.sh-tab-btn').forEach(b => b.classList.remove('active'));
        btn.classList.add('active');
        ['logs', 'bins', 'categories'].forEach(t => {
          document.getElementById('tab-' + t).style.display = t === btn.dataset.tab ? 'block' : 'none';
        });
      });
    });

    document.getElementById('btn-open-waste-modal').addEventListener('click', () => {
      document.getElementById('waste-log-modal').style.display = 'flex';
    });
    document.getElementById('btn-close-waste-modal').addEventListener('click', () => {
      document.getElementById('waste-log-modal').style.display = 'none';
    });
    document.getElementById('btn-open-bin-modal').addEventListener('click', () => {
      document.getElementById('waste-bin-modal').style.display = 'flex';
    });
    document.getElementById('btn-close-bin-modal').addEventListener('click', () => {
      document.getElementById('waste-bin-modal').style.display = 'none';
    });
    document.getElementById('btn-open-cat-modal').addEventListener('click', () => {
      document.getElementById('waste-cat-modal').style.display = 'flex';
    });
    document.getElementById('btn-close-cat-modal').addEventListener('click', () => {
      document.getElementById('waste-cat-modal').style.display = 'none';
    });

    document.getElementById('waste-log-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      try {
        await window.SH.apiFetch('/api/waste/logs', {
          method: 'POST',
          body: {
            wardId: Number(document.getElementById('wlog-ward').value),
            wasteBinId: document.getElementById('wlog-bin').value ? Number(document.getElementById('wlog-bin').value) : null,
            wasteCategory: document.getElementById('wlog-cat').value,
            weightKg: Number(document.getElementById('wlog-weight').value),
            disposalDestination: document.getElementById('wlog-dest').value.trim() || null,
            notes: document.getElementById('wlog-notes').value.trim() || null
          }
        });
        document.getElementById('waste-log-modal').style.display = 'none';
        window.SH.toast('Biomedical waste manifest logged', 'success');
        await Promise.all([loadStats(), loadBins(), loadLogs()]);
      } catch (err) { window.SH.toast(err.message, 'error'); }
    });

    document.getElementById('waste-bin-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      try {
        await window.SH.apiFetch('/api/waste/bins', {
          method: 'POST',
          body: {
            binCode: document.getElementById('wbin-code').value.trim(),
            binName: document.getElementById('wbin-name').value.trim(),
            wardId: document.getElementById('wbin-ward').value ? Number(document.getElementById('wbin-ward').value) : null,
            wasteCategory: document.getElementById('wbin-cat').value,
            capacityKg: Number(document.getElementById('wbin-cap').value || 25)
          }
        });
        document.getElementById('waste-bin-modal').style.display = 'none';
        e.target.reset();
        window.SH.toast('Waste receptacle registered', 'success');
        await Promise.all([loadStats(), loadBins()]);
      } catch (err) { window.SH.toast(err.message, 'error'); }
    });

    document.getElementById('waste-cat-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      try {
        await window.SH.apiFetch('/api/waste/categories', {
          method: 'POST',
          body: {
            categoryCode: document.getElementById('wcat-code').value.trim(),
            displayName: document.getElementById('wcat-name').value.trim(),
            bagColor: document.getElementById('wcat-color').value.trim(),
            complianceStandard: document.getElementById('wcat-std').value.trim(),
            maxRetentionHours: Number(document.getElementById('wcat-hours').value || 24),
            disposalMethod: document.getElementById('wcat-method').value.trim(),
            segregationInstructions: document.getElementById('wcat-instr').value.trim()
          }
        });
        document.getElementById('waste-cat-modal').style.display = 'none';
        e.target.reset();
        window.SH.toast('Compliance category saved', 'success');
        await loadCategories();
      } catch (err) { window.SH.toast(err.message, 'error'); }
    });
  }

  async function loadStats() {
    try {
      const s = (await window.SH.apiFetch('/api/waste/stats')).data || {};
      document.getElementById('waste-kpis').innerHTML = `
        <div class="sh-kpi-card"><div class="sh-kpi-label">Total Biomedical Weight</div><div class="sh-kpi-value" style="color:#fbbf24;">${s.totalWeightKg || 0} kg</div><div class="sh-kpi-sub">${s.totalLogs || 0} manifests</div></div>
        <div class="sh-kpi-card"><div class="sh-kpi-label">Disposed Manifests</div><div class="sh-kpi-value" style="color:#34d399;">${s.disposedManifests || 0}</div><div class="sh-kpi-sub">CBWTF verified</div></div>
        <div class="sh-kpi-card"><div class="sh-kpi-label">Bins >= 80% Full</div><div class="sh-kpi-value" style="color:#f87171;">${s.binsNeedingCollection || 0}</div><div class="sh-kpi-sub">of ${s.totalBins || 0} tracked bins</div></div>
        <div class="sh-kpi-card"><div class="sh-kpi-label">Segregation Compliance</div><div class="sh-kpi-value" style="color:#38bdf8;">${s.segregationComplianceRate || 100}%</div><div class="sh-kpi-sub">Hospital BMW standard</div></div>
      `;
    } catch (_) {}
  }

  async function loadWards() {
    try {
      const wards = (await window.SH.apiFetch('/api/wards')).data || [];
      const opts = wards.map(w => `<option value="${w.wardId}">${window.SH.escapeHtml(w.name)}</option>`).join('');
      document.getElementById('wlog-ward').innerHTML = opts;
      document.getElementById('wbin-ward').innerHTML = '<option value="">— Select Ward —</option>' + opts;
    } catch (_) {}
  }

  async function loadBins() {
    try {
      const bins = (await window.SH.apiFetch('/api/waste/bins')).data || [];
      document.getElementById('wlog-bin').innerHTML = '<option value="">— Ad-hoc / Manual Container —</option>' +
        bins.map(b => `<option value="${b.binId}">${window.SH.escapeHtml(b.binCode)} (${b.fillPercentage}%)</option>`).join('');
      document.getElementById('waste-bins-grid').innerHTML = bins.map(b => `
        <div class="sh-kpi-card">
          <div style="display:flex;justify-content:space-between;align-items:center;">
            <strong style="font-family:'JetBrains Mono',monospace;color:#38bdf8;">${window.SH.escapeHtml(b.binCode)}</strong>
            <span class="${window.SH.badgeClassFor(b.status)}">${b.status}</span>
          </div>
          <div style="margin:0.4rem 0;font-size:0.86rem;font-weight:600;">${window.SH.escapeHtml(b.binName)}</div>
          <div style="font-size:0.75rem;color:#94a3b8;margin-bottom:0.5rem;">${window.SH.escapeHtml(b.wardName || b.locationName || '')} • ${b.wasteCategory}</div>
          <div class="sh-progress-track"><div class="sh-progress-fill" style="width:${b.fillPercentage}%;background:${b.fillPercentage >= 80 ? '#ef4444' : '#10b981'};"></div></div>
          <div style="display:flex;justify-content:space-between;font-size:0.75rem;margin-top:0.35rem;color:#cbd5e1;">
            <span>${b.currentWeightKg} / ${b.capacityKg} kg</span>
            <span>${b.fillPercentage}%</span>
          </div>
        </div>
      `).join('');
    } catch (_) {}
  }

  async function loadLogs() {
    try {
      const logs = (await window.SH.apiFetch('/api/waste/logs')).data || [];
      document.getElementById('waste-logs-body').innerHTML = logs.length ? logs.map(l => `
        <tr>
          <td style="font-family:'JetBrains Mono',monospace;color:#38bdf8;font-weight:700;">${window.SH.escapeHtml(l.manifestNumber || ('WL-' + l.wasteLogId))}<br><small style="color:#94a3b8;">${window.SH.escapeHtml(l.containerBarcodeOrRfid)}</small></td>
          <td>${window.SH.escapeHtml(l.wardName || '—')}<br><small style="color:#94a3b8;">${window.SH.escapeHtml(l.wasteBinCode || 'Manual Tag')}</small></td>
          <td><span class="sh-badge sh-badge-warn">${l.wasteCategory}</span></td>
          <td style="font-family:'JetBrains Mono',monospace;"><strong>${l.weightKg} kg</strong> (${l.fillPercentage}%)</td>
          <td>${window.SH.escapeHtml(l.disposalDestination)}</td>
          <td>${window.SH.escapeHtml(l.responsibleStaffName || '—')}</td>
          <td><span class="${window.SH.badgeClassFor(l.workflowStatus)}">${l.workflowStatus}</span></td>
          <td>
            <div style="display:flex;gap:0.35rem;flex-wrap:wrap;">
              ${l.workflowStatus === 'GENERATED' ? `<button class="sh-btn sh-btn-secondary" onclick="window.__wasteStep(${l.wasteLogId}, 'segregate')">Verify Seg</button>` : ''}
              ${l.workflowStatus !== 'COLLECTED' && l.workflowStatus !== 'DISPOSED' ? `<button class="sh-btn sh-btn-warning" onclick="window.__wasteStep(${l.wasteLogId}, 'collect')">Collect</button>` : ''}
              ${l.workflowStatus !== 'DISPOSED' ? `<button class="sh-btn sh-btn-success" onclick="window.__wasteStep(${l.wasteLogId}, 'dispose')">Dispose</button>` : ''}
            </div>
          </td>
        </tr>
      `).join('') : '<tr><td colspan="8" class="sh-empty">No waste manifests logged.</td></tr>';
    } catch (_) {}
  }

  window.__wasteStep = async (id, step) => {
    try {
      await window.SH.apiFetch('/api/waste/logs/' + id + '/' + step, { method: 'PATCH', body: {} });
      window.SH.toast('Manifest transitioned: ' + step.toUpperCase(), 'success');
      await Promise.all([loadStats(), loadBins(), loadLogs()]);
    } catch (err) { window.SH.toast(err.message, 'error'); }
  };

  async function loadCategories() {
    try {
      const cats = (await window.SH.apiFetch('/api/waste/categories')).data || [];
      document.getElementById('waste-cats-body').innerHTML = cats.map(c => `
        <tr>
          <td style="font-family:'JetBrains Mono',monospace;font-weight:700;">${window.SH.escapeHtml(c.categoryCode)}</td>
          <td>${window.SH.escapeHtml(c.displayName)}</td>
          <td><span class="sh-badge" style="background:${c.colorHex || '#f59e0b'}33;color:#f8fafc;border:1px solid ${c.colorHex || '#f59e0b'};">${window.SH.escapeHtml(c.bagColor)}</span></td>
          <td>${window.SH.escapeHtml(c.complianceStandard || '—')}</td>
          <td>${c.maxRetentionHours}h</td>
          <td>${window.SH.escapeHtml(c.disposalMethod)}</td>
          <td><small style="color:#cbd5e1;">${window.SH.escapeHtml(c.segregationInstructions || '—')}</small></td>
        </tr>
      `).join('');
    } catch (_) {}
  }

  document.addEventListener('DOMContentLoaded', init);
})();
