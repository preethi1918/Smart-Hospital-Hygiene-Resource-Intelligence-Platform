(function () {
  let items = [];

  async function init() {
    if (!window.SH.ensureAuthOrRedirect()) return;
    bindEvents();
    await reloadAll();
  }

  async function reloadAll() {
    await Promise.all([loadStats(), loadItems(), loadExpiring(), loadTransactions()]);
  }

  function bindEvents() {
    document.querySelectorAll('.sh-tab-btn').forEach(btn => {
      btn.addEventListener('click', () => {
        document.querySelectorAll('.sh-tab-btn').forEach(b => b.classList.remove('active'));
        btn.classList.add('active');
        ['stock', 'expiring', 'transactions'].forEach(t => {
          document.getElementById('tab-' + t).style.display = t === btn.dataset.tab ? 'block' : 'none';
        });
      });
    });

    document.getElementById('btn-inv-refresh').addEventListener('click', reloadAll);
    document.getElementById('inv-search').addEventListener('input', renderItems);
    document.getElementById('inv-status-filter').addEventListener('change', renderItems);

    document.getElementById('btn-open-inv-create').addEventListener('click', () => {
      document.getElementById('inv-create-modal').style.display = 'flex';
    });
    document.getElementById('btn-close-inv-modal').addEventListener('click', () => {
      document.getElementById('inv-create-modal').style.display = 'none';
    });
    document.getElementById('btn-close-move-modal').addEventListener('click', () => {
      document.getElementById('inv-move-modal').style.display = 'none';
    });

    document.getElementById('inv-create-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      try {
        await window.SH.apiFetch('/api/inventory', {
          method: 'POST',
          body: {
            itemCode: document.getElementById('inv-code').value.trim(),
            itemName: document.getElementById('inv-name').value.trim(),
            category: document.getElementById('inv-cat').value,
            currentStock: Number(document.getElementById('inv-stock').value),
            minimumThreshold: Number(document.getElementById('inv-min').value),
            unitOfMeasure: document.getElementById('inv-uom').value.trim(),
            supplierName: document.getElementById('inv-supplier').value.trim() || null,
            supplierContact: document.getElementById('inv-contact').value.trim() || null,
            batchNumber: document.getElementById('inv-batch').value.trim() || null,
            expiryDate: document.getElementById('inv-expiry').value || null
          }
        });
        document.getElementById('inv-create-modal').style.display = 'none';
        e.target.reset();
        window.SH.toast('Inventory SKU registered', 'success');
        await reloadAll();
      } catch (err) { window.SH.toast(err.message, 'error'); }
    });

    document.getElementById('inv-move-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      const id = document.getElementById('move-item-id').value;
      const mode = document.getElementById('move-mode').value;
      try {
        await window.SH.apiFetch('/api/inventory/' + id + '/' + mode, {
          method: 'POST',
          body: {
            quantity: Number(document.getElementById('move-qty').value),
            referenceCode: document.getElementById('move-ref').value.trim() || null,
            notes: document.getElementById('move-notes').value.trim() || null
          }
        });
        document.getElementById('inv-move-modal').style.display = 'none';
        window.SH.toast('Stock movement recorded in transaction ledger', 'success');
        await reloadAll();
      } catch (err) { window.SH.toast(err.message, 'error'); }
    });
  }

  async function loadStats() {
    try {
      const s = (await window.SH.apiFetch('/api/inventory/stats')).data || {};
      document.getElementById('inv-kpis').innerHTML = `
        <div class="sh-kpi-card"><div class="sh-kpi-label">Active SKUs</div><div class="sh-kpi-value">${s.totalSkus || 0}</div><div class="sh-kpi-sub">${s.adequateCount || 0} adequate</div></div>
        <div class="sh-kpi-card"><div class="sh-kpi-label">Total Stock Units</div><div class="sh-kpi-value" style="color:#38bdf8;">${s.totalUnitsInStock || 0}</div><div class="sh-kpi-sub">${s.totalTransactions || 0} ledger movements</div></div>
        <div class="sh-kpi-card"><div class="sh-kpi-label">Low / Critical Stock</div><div class="sh-kpi-value" style="color:#f87171;">${(s.lowStockCount || 0) + (s.criticalDepletedCount || 0)}</div><div class="sh-kpi-sub">${s.criticalDepletedCount || 0} critical depleted</div></div>
        <div class="sh-kpi-card"><div class="sh-kpi-label">Expiring (&le; 30d)</div><div class="sh-kpi-value" style="color:#fbbf24;">${s.expiringWithin30Days || 0}</div><div class="sh-kpi-sub">Batch rotation alerts</div></div>
      `;
    } catch (_) {}
  }

  async function loadItems() {
    try {
      items = (await window.SH.apiFetch('/api/inventory')).data || [];
      renderItems();
    } catch (err) {
      document.getElementById('inv-items-body').innerHTML = `<tr><td colspan="9" class="sh-empty">${window.SH.escapeHtml(err.message)}</td></tr>`;
    }
  }

  function renderItems() {
    const q = document.getElementById('inv-search').value.trim().toLowerCase();
    const st = document.getElementById('inv-status-filter').value;
    const rows = items.filter(i =>
      (!st || i.status === st) &&
      (!q || (i.itemCode + ' ' + i.itemName + ' ' + (i.supplierName || '') + ' ' + (i.batchNumber || '')).toLowerCase().includes(q))
    );
    document.getElementById('inv-items-body').innerHTML = rows.length ? rows.map(i => `
      <tr>
        <td style="font-family:'JetBrains Mono',monospace;font-weight:700;color:#38bdf8;">${window.SH.escapeHtml(i.itemCode)}</td>
        <td><strong>${window.SH.escapeHtml(i.itemName)}</strong><br><small style="color:#94a3b8;">Batch: ${window.SH.escapeHtml(i.batchNumber || '—')}</small></td>
        <td><span class="sh-badge sh-badge-muted">${i.category}</span></td>
        <td>${window.SH.escapeHtml(i.wardName || i.locationName || 'Central Depot')}</td>
        <td style="font-family:'JetBrains Mono',monospace;"><strong>${i.currentStock}</strong> ${window.SH.escapeHtml(i.unitOfMeasure)} <small style="color:#94a3b8;">(min ${i.minimumThreshold})</small></td>
        <td>${i.expiryDate || '—'}${i.expired ? ' <span class="sh-badge sh-badge-danger">EXPIRED</span>' : (i.expiringSoon ? ' <span class="sh-badge sh-badge-warn">SOON</span>' : '')}</td>
        <td>${window.SH.escapeHtml(i.supplierName || '—')}<br><small style="color:#94a3b8;">${window.SH.escapeHtml(i.supplierContact || '')}</small></td>
        <td><span class="${window.SH.badgeClassFor(i.status)}">${i.status}</span></td>
        <td>
          <div style="display:flex;gap:0.35rem;flex-wrap:wrap;">
            <button class="sh-btn sh-btn-success" onclick="window.__openInvMove(${i.itemId}, 'stock-in', '${window.SH.escapeHtml(i.itemCode)}')">+ In</button>
            <button class="sh-btn sh-btn-warning" onclick="window.__openInvMove(${i.itemId}, 'stock-out', '${window.SH.escapeHtml(i.itemCode)}')">- Out</button>
            ${i.status === 'LOW_STOCK' || i.status === 'CRITICAL_DEPLETED' ? `<button class="sh-btn sh-btn-secondary" onclick="window.__markReorder(${i.itemId})">Reorder</button>` : ''}
          </div>
        </td>
      </tr>
    `).join('') : '<tr><td colspan="9" class="sh-empty">No inventory items found.</td></tr>';
  }

  window.__openInvMove = (id, mode, code) => {
    document.getElementById('move-item-id').value = id;
    document.getElementById('move-mode').value = mode;
    document.getElementById('inv-move-title').textContent = (mode === 'stock-in' ? 'Stock-In Receipt: ' : 'Stock-Out Issue: ') + code;
    document.getElementById('inv-move-modal').style.display = 'flex';
  };

  window.__markReorder = async (id) => {
    try {
      await window.SH.apiFetch('/api/inventory/' + id + '/reorder', { method: 'PATCH' });
      window.SH.toast('Marked REORDER_PLACED', 'info');
      await reloadAll();
    } catch (err) { window.SH.toast(err.message, 'error'); }
  };

  async function loadExpiring() {
    try {
      const rows = (await window.SH.apiFetch('/api/inventory/alerts/expiring?days=45')).data || [];
      document.getElementById('inv-expiring-body').innerHTML = rows.length ? rows.map(i => `
        <tr>
          <td style="font-family:'JetBrains Mono',monospace;">${window.SH.escapeHtml(i.itemCode)}</td>
          <td>${window.SH.escapeHtml(i.itemName)}</td>
          <td>${window.SH.escapeHtml(i.batchNumber || '—')}</td>
          <td>${i.currentStock} ${window.SH.escapeHtml(i.unitOfMeasure)}</td>
          <td style="font-weight:700;color:#fbbf24;">${i.expiryDate}</td>
          <td>${window.SH.escapeHtml(i.supplierName || '—')} (${window.SH.escapeHtml(i.supplierContact || '—')})</td>
          <td><span class="sh-badge ${i.expired ? 'sh-badge-danger' : 'sh-badge-warn'}">${i.expired ? 'EXPIRED' : 'EXPIRING SOON'}</span></td>
        </tr>
      `).join('') : '<tr><td colspan="7" class="sh-empty">No items expiring within 45 days.</td></tr>';
    } catch (_) {}
  }

  async function loadTransactions() {
    try {
      const rows = (await window.SH.apiFetch('/api/inventory/transactions')).data || [];
      document.getElementById('inv-tx-body').innerHTML = rows.length ? rows.map(tx => `
        <tr>
          <td>${window.SH.formatDateTime(tx.transactionAt)}</td>
          <td style="font-family:'JetBrains Mono',monospace;color:#38bdf8;">${window.SH.escapeHtml(tx.itemCode)}</td>
          <td><span class="${window.SH.badgeClassFor(tx.transactionType)}">${tx.transactionType}</span></td>
          <td style="font-family:'JetBrains Mono',monospace;font-weight:700;color:${tx.quantityChange >= 0 ? '#34d399' : '#f87171'};">${tx.quantityChange >= 0 ? '+' + tx.quantityChange : tx.quantityChange}</td>
          <td style="font-family:'JetBrains Mono',monospace;">${tx.stockBefore} → ${tx.stockAfter}</td>
          <td>${window.SH.escapeHtml(tx.referenceCode || '—')}</td>
          <td>${window.SH.escapeHtml(tx.performedByName || '—')}</td>
          <td>${window.SH.escapeHtml(tx.notes || '—')}</td>
        </tr>
      `).join('') : '<tr><td colspan="8" class="sh-empty">No inventory transactions recorded yet.</td></tr>';
    } catch (_) {}
  }

  document.addEventListener('DOMContentLoaded', init);
})();
