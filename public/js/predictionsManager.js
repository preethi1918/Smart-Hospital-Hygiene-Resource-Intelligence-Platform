(function () {
  async function init() {
    if (!window.SH.ensureAuthOrRedirect()) return;
    document.getElementById('btn-ml-predict').addEventListener('click', runInference);
    document.getElementById('btn-ml-retrain').addEventListener('click', retrainModels);
    await Promise.all([loadMetrics(), loadHistory()]);
    await runInference();
  }

  async function loadMetrics() {
    try {
      const m = (await window.SH.apiFetch('/api/predictions/metrics')).data || {};
      const badge = document.getElementById('ml-status-badge');
      badge.textContent = m.mlServiceOnline ? 'ML SERVICE: ONLINE' : 'ML SERVICE: OFFLINE (CACHED METRICS)';
      badge.className = m.mlServiceOnline ? 'sh-badge sh-badge-ok' : 'sh-badge sh-badge-warn';

      const models = m.models || {};
      const entries = Object.entries(models);
      document.getElementById('ml-metrics-grid').innerHTML = entries.length ? entries.map(([name, info]) => {
        const primaryMetric = info.r2 != null ? `R² = ${info.r2} | MAE = ${info.mae}`
          : (info.accuracy != null ? `Acc = ${(info.accuracy * 100).toFixed(1)}% | F1 = ${info.f1_weighted}`
          : `Outlier Rate = ${(info.detected_outlier_rate * 100).toFixed(1)}%`);
        return `
          <div class="sh-kpi-card">
            <div class="sh-kpi-label">${window.SH.escapeHtml(name.replace(/_/g, ' '))}</div>
            <div class="sh-kpi-value" style="font-size:1.15rem;color:#38bdf8;">${window.SH.escapeHtml(info.algorithm || 'Scikit-learn')}</div>
            <div class="sh-kpi-sub">${primaryMetric} (${info.dataset_rows || 0} rows)</div>
          </div>
        `;
      }).join('') : '<div class="sh-empty">No model metrics found.</div>';
    } catch (_) {}
  }

  async function retrainModels() {
    const btn = document.getElementById('btn-ml-retrain');
    btn.disabled = true;
    try {
      const res = await window.SH.apiFetch('/api/predictions/retrain', { method: 'POST' });
      if (res.data?.status === 'OFFLINE') {
        window.SH.toast(res.data.message, 'warning');
      } else {
        window.SH.toast('Scikit-learn models retrained & evaluated', 'success');
        await loadMetrics();
        await runInference();
      }
    } catch (err) { window.SH.toast(err.message, 'error'); }
    finally { btn.disabled = false; }
  }

  async function runInference() {
    const btn = document.getElementById('btn-ml-predict');
    btn.disabled = true;
    try {
      const d = (await window.SH.apiFetch('/api/predictions/generate', { method: 'POST' })).data || {};
      const badge = document.getElementById('ml-status-badge');
      const online = d.mlServiceStatus === 'ONLINE';
      badge.textContent = online ? 'ML SERVICE: ONLINE' : 'ML SERVICE: OFFLINE';
      badge.className = online ? 'sh-badge sh-badge-ok' : 'sh-badge sh-badge-danger';

      const warn = document.getElementById('ml-warning-banner');
      if (d.sufficiencyWarnings && d.sufficiencyWarnings.length) {
        warn.style.display = 'block';
        warn.innerHTML = '<strong>⚠️ Data & Service Advisory:</strong><ul style="margin:0.4rem 0 0 1.2rem;color:#fde68a;">'
          + d.sufficiencyWarnings.map(w => `<li>${window.SH.escapeHtml(w)}</li>`).join('') + '</ul>';
      } else {
        warn.style.display = 'none';
      }

      if (!online) {
        document.getElementById('ml-recs-list').innerHTML = '<div class="sh-empty">Start the Python FastAPI service (`uvicorn app:app --port 8000` inside `ml/`) to run live inference. Stored historical predictions remain visible below.</div>';
        return;
      }

      renderPredictions(d);
      await loadHistory();
    } catch (err) {
      window.SH.toast(err.message, 'error');
    } finally {
      btn.disabled = false;
    }
  }

  function renderPredictions(d) {
    const recs = d.optimizationRecommendations || [];
    document.getElementById('ml-recs-list').innerHTML = recs.map(r => `
      <div style="padding:0.75rem;border-bottom:1px solid rgba(148,163,184,0.12);">
        <div style="display:flex;justify-content:space-between;align-items:center;">
          <strong style="color:#f8fafc;">${window.SH.escapeHtml(r.action)}</strong>
          <span class="${window.SH.badgeClassFor(r.priority)}">${r.priority}</span>
        </div>
        <div style="font-size:0.78rem;color:#94a3b8;margin-top:0.25rem;">${window.SH.escapeHtml(r.domain)} • ${window.SH.escapeHtml(r.target)} — ${window.SH.escapeHtml(r.rationale)}</div>
      </div>
    `).join('');

    const ld = d.linenDemandForecast || {};
    const an = d.consumptionAnomalyAnalysis || {};
    document.getElementById('ml-linen-anomaly-box').innerHTML = `
      <div class="sh-kpi-card" style="margin-bottom:0.85rem;">
        <div class="sh-kpi-label">48-Hour Linen Demand Forecast (RandomForestRegressor)</div>
        <div class="sh-kpi-value" style="color:#38bdf8;">${ld.insufficientData ? 'INSUFFICIENT DATA' : ld.predictedDemand48h + ' sets'}</div>
        <div class="sh-kpi-sub">${window.SH.escapeHtml(ld.explanation || '')}</div>
      </div>
      <div class="sh-kpi-card">
        <div class="sh-kpi-label">Resource Consumption Anomaly Detector (IsolationForest)</div>
        <div class="sh-kpi-value" style="font-size:1.15rem;color:${an.anomalyDetected ? '#f87171' : '#34d399'};">${window.SH.escapeHtml(an.status || 'UNKNOWN')}</div>
        <div class="sh-kpi-sub">${window.SH.escapeHtml(an.explanation || '')}</div>
      </div>
    `;

    const cwMap = new Map((d.cleaningWorkloadForecasts || []).map(x => [x.wardId, x]));
    const whList = d.wardHygieneDeteriorationRisks || [];
    document.getElementById('ml-ward-body').innerHTML = whList.map(w => {
      const cw = cwMap.get(w.wardId) || {};
      return `
        <tr>
          <td><strong>${window.SH.escapeHtml(w.wardName)}</strong></td>
          <td style="font-family:'JetBrains Mono',monospace;color:#38bdf8;font-weight:700;">${cw.predictedTasksNext24h ?? '—'} tasks</td>
          <td><span class="${window.SH.badgeClassFor(w.riskLabel)}">${w.riskLabel}</span></td>
          <td><small style="color:#cbd5e1;">${window.SH.escapeHtml(w.explanation || cw.explanation || '')}</small></td>
        </tr>
      `;
    }).join('');

    document.getElementById('ml-equip-body').innerHTML = (d.equipmentMaintenanceRisks || []).map(e => `
      <tr>
        <td><strong>${window.SH.escapeHtml(e.equipmentCode)}</strong><br><small style="color:#94a3b8;">${window.SH.escapeHtml(e.equipmentName)}</small></td>
        <td style="font-family:'JetBrains Mono',monospace;font-weight:700;">${Math.round((e.failureRiskProbability || 0) * 100)}%</td>
        <td><span class="${window.SH.badgeClassFor(e.riskTier)}">${e.riskTier}</span></td>
        <td>${e.recurringMaintenanceLikely ? '<span class="sh-badge sh-badge-warn">YES</span>' : 'NO'}</td>
        <td><small>${window.SH.escapeHtml(e.explanation || '')}</small></td>
      </tr>
    `).join('');

    document.getElementById('ml-inv-body').innerHTML = (d.inventoryDepletionForecasts || []).map(i => `
      <tr>
        <td><strong>${window.SH.escapeHtml(i.itemCode)}</strong> — ${window.SH.escapeHtml(i.itemName)}</td>
        <td>${i.currentStock} <small style="color:#94a3b8;">(min ${i.minimumThreshold})</small></td>
        <td>${i.estimatedDailyUsage}/day</td>
        <td style="font-family:'JetBrains Mono',monospace;font-weight:700;color:${i.predictedDaysUntilStockout <= 5 ? '#f87171' : '#38bdf8'};">${i.predictedDaysUntilStockout} days</td>
        <td style="font-family:'JetBrains Mono',monospace;">+${i.recommendedReorderQty} units</td>
        <td><span class="${window.SH.badgeClassFor(i.urgency)}">${i.urgency}</span></td>
      </tr>
    `).join('');
  }

  async function loadHistory() {
    try {
      const rows = (await window.SH.apiFetch('/api/predictions/history')).data || [];
      document.getElementById('ml-history-body').innerHTML = rows.length ? rows.map(r => `
        <tr>
          <td>${window.SH.formatDateTime(r.generatedAt)}</td>
          <td><span class="sh-badge sh-badge-info">${window.SH.escapeHtml(r.predictionType)}</span></td>
          <td>${window.SH.escapeHtml(r.targetScope)}</td>
          <td><small>${window.SH.escapeHtml(r.modelName)}</small></td>
          <td><strong>${window.SH.escapeHtml(r.predictedLabel || String(r.predictedValue || '—'))}</strong></td>
          <td style="font-family:'JetBrains Mono',monospace;">${r.confidenceScore != null ? (Number(r.confidenceScore) * 100).toFixed(1) + '%' : '—'}</td>
          <td><small style="color:#cbd5e1;">${window.SH.escapeHtml(r.explanation || '—')}</small></td>
        </tr>
      `).join('') : '<tr><td colspan="7" class="sh-empty">No persisted prediction history yet.</td></tr>';
    } catch (_) {}
  }

  document.addEventListener('DOMContentLoaded', init);
})();
