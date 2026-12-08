(function () {
  async function init() {
    if (!window.SH.ensureAuthOrRedirect()) return;
    document.getElementById('btn-save-settings').addEventListener('click', saveSettings);
    await loadSettings();
  }

  async function loadSettings() {
    try {
      const rows = (await window.SH.apiFetch('/api/settings')).data || [];
      document.getElementById('settings-list').innerHTML = rows.length ? rows.map(s => `
        <div style="display:grid;grid-template-columns:1.3fr 1fr;gap:1rem;align-items:center;padding:0.85rem 0;border-bottom:1px solid rgba(148,163,184,0.12);">
          <div>
            <div style="display:flex;align-items:center;gap:0.5rem;">
              <span class="sh-badge sh-badge-info">${window.SH.escapeHtml(s.category)}</span>
              <strong style="font-family:'JetBrains Mono',monospace;color:#f8fafc;font-size:0.86rem;">${window.SH.escapeHtml(s.settingKey)}</strong>
            </div>
            <div style="font-size:0.78rem;color:#94a3b8;margin-top:0.25rem;">${window.SH.escapeHtml(s.description || '')}</div>
          </div>
          <div>
            <input class="sh-input setting-input" style="width:100%;" data-key="${window.SH.escapeHtml(s.settingKey)}" value="${window.SH.escapeHtml(s.settingValue)}">
          </div>
        </div>
      `).join('') : '<div class="sh-empty">No system settings configured.</div>';
    } catch (err) {
      window.SH.toast(err.message, 'error');
    }
  }

  async function saveSettings() {
    const updates = {};
    document.querySelectorAll('.setting-input').forEach(inp => {
      updates[inp.dataset.key] = inp.value;
    });
    try {
      await window.SH.apiFetch('/api/settings', { method: 'PUT', body: updates });
      window.SH.toast('Hospital platform configuration saved & audited', 'success');
      await loadSettings();
    } catch (err) {
      window.SH.toast(err.message, 'error');
    }
  }

  document.addEventListener('DOMContentLoaded', init);
})();
