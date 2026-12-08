/**
 * ============================================================================
 * SMART HOSPITAL HYGIENE & RESOURCE INTELLIGENCE PLATFORM
 * Medical Equipment & Maintenance Intelligence Manager
 * 
 * Features:
 * - Real-time Equipment Fleet Tracking across 16 Clinical Categories
 * - Preventive & Corrective Maintenance Logging & Scheduling
 * - Automated Maintenance-Due Detection & Flagging
 * - Clinical Asset QR Sticker Preview, Printing & Download
 * - Audit Trail & Service History Timeline
 * - Multi-criteria Filter & Instant Full-Text Search
 * ============================================================================
 */

class HospitalEquipmentManager {
  constructor(containerId = 'equipment-management-container') {
    this.containerId = containerId;
    this.container = document.getElementById(containerId);
    
    // API & Auth configuration (use relative /api on Express gateway or any deployed origin)
    this.apiBaseUrl = (window.location.protocol === 'file:' || ['5500', '5501', '5173', '4173'].includes(window.location.port))
      ? 'http://localhost:8080/api'
      : '/api';
    this.jwtTokenKey = 'sh_jwt_token';
    this.currentUserKey = 'sh_current_user';
    this.token = localStorage.getItem(this.jwtTokenKey) || '';
    this.currentUser = JSON.parse(localStorage.getItem(this.currentUserKey) || '{}');

    // State
    this.equipmentList = [];
    this.stats = {
      totalEquipment: 0,
      availableCount: 0,
      inUseCount: 0,
      maintenanceCount: 0,
      damagedCount: 0,
      retiredCount: 0,
      overdueMaintenanceCount: 0,
      categoryCounts: {}
    };
    this.wards = [];
    this.rooms = [];
    this.filters = {
      keyword: '',
      category: '',
      status: '',
      condition: '',
      maintenanceDueOnly: false
    };
    this.viewMode = 'GRID'; // 'GRID' | 'TABLE'
    this.loading = false;
    this.searchDebounceTimer = null;

    // Categories metadata with icons & colors (aligned 1:1 with EquipmentCategory enum)
    this.categoriesMeta = {
      VENTILATOR: { label: 'Mechanical Ventilator', icon: '🫁', color: '#38bdf8' },
      INFUSION_PUMP: { label: 'Infusion Pump', icon: '💉', color: '#818cf8' },
      UVC_DISINFECTION_ROBOT: { label: 'UV-C Disinfection Robot', icon: '☀️', color: '#c084fc' },
      HEPA_MOBILE_FILTER: { label: 'Mobile HEPA Filter', icon: '🌬️', color: '#22d3ee' },
      PATIENT_MONITOR: { label: 'Vital Signs Monitor', icon: '📈', color: '#34d399' },
      DEFIBRILLATOR: { label: 'Defibrillator (AED)', icon: '⚡', color: '#f87171' },
      SURGICAL_CAUTERY: { label: 'Surgical Cautery Unit', icon: '🔬', color: '#fb923c' },
      AUTOCLAVE: { label: 'Steam Autoclave Sterilizer', icon: '♨️', color: '#10b981' },
      ECG_MACHINE: { label: '12-Lead ECG Machine', icon: '💓', color: '#fb7185' },
      ANESTHESIA_MACHINE: { label: 'Anesthesia Workstation', icon: '🧪', color: '#c084fc' },
      DIALYSIS_MACHINE: { label: 'Dialysis System', icon: '🩸', color: '#f43f5e' },
      SUCTION_MACHINE: { label: 'Surgical Suction Unit', icon: '🌪️', color: '#60a5fa' },
      NEBULIZER: { label: 'Clinical Nebulizer', icon: '💨', color: '#2dd4bf' },
      PORTABLE_XRAY: { label: 'Portable Digital X-Ray', icon: '☢️', color: '#fbbf24' },
      WHEELCHAIR: { label: 'Hospital Wheelchair', icon: '♿', color: '#94a3b8' },
      STRETCHER: { label: 'Emergency Stretcher', icon: '🛏️', color: '#a3e635' },
      SYRINGE_PUMP: { label: 'Precision Syringe Pump', icon: '🩹', color: '#a855f7' },
      OXYGEN_CONCENTRATOR: { label: 'Oxygen Concentrator', icon: '🫧', color: '#06b6d4' },
      FEEDING_PUMP: { label: 'Enteral Feeding Pump', icon: '🍼', color: '#e879f9' },
      BP_MONITOR: { label: 'BP Monitor', icon: '🩺', color: '#38bdf8' },
      PULSE_OXIMETER: { label: 'Pulse Oximeter', icon: '🫀', color: '#f43f5e' },
      OTHER: { label: 'Medical Equipment', icon: '🩺', color: '#94a3b8' }
    };

    this.init();
  }

  async init() {
    if (!this.container) {
      console.error(`HospitalEquipmentManager: Container #${this.containerId} not found.`);
      return;
    }

    this.renderSkeleton();
    await this.ensureAuthenticated();
    await Promise.all([
      this.loadWardsAndRooms(),
      this.loadStats(),
      this.loadEquipment()
    ]);
  }

  // ==========================================================================
  // AUTHENTICATION & API UTILITIES
  // ==========================================================================

  async ensureAuthenticated() {
    if (this.token) return true;

    try {
      const response = await fetch(`${this.apiBaseUrl}/auth/login`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ email: 'admin@hospital.com', password: 'Admin@123456' })
      });

      if (!response.ok) throw new Error(`Auth failed with HTTP ${response.status}`);
      const json = await response.json();
      if (json.data && json.data.token) {
        this.token = json.data.token;
        this.currentUser = json.data.user || { name: 'Admin Administrator', role: 'ADMIN' };
        localStorage.setItem(this.jwtTokenKey, this.token);
        localStorage.setItem(this.currentUserKey, JSON.stringify(this.currentUser));
        return true;
      }
    } catch (err) {
      console.warn('Auto-auth warning:', err);
    }
    return false;
  }

  getHeaders() {
    const headers = {
      'Accept': 'application/json',
      'Content-Type': 'application/json'
    };
    if (this.token) {
      headers['Authorization'] = `Bearer ${this.token}`;
    }
    return headers;
  }

  // ==========================================================================
  // DATA FETCHING
  // ==========================================================================

  async loadWardsAndRooms() {
    try {
      const [wardsRes, roomsRes] = await Promise.all([
        fetch(`${this.apiBaseUrl}/wards`, { headers: this.getHeaders() }),
        fetch(`${this.apiBaseUrl}/rooms`, { headers: this.getHeaders() })
      ]);

      if (wardsRes.ok) {
        const data = await wardsRes.json();
        this.wards = data.data || [];
      }
      if (roomsRes.ok) {
        const data = await roomsRes.json();
        this.rooms = data.data || [];
      }
    } catch (err) {
      console.warn('Could not preload wards/rooms:', err);
    }
  }

  async loadStats() {
    try {
      const res = await fetch(`${this.apiBaseUrl}/equipment/stats`, {
        headers: this.getHeaders()
      });
      if (res.ok) {
        const json = await res.json();
        if (json.data) {
          this.stats = json.data;
          this.updateKpiDisplay();
        }
      }
    } catch (err) {
      console.error('Failed to load equipment stats:', err);
    }
  }

  async loadEquipment() {
    this.loading = true;
    this.updateLoadingIndicator(true);

    try {
      const queryParams = new URLSearchParams();
      if (this.filters.keyword) queryParams.set('keyword', this.filters.keyword.trim());
      if (this.filters.category) queryParams.set('category', this.filters.category);
      if (this.filters.status) queryParams.set('status', this.filters.status);
      if (this.filters.condition) queryParams.set('condition', this.filters.condition);
      if (this.filters.maintenanceDueOnly) queryParams.set('maintenanceDue', 'true');

      const url = `${this.apiBaseUrl}/equipment${queryParams.toString() ? '?' + queryParams.toString() : ''}`;
      const res = await fetch(url, { headers: this.getHeaders() });

      if (!res.ok) {
        if (res.status === 401 || res.status === 403) {
          // Retry auth once
          this.token = '';
          await this.ensureAuthenticated();
          return this.loadEquipment();
        }
        throw new Error(`Failed to load equipment (HTTP ${res.status})`);
      }

      const json = await res.json();
      this.equipmentList = json.data || [];
      this.renderContentArea();
    } catch (err) {
      console.error('Error fetching equipment:', err);
      this.showToast(err.message || 'Error loading equipment catalog', 'error');
      this.renderContentArea();
    } finally {
      this.loading = false;
      this.updateLoadingIndicator(false);
    }
  }

  async detectAndFlagOverdue() {
    try {
      this.showToast('Scanning fleet for overdue preventive maintenance...', 'info');
      const res = await fetch(`${this.apiBaseUrl}/equipment/detect-maintenance-due`, {
        method: 'POST',
        headers: this.getHeaders()
      });

      if (!res.ok) throw new Error('Failed to run maintenance scan');
      const json = await res.json();
      const flagged = json.data || [];

      if (flagged.length > 0) {
        this.showToast(`Auto-scan complete: ${flagged.length} equipment unit(s) flagged for maintenance.`, 'warning');
      } else {
        this.showToast('Auto-scan complete: All scheduled equipment units are currently up to date.', 'success');
      }

      await Promise.all([this.loadStats(), this.loadEquipment()]);
    } catch (err) {
      console.error('Maintenance scan error:', err);
      this.showToast(err.message || 'Scan failed', 'error');
    }
  }

  // ==========================================================================
  // RENDERING ARCHITECTURE
  // ==========================================================================

  renderSkeleton() {
    this.container.innerHTML = `
      <div class="eq-container">
        <!-- KPI Metrics Grid -->
        <div class="eq-metrics-grid" id="eq-kpi-grid">
          ${this.renderKpiCards()}
        </div>

        <!-- Filter & Actions Toolbar -->
        <div class="eq-toolbar-card">
          <div class="eq-toolbar-top">
            <div class="eq-search-wrapper">
              <svg class="eq-search-icon" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                <circle cx="11" cy="11" r="8"></circle>
                <line x1="21" y1="21" x2="16.65" y2="16.65"></line>
              </svg>
              <input type="text" id="eq-search-input" class="eq-search-input" placeholder="Search by name, serial no, code, QR tag, or manufacturer..." value="${this.escapeHtml(this.filters.keyword)}">
              <button id="eq-search-clear" class="eq-search-clear" title="Clear Search">✕</button>
            </div>

            <div class="eq-actions-cluster">
              <button id="btn-toggle-view" class="eq-btn-sm" title="Toggle Grid / Table View">
                <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                  <rect x="3" y="3" width="7" height="7"></rect>
                  <rect x="14" y="3" width="7" height="7"></rect>
                  <rect x="14" y="14" width="7" height="7"></rect>
                  <rect x="3" y="14" width="7" height="7"></rect>
                </svg>
                <span id="view-mode-label">Table View</span>
              </button>

              <button id="btn-run-maintenance-scan" class="eq-btn-sm eq-btn-maint" title="Run Automated Maintenance-Due Detector">
                <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                  <path d="M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94l-3.76 3.76z"></path>
                </svg>
                Scan Overdue
              </button>

              <button id="btn-view-audit-history" class="eq-btn-sm" title="View Fleet-Wide Audit Log">
                <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                  <circle cx="12" cy="12" r="10"></circle>
                  <polyline points="12 6 12 12 16 14"></polyline>
                </svg>
                Fleet Audit
              </button>

              <button id="btn-register-equipment" class="eq-btn-sm eq-btn-primary">
                <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                  <line x1="12" y1="5" x2="12" y2="19"></line>
                  <line x1="5" y1="12" x2="19" y2="12"></line>
                </svg>
                Register Equipment
              </button>
            </div>
          </div>

          <div class="eq-filter-row">
            <select id="eq-filter-category" class="eq-filter-select">
              <option value="">All Categories (${Object.keys(this.categoriesMeta).length})</option>
              ${Object.entries(this.categoriesMeta).map(([k, v]) => `
                <option value="${k}" ${this.filters.category === k ? 'selected' : ''}>${v.icon} ${v.label}</option>
              `).join('')}
            </select>

            <select id="eq-filter-condition" class="eq-filter-select">
              <option value="">All Conditions</option>
              <option value="EXCELLENT">Condition: Excellent</option>
              <option value="GOOD">Condition: Good</option>
              <option value="FAIR">Condition: Fair</option>
              <option value="POOR">Condition: Poor</option>
              <option value="CRITICAL">Condition: Critical</option>
            </select>

            <div class="eq-status-chips">
              <button class="eq-chip-btn ${this.filters.status === '' ? 'active' : ''}" data-status="">All</button>
              <button class="eq-chip-btn ${this.filters.status === 'AVAILABLE' ? 'active' : ''}" data-status="AVAILABLE">Available</button>
              <button class="eq-chip-btn ${this.filters.status === 'IN_USE' ? 'active' : ''}" data-status="IN_USE">In Use</button>
              <button class="eq-chip-btn ${this.filters.status === 'MAINTENANCE' ? 'active' : ''}" data-status="MAINTENANCE">Maintenance</button>
              <button class="eq-chip-btn ${this.filters.status === 'DAMAGED' ? 'active' : ''}" data-status="DAMAGED">Damaged</button>
              <button class="eq-chip-btn ${this.filters.status === 'RETIRED' ? 'active' : ''}" data-status="RETIRED">Retired</button>
            </div>

            <button id="eq-toggle-overdue" class="eq-toggle-btn ${this.filters.maintenanceDueOnly ? 'active' : ''}" title="Filter only units overdue for service">
              <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                <circle cx="12" cy="12" r="10"></circle>
                <line x1="12" y1="8" x2="12" y2="12"></line>
                <line x1="12" y1="16" x2="12.01" y2="16"></line>
              </svg>
              Overdue Only <span id="overdue-chip-count">(${this.stats.overdueMaintenanceCount || 0})</span>
            </button>
          </div>
        </div>

        <!-- Dynamic Content Area -->
        <div id="eq-content-area">
          <div class="eq-empty-state">
            <div class="eq-empty-icon">⏳</div>
            <p>Loading medical equipment fleet...</p>
          </div>
        </div>
      </div>

      <!-- Modal Container -->
      <div id="eq-modal-container"></div>
    `;

    this.attachEvents();
  }

  renderKpiCards() {
    const isOverdueAlert = this.stats.overdueMaintenanceCount > 0;
    return `
      <div class="eq-kpi-card" style="--kpi-accent: #38bdf8;">
        <div class="eq-kpi-icon">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
            <rect x="2" y="3" width="20" height="14" rx="2" ry="2"></rect>
            <line x1="8" y1="21" x2="16" y2="21"></line>
            <line x1="12" y1="17" x2="12" y2="21"></line>
          </svg>
        </div>
        <div class="eq-kpi-info">
          <div class="eq-kpi-val" id="stat-total-val">${this.stats.totalEquipment || 0}</div>
          <div class="eq-kpi-lbl">Total Fleet Units</div>
        </div>
      </div>

      <div class="eq-kpi-card" style="--kpi-accent: #34d399;">
        <div class="eq-kpi-icon" style="color: #34d399;">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
            <path d="M22 11.08V12a10 10 0 1 1-5.93-9.14"></path>
            <polyline points="22 4 12 14.01 9 11.01"></polyline>
          </svg>
        </div>
        <div class="eq-kpi-info">
          <div class="eq-kpi-val" id="stat-available-val" style="color: #34d399;">${this.stats.availableCount || 0}</div>
          <div class="eq-kpi-lbl">Available / Ready</div>
        </div>
      </div>

      <div class="eq-kpi-card" style="--kpi-accent: #22d3ee;">
        <div class="eq-kpi-icon" style="color: #22d3ee;">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
            <circle cx="12" cy="12" r="10"></circle>
            <polyline points="12 6 12 12 14 14"></polyline>
          </svg>
        </div>
        <div class="eq-kpi-info">
          <div class="eq-kpi-val" id="stat-inuse-val" style="color: #22d3ee;">${this.stats.inUseCount || 0}</div>
          <div class="eq-kpi-lbl">In Active Clinical Use</div>
        </div>
      </div>

      <div class="eq-kpi-card" style="--kpi-accent: #fbbf24;">
        <div class="eq-kpi-icon" style="color: #fbbf24;">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
            <path d="M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94l-3.76 3.76z"></path>
          </svg>
        </div>
        <div class="eq-kpi-info">
          <div class="eq-kpi-val" id="stat-maint-val" style="color: #fbbf24;">${this.stats.maintenanceCount || 0}</div>
          <div class="eq-kpi-lbl">In Maintenance</div>
        </div>
      </div>

      <div class="eq-kpi-card ${isOverdueAlert ? 'overdue-alert' : ''}" style="--kpi-accent: #ef4444;">
        <div class="eq-kpi-icon" style="color: #ef4444;">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
            <polygon points="7.86 2 16.14 2 22 7.86 22 16.14 16.14 22 7.86 22 2 16.14 2 7.86 7.86 2"></polygon>
            <line x1="12" y1="8" x2="12" y2="12"></line>
            <line x1="12" y1="16" x2="12.01" y2="16"></line>
          </svg>
        </div>
        <div class="eq-kpi-info">
          <div class="eq-kpi-val" id="stat-overdue-val" style="color: #f87171;">${this.stats.overdueMaintenanceCount || 0}</div>
          <div class="eq-kpi-lbl">Overdue Maintenance</div>
        </div>
      </div>
    `;
  }

  updateKpiDisplay() {
    const totalEl = document.getElementById('stat-total-val');
    const availEl = document.getElementById('stat-available-val');
    const inUseEl = document.getElementById('stat-inuse-val');
    const maintEl = document.getElementById('stat-maint-val');
    const overdueEl = document.getElementById('stat-overdue-val');
    const overdueChip = document.getElementById('overdue-chip-count');

    if (totalEl) totalEl.textContent = this.stats.totalEquipment || 0;
    if (availEl) availEl.textContent = this.stats.availableCount || 0;
    if (inUseEl) inUseEl.textContent = this.stats.inUseCount || 0;
    if (maintEl) maintEl.textContent = this.stats.maintenanceCount || 0;
    if (overdueEl) overdueEl.textContent = this.stats.overdueMaintenanceCount || 0;
    if (overdueChip) overdueChip.textContent = `(${this.stats.overdueMaintenanceCount || 0})`;
  }

  renderContentArea() {
    const area = document.getElementById('eq-content-area');
    if (!area) return;

    if (this.equipmentList.length === 0) {
      area.innerHTML = `
        <div class="eq-empty-state">
          <div class="eq-empty-icon">
            <svg width="32" height="32" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
              <circle cx="11" cy="11" r="8"></circle>
              <line x1="21" y1="21" x2="16.65" y2="16.65"></line>
            </svg>
          </div>
          <h3 style="color: #f1f5f9; margin-bottom: 0.35rem;">No Equipment Matches Criteria</h3>
          <p style="color: #94a3b8; max-width: 420px;">Try adjusting your keyword search, category, or status filters, or register a new medical equipment asset into the hospital fleet.</p>
          <button id="empty-register-btn" class="eq-btn-sm eq-btn-primary" style="margin-top: 0.75rem;">
            + Register New Equipment
          </button>
        </div>
      `;
      const btn = document.getElementById('empty-register-btn');
      if (btn) btn.addEventListener('click', () => this.openRegisterModal());
      return;
    }

    if (this.viewMode === 'GRID') {
      area.innerHTML = `
        <div class="eq-cards-grid">
          ${this.equipmentList.map(eq => this.renderEquipmentCard(eq)).join('')}
        </div>
      `;
    } else {
      area.innerHTML = this.renderEquipmentTable(this.equipmentList);
    }
  }

  // ==========================================================================
  // CARD & TABLE RENDERING
  // ==========================================================================

  renderEquipmentCard(eq) {
    const cat = this.categoriesMeta[eq.category] || this.categoriesMeta.OTHER;
    const statusClass = `eq-badge-${(eq.status || 'available').toLowerCase()}`;
    const condClass = `cond-${(eq.condition || 'good').toLowerCase()}`;
    
    // Maintenance Due Calculation
    const dueInfo = this.calculateDueInfo(eq.nextMaintenanceDue);

    return `
      <div class="eq-card" data-id="${eq.equipmentId}">
        <div>
          <div class="eq-card-header">
            <div class="eq-card-title-group">
              <span class="eq-card-code" title="Click to copy equipment code" onclick="navigator.clipboard.writeText('${this.escapeHtml(eq.equipmentCode)}'); window.equipmentManager.showToast('Copied ${eq.equipmentCode} to clipboard', 'info');">
                <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="9" y="9" width="13" height="13" rx="2" ry="2"></rect><path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"></path></svg>
                ${this.escapeHtml(eq.equipmentCode)}
              </span>
              <h3 class="eq-card-name">${this.escapeHtml(eq.name)}</h3>
              <span class="eq-card-category" style="color: ${cat.color};">
                ${cat.icon} ${this.escapeHtml(cat.label)}
              </span>
            </div>
            <div style="display: flex; flex-direction: column; align-items: flex-end; gap: 0.35rem;">
              <span class="eq-badge ${statusClass}">${this.escapeHtml(eq.status || 'AVAILABLE')}</span>
              <span class="eq-cond-pill ${condClass}">Cond: ${this.escapeHtml(eq.condition || 'GOOD')}</span>
            </div>
          </div>

          <div class="eq-details-grid" style="margin-top: 1rem;">
            <div class="eq-detail-item">
              <span class="eq-detail-label">Current Location</span>
              <span class="eq-detail-val" title="${this.escapeHtml(eq.locationName || 'Unassigned')}">
                📍 ${this.escapeHtml(eq.locationName || 'Unassigned')}
              </span>
            </div>
            <div class="eq-detail-item">
              <span class="eq-detail-label">Serial Number</span>
              <span class="eq-detail-val mono">${this.escapeHtml(eq.serialNumber || 'N/A')}</span>
            </div>
            <div class="eq-detail-item">
              <span class="eq-detail-label">Manufacturer / Model</span>
              <span class="eq-detail-val" title="${this.escapeHtml((eq.manufacturer || '') + ' ' + (eq.modelNumber || ''))}">
                ${this.escapeHtml(eq.manufacturer || 'Standard')} ${this.escapeHtml(eq.modelNumber || '')}
              </span>
            </div>
            <div class="eq-detail-item">
              <span class="eq-detail-label">Last Maintained</span>
              <span class="eq-detail-val mono">${eq.lastMaintenanceDate || 'Never'}</span>
            </div>
          </div>

          <div style="margin-top: 0.75rem;">
            <div class="eq-due-banner ${dueInfo.className}">
              <span>${dueInfo.icon} ${dueInfo.label}</span>
              <span style="font-family: 'JetBrains Mono', monospace; font-size: 0.72rem;">${eq.nextMaintenanceDue || 'Not Scheduled'}</span>
            </div>
          </div>
        </div>

        <div class="eq-card-actions">
          <div style="display: flex; gap: 0.35rem;">
            <button class="eq-btn-sm eq-btn-maint" onclick="window.equipmentManager.openMaintenanceModal(${eq.equipmentId})" title="Record preventive or corrective maintenance">
              <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94l-3.76 3.76z"></path></svg>
              Log Service
            </button>
            <button class="eq-btn-sm" onclick="window.equipmentManager.openHistoryModal(${eq.equipmentId})" title="View full lifecycle history and past maintenance logs">
              <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"></circle><polyline points="12 6 12 12 16 14"></polyline></svg>
              Timeline
            </button>
            <button class="eq-btn-sm" onclick="window.equipmentManager.openQrModal(${eq.equipmentId})" title="Print clinical QR equipment asset sticker">
              <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="3" width="7" height="7"></rect><rect x="14" y="3" width="7" height="7"></rect><rect x="14" y="14" width="7" height="7"></rect><rect x="3" y="14" width="7" height="7"></rect></svg>
              QR Tag
            </button>
          </div>

          <div style="display: flex; gap: 0.35rem;">
            <button class="eq-btn-sm" onclick="window.equipmentManager.openEditModal(${eq.equipmentId})" title="Edit Equipment Specifications">
              <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M11 4H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7"></path><path d="M18.5 2.5a2.121 2.121 0 0 1 3 3L12 15l-4 1 1-4 9.5-9.5z"></path></svg>
            </button>
            <button class="eq-btn-sm" style="color: #f87171;" onclick="window.equipmentManager.confirmRetire(${eq.equipmentId})" title="Decommission & Retire Asset">
              <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="3 6 5 6 21 6"></polyline><path d="M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6m3 0V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"></path></svg>
            </button>
          </div>
        </div>
      </div>
    `;
  }

  renderEquipmentTable(list) {
    return `
      <div style="background: rgba(15, 23, 42, 0.7); backdrop-filter: blur(14px); border: 1px solid rgba(255, 255, 255, 0.08); border-radius: 12px; overflow-x: auto;">
        <table style="width: 100%; border-collapse: collapse; text-align: left; font-size: 0.85rem;">
          <thead>
            <tr style="border-bottom: 1px solid rgba(255, 255, 255, 0.08); color: #94a3b8; font-size: 0.75rem; text-transform: uppercase;">
              <th style="padding: 1rem 1.25rem;">Code / QR</th>
              <th style="padding: 1rem;">Equipment Name</th>
              <th style="padding: 1rem;">Category</th>
              <th style="padding: 1rem;">Location</th>
              <th style="padding: 1rem;">Status</th>
              <th style="padding: 1rem;">Condition</th>
              <th style="padding: 1rem;">Next Maintenance</th>
              <th style="padding: 1rem 1.25rem; text-align: right;">Actions</th>
            </tr>
          </thead>
          <tbody>
            ${list.map(eq => {
              const cat = this.categoriesMeta[eq.category] || this.categoriesMeta.OTHER;
              const statusClass = `eq-badge-${(eq.status || 'available').toLowerCase()}`;
              const condClass = `cond-${(eq.condition || 'good').toLowerCase()}`;
              const dueInfo = this.calculateDueInfo(eq.nextMaintenanceDue);

              return `
                <tr style="border-bottom: 1px solid rgba(255, 255, 255, 0.04); transition: background 0.15s ease;" onmouseenter="this.style.background='rgba(255,255,255,0.03)'" onmouseleave="this.style.background='transparent'">
                  <td style="padding: 0.85rem 1.25rem;">
                    <span style="font-family: 'JetBrains Mono', monospace; font-weight: 700; color: #38bdf8;">${this.escapeHtml(eq.equipmentCode)}</span>
                    <div style="font-size: 0.7rem; color: #64748b;">${this.escapeHtml(eq.qrCodeIdentifier || '')}</div>
                  </td>
                  <td style="padding: 0.85rem 1rem;">
                    <div style="font-weight: 600; color: #f8fafc;">${this.escapeHtml(eq.name)}</div>
                    <div style="font-size: 0.72rem; color: #94a3b8;">${this.escapeHtml(eq.manufacturer || '')} ${this.escapeHtml(eq.modelNumber || '')}</div>
                  </td>
                  <td style="padding: 0.85rem 1rem; color: ${cat.color};">
                    ${cat.icon} ${this.escapeHtml(cat.label)}
                  </td>
                  <td style="padding: 0.85rem 1rem; color: #cbd5e1;">
                    📍 ${this.escapeHtml(eq.locationName || 'Unassigned')}
                  </td>
                  <td style="padding: 0.85rem 1rem;">
                    <span class="eq-badge ${statusClass}">${this.escapeHtml(eq.status)}</span>
                  </td>
                  <td style="padding: 0.85rem 1rem;">
                    <span class="eq-cond-pill ${condClass}">${this.escapeHtml(eq.condition)}</span>
                  </td>
                  <td style="padding: 0.85rem 1rem;">
                    <span class="eq-due-banner ${dueInfo.className}" style="padding: 0.2rem 0.5rem; font-size: 0.72rem; display: inline-flex;">
                      ${dueInfo.icon} ${eq.nextMaintenanceDue || 'None'}
                    </span>
                  </td>
                  <td style="padding: 0.85rem 1.25rem; text-align: right;">
                    <div style="display: inline-flex; gap: 0.35rem;">
                      <button class="eq-btn-sm eq-btn-maint" onclick="window.equipmentManager.openMaintenanceModal(${eq.equipmentId})" title="Log Service">
                        <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94l-3.76 3.76z"></path></svg>
                      </button>
                      <button class="eq-btn-sm" onclick="window.equipmentManager.openHistoryModal(${eq.equipmentId})" title="Timeline">
                        <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"></circle><polyline points="12 6 12 12 16 14"></polyline></svg>
                      </button>
                      <button class="eq-btn-sm" onclick="window.equipmentManager.openQrModal(${eq.equipmentId})" title="QR Tag">
                        <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="3" width="7" height="7"></rect><rect x="14" y="3" width="7" height="7"></rect><rect x="14" y="14" width="7" height="7"></rect><rect x="3" y="14" width="7" height="7"></rect></svg>
                      </button>
                      <button class="eq-btn-sm" onclick="window.equipmentManager.openEditModal(${eq.equipmentId})" title="Edit">
                        <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M11 4H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7"></path><path d="M18.5 2.5a2.121 2.121 0 0 1 3 3L12 15l-4 1 1-4 9.5-9.5z"></path></svg>
                      </button>
                    </div>
                  </td>
                </tr>
              `;
            }).join('')}
          </tbody>
        </table>
      </div>
    `;
  }

  calculateDueInfo(nextDateStr) {
    if (!nextDateStr) {
      return { className: 'ok', icon: '🗓️', label: 'No Schedule' };
    }
    const today = new Date();
    today.setHours(0, 0, 0, 0);
    const dueDate = new Date(nextDateStr);
    dueDate.setHours(0, 0, 0, 0);

    const diffDays = Math.ceil((dueDate - today) / (1000 * 60 * 60 * 24));

    if (diffDays < 0) {
      return { className: 'overdue', icon: '⚠️', label: `OVERDUE by ${Math.abs(diffDays)}d` };
    } else if (diffDays === 0) {
      return { className: 'soon', icon: '⚡', label: 'DUE TODAY' };
    } else if (diffDays <= 7) {
      return { className: 'soon', icon: '⚡', label: `Due in ${diffDays}d` };
    } else {
      return { className: 'ok', icon: '✓', label: `Due in ${diffDays}d` };
    }
  }

  // ==========================================================================
  // EVENT LISTENERS & FILTER HOOKS
  // ==========================================================================

  attachEvents() {
    // Search with debounce
    const searchInput = document.getElementById('eq-search-input');
    const searchClear = document.getElementById('eq-search-clear');
    if (searchInput) {
      searchInput.addEventListener('input', (e) => {
        const val = e.target.value;
        if (searchClear) searchClear.style.display = val ? 'block' : 'none';
        clearTimeout(this.searchDebounceTimer);
        this.searchDebounceTimer = setTimeout(() => {
          this.filters.keyword = val;
          this.loadEquipment();
        }, 300);
      });
    }

    if (searchClear) {
      searchClear.addEventListener('click', () => {
        if (searchInput) searchInput.value = '';
        searchClear.style.display = 'none';
        this.filters.keyword = '';
        this.loadEquipment();
      });
    }

    // Category Filter
    const catSelect = document.getElementById('eq-filter-category');
    if (catSelect) {
      catSelect.addEventListener('change', (e) => {
        this.filters.category = e.target.value;
        this.loadEquipment();
      });
    }

    // Condition Filter
    const condSelect = document.getElementById('eq-filter-condition');
    if (condSelect) {
      condSelect.addEventListener('change', (e) => {
        this.filters.condition = e.target.value;
        this.loadEquipment();
      });
    }

    // Status Chips
    const chips = this.container.querySelectorAll('.eq-chip-btn');
    chips.forEach(chip => {
      chip.addEventListener('click', () => {
        chips.forEach(c => c.classList.remove('active'));
        chip.classList.add('active');
        this.filters.status = chip.dataset.status;
        this.loadEquipment();
      });
    });

    // Overdue Only Toggle
    const overdueToggle = document.getElementById('eq-toggle-overdue');
    if (overdueToggle) {
      overdueToggle.addEventListener('click', () => {
        this.filters.maintenanceDueOnly = !this.filters.maintenanceDueOnly;
        overdueToggle.classList.toggle('active', this.filters.maintenanceDueOnly);
        this.loadEquipment();
      });
    }

    // View Mode Toggle
    const viewBtn = document.getElementById('btn-toggle-view');
    const viewLbl = document.getElementById('view-mode-label');
    if (viewBtn) {
      viewBtn.addEventListener('click', () => {
        this.viewMode = this.viewMode === 'GRID' ? 'TABLE' : 'GRID';
        if (viewLbl) viewLbl.textContent = this.viewMode === 'GRID' ? 'Table View' : 'Grid View';
        this.renderContentArea();
      });
    }

    // Register Button
    const regBtn = document.getElementById('btn-register-equipment');
    if (regBtn) {
      regBtn.addEventListener('click', () => this.openRegisterModal());
    }

    // Run Maintenance Scan Button
    const scanBtn = document.getElementById('btn-run-maintenance-scan');
    if (scanBtn) {
      scanBtn.addEventListener('click', () => this.detectAndFlagOverdue());
    }

    // Fleet Audit Log Button
    const auditBtn = document.getElementById('btn-view-audit-history');
    if (auditBtn) {
      auditBtn.addEventListener('click', () => this.openGlobalAuditModal());
    }
  }

  updateLoadingIndicator(isLoading) {
    const searchInput = document.getElementById('eq-search-input');
    if (searchInput) {
      if (isLoading) searchInput.style.opacity = '0.6';
      else searchInput.style.opacity = '1';
    }
  }

  // ==========================================================================
  // MODALS WORKFLOW
  // ==========================================================================

  openRegisterModal() {
    const autoCode = 'EQ-' + Math.floor(100 + Math.random() * 900);
    this.renderFormModal({
      title: 'Register New Medical Equipment Unit',
      isEdit: false,
      data: {
        equipmentCode: autoCode,
        name: '',
        category: 'VENTILATOR',
        serialNumber: 'SN-' + Date.now().toString().slice(-6),
        modelNumber: '',
        manufacturer: '',
        status: 'AVAILABLE',
        condition: 'EXCELLENT',
        locationName: 'Central Biomedical Depository',
        purchaseDate: new Date().toISOString().split('T')[0],
        nextMaintenanceDue: new Date(Date.now() + 180 * 24 * 60 * 60 * 1000).toISOString().split('T')[0],
        notes: ''
      }
    });
  }

  async openEditModal(equipmentId) {
    try {
      const res = await fetch(`${this.apiBaseUrl}/equipment/${equipmentId}`, {
        headers: this.getHeaders()
      });
      if (!res.ok) throw new Error('Could not fetch equipment details');
      const json = await res.json();
      this.renderFormModal({
        title: `Edit Equipment Profile: ${json.data.equipmentCode}`,
        isEdit: true,
        equipmentId,
        data: json.data
      });
    } catch (err) {
      this.showToast(err.message, 'error');
    }
  }

  renderFormModal({ title, isEdit, equipmentId, data }) {
    const modalContainer = document.getElementById('eq-modal-container');
    if (!modalContainer) return;

    modalContainer.innerHTML = `
      <div class="eq-modal-backdrop" id="form-modal-backdrop">
        <div class="eq-modal-dialog">
          <div class="eq-modal-header">
            <div style="display: flex; align-items: center; gap: 0.6rem;">
              <div style="width: 32px; height: 32px; border-radius: 8px; background: rgba(56, 189, 248, 0.15); display: flex; align-items: center; justify-content: center; color: #38bdf8;">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="2" y="3" width="20" height="14" rx="2" ry="2"></rect><line x1="8" y1="21" x2="16" y2="21"></line><line x1="12" y1="17" x2="12" y2="21"></line></svg>
              </div>
              <h3 style="margin: 0; font-size: 1.15rem; color: #f8fafc;">${this.escapeHtml(title)}</h3>
            </div>
            <button class="eq-modal-close" id="modal-close-btn">&times;</button>
          </div>

          <form id="equipment-edit-form" class="eq-modal-body">
            <div class="eq-form-grid">
              <div class="eq-form-group">
                <label>Equipment Code *</label>
                <input type="text" id="form-code" class="eq-input mono" required value="${this.escapeHtml(data.equipmentCode || '')}" ${isEdit ? 'readonly' : ''}>
              </div>

              <div class="eq-form-group">
                <label>Equipment Name *</label>
                <input type="text" id="form-name" class="eq-input" placeholder="e.g. Servo-u Mechanical Ventilator" required value="${this.escapeHtml(data.name || '')}">
              </div>

              <div class="eq-form-group">
                <label>Clinical Category *</label>
                <select id="form-category" class="eq-select" required>
                  ${Object.entries(this.categoriesMeta).map(([k, v]) => `
                    <option value="${k}" ${data.category === k ? 'selected' : ''}>${v.icon} ${v.label}</option>
                  `).join('')}
                </select>
              </div>

              <div class="eq-form-group">
                <label>Serial Number *</label>
                <input type="text" id="form-serial" class="eq-input mono" required value="${this.escapeHtml(data.serialNumber || '')}">
              </div>

              <div class="eq-form-group">
                <label>Manufacturer</label>
                <input type="text" id="form-manufacturer" class="eq-input" placeholder="e.g. Getinge / Dräger" value="${this.escapeHtml(data.manufacturer || '')}">
              </div>

              <div class="eq-form-group">
                <label>Model Number</label>
                <input type="text" id="form-model" class="eq-input" placeholder="e.g. SERVO-U-400" value="${this.escapeHtml(data.modelNumber || '')}">
              </div>

              <div class="eq-form-group">
                <label>Status</label>
                <select id="form-status" class="eq-select">
                  <option value="AVAILABLE" ${data.status === 'AVAILABLE' ? 'selected' : ''}>AVAILABLE</option>
                  <option value="IN_USE" ${data.status === 'IN_USE' ? 'selected' : ''}>IN_USE</option>
                  <option value="MAINTENANCE" ${data.status === 'MAINTENANCE' ? 'selected' : ''}>MAINTENANCE</option>
                  <option value="DAMAGED" ${data.status === 'DAMAGED' ? 'selected' : ''}>DAMAGED</option>
                  <option value="RETIRED" ${data.status === 'RETIRED' ? 'selected' : ''}>RETIRED</option>
                </select>
              </div>

              <div class="eq-form-group">
                <label>Condition</label>
                <select id="form-condition" class="eq-select">
                  <option value="EXCELLENT" ${data.condition === 'EXCELLENT' ? 'selected' : ''}>EXCELLENT</option>
                  <option value="GOOD" ${data.condition === 'GOOD' ? 'selected' : ''}>GOOD</option>
                  <option value="FAIR" ${data.condition === 'FAIR' ? 'selected' : ''}>FAIR</option>
                  <option value="POOR" ${data.condition === 'POOR' ? 'selected' : ''}>POOR</option>
                  <option value="CRITICAL" ${data.condition === 'CRITICAL' ? 'selected' : ''}>CRITICAL</option>
                </select>
              </div>

              <div class="eq-form-group" style="grid-column: span 2;">
                <label>Location / Department Description</label>
                <input type="text" id="form-location" class="eq-input" placeholder="e.g. Intensive Care Unit Room 204 or Emergency Bay" value="${this.escapeHtml(data.locationName || '')}">
              </div>

              <div class="eq-form-group">
                <label>Purchase Date</label>
                <input type="date" id="form-purchase-date" class="eq-input" value="${data.purchaseDate || ''}">
              </div>

              <div class="eq-form-group">
                <label>Next Maintenance Due *</label>
                <input type="date" id="form-next-maint" class="eq-input" required value="${data.nextMaintenanceDue || ''}">
              </div>

              <div class="eq-form-group" style="grid-column: span 2;">
                <label>Technical Notes & Clinical Specifications</label>
                <textarea id="form-notes" class="eq-textarea" rows="2" placeholder="Diagnostic specs, calibration notes, accessories...">${this.escapeHtml(data.notes || '')}</textarea>
              </div>
            </div>

            <div class="eq-modal-footer">
              <button type="button" class="eq-btn-sm" id="modal-cancel-btn">Cancel</button>
              <button type="submit" class="eq-btn-sm eq-btn-primary" id="form-submit-btn">
                ${isEdit ? 'Save Changes' : 'Register Equipment'}
              </button>
            </div>
          </form>
        </div>
      </div>
    `;

    // Modal controls
    const closeBtn = document.getElementById('modal-close-btn');
    const cancelBtn = document.getElementById('modal-cancel-btn');
    const backdrop = document.getElementById('form-modal-backdrop');
    const form = document.getElementById('equipment-edit-form');

    const closeModal = () => { modalContainer.innerHTML = ''; };
    if (closeBtn) closeBtn.addEventListener('click', closeModal);
    if (cancelBtn) cancelBtn.addEventListener('click', closeModal);
    if (backdrop) {
      backdrop.addEventListener('click', (e) => {
        if (e.target === backdrop) closeModal();
      });
    }

    if (form) {
      form.addEventListener('submit', async (e) => {
        e.preventDefault();
        const payload = {
          equipmentCode: document.getElementById('form-code').value.trim(),
          name: document.getElementById('form-name').value.trim(),
          category: document.getElementById('form-category').value,
          serialNumber: document.getElementById('form-serial').value.trim(),
          manufacturer: document.getElementById('form-manufacturer').value.trim(),
          modelNumber: document.getElementById('form-model').value.trim(),
          status: document.getElementById('form-status').value,
          condition: document.getElementById('form-condition').value,
          locationName: document.getElementById('form-location').value.trim(),
          purchaseDate: document.getElementById('form-purchase-date').value || null,
          nextMaintenanceDue: document.getElementById('form-next-maint').value || null,
          notes: document.getElementById('form-notes').value.trim()
        };

        const submitBtn = document.getElementById('form-submit-btn');
        if (submitBtn) submitBtn.disabled = true;

        try {
          const url = isEdit ? `${this.apiBaseUrl}/equipment/${equipmentId}` : `${this.apiBaseUrl}/equipment`;
          const method = isEdit ? 'PUT' : 'POST';

          const res = await fetch(url, {
            method,
            headers: this.getHeaders(),
            body: JSON.stringify(payload)
          });

          if (!res.ok) {
            const errJson = await res.json();
            throw new Error(errJson.message || 'Operation failed');
          }

          this.showToast(isEdit ? 'Equipment profile updated successfully' : 'Equipment registered successfully', 'success');
          closeModal();
          await Promise.all([this.loadStats(), this.loadEquipment()]);
        } catch (err) {
          this.showToast(err.message, 'error');
          if (submitBtn) submitBtn.disabled = false;
        }
      });
    }
  }

  // ==========================================================================
  // MAINTENANCE LOGGING MODAL
  // ==========================================================================

  async openMaintenanceModal(equipmentId) {
    try {
      const res = await fetch(`${this.apiBaseUrl}/equipment/${equipmentId}`, {
        headers: this.getHeaders()
      });
      if (!res.ok) throw new Error('Could not fetch equipment details');
      const json = await res.json();
      const eq = json.data;

      const modalContainer = document.getElementById('eq-modal-container');
      if (!modalContainer) return;

      const defaultNextDate = new Date(Date.now() + 180 * 24 * 60 * 60 * 1000).toISOString().split('T')[0];

      modalContainer.innerHTML = `
        <div class="eq-modal-backdrop" id="maint-modal-backdrop">
          <div class="eq-modal-dialog">
            <div class="eq-modal-header">
              <div style="display: flex; align-items: center; gap: 0.6rem;">
                <div style="width: 32px; height: 32px; border-radius: 8px; background: rgba(245, 158, 11, 0.15); display: flex; align-items: center; justify-content: center; color: #fbbf24;">
                  <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94l-3.76 3.76z"></path></svg>
                </div>
                <div>
                  <h3 style="margin: 0; font-size: 1.15rem; color: #f8fafc;">File Equipment Service & Maintenance</h3>
                  <div style="font-size: 0.75rem; color: #94a3b8;">${this.escapeHtml(eq.equipmentCode)} • ${this.escapeHtml(eq.name)}</div>
                </div>
              </div>
              <button class="eq-modal-close" id="maint-close-btn">&times;</button>
            </div>

            <form id="record-maintenance-form" class="eq-modal-body">
              <div class="eq-form-grid">
                <div class="eq-form-group">
                  <label>Maintenance Service Type *</label>
                  <select id="maint-type" class="eq-select" required>
                    <option value="PREVENTIVE_PLANNED">Preventive / Planned Maintenance</option>
                    <option value="CORRECTIVE_BREAKDOWN">Corrective / Breakdown Repair</option>
                    <option value="CALIBRATION">Sensor & Instrument Calibration</option>
                    <option value="HEPA_FILTER_REPLACEMENT">HEPA Filter Replacement</option>
                    <option value="SAFETY_ELECTRICAL_INSPECTION">Safety & Electrical Inspection</option>
                    <option value="SOFTWARE_FIRMWARE_UPGRADE">Firmware & Software Update</option>
                  </select>
                </div>

                <div class="eq-form-group">
                  <label>Service Outcome / Status *</label>
                  <select id="maint-status" class="eq-select" required>
                    <option value="SUCCESSFUL_PASSED">SUCCESSFUL_PASSED (Certified & Cleared)</option>
                    <option value="UNDER_OBSERVATION">UNDER_OBSERVATION (Monitoring)</option>
                    <option value="PENDING_PARTS">PENDING_PARTS (Awaiting Components)</option>
                    <option value="REPAIRED_MONITORED">REPAIRED_MONITORED</option>
                    <option value="FAILED_QUARANTINED">FAILED_QUARANTINED (Lockout Hold)</option>
                  </select>
                </div>

                <div class="eq-form-group">
                  <label>Performed By Technician *</label>
                  <input type="text" id="maint-staff" class="eq-input" required value="${this.escapeHtml(this.currentUser.name || 'Biomedical Specialist')}">
                </div>

                <div class="eq-form-group">
                  <label>Service Cost ($ USD)</label>
                  <input type="number" step="0.01" min="0" id="maint-cost" class="eq-input mono" placeholder="0.00" value="0.00">
                </div>

                <div class="eq-form-group">
                  <label>New Equipment Condition Post-Service</label>
                  <select id="maint-new-cond" class="eq-select">
                    <option value="EXCELLENT">EXCELLENT (Factory Spec)</option>
                    <option value="GOOD" selected>GOOD (Fully Functional)</option>
                    <option value="FAIR">FAIR (Functional with wear)</option>
                    <option value="POOR">POOR</option>
                    <option value="CRITICAL">CRITICAL</option>
                  </select>
                </div>

                <div class="eq-form-group">
                  <label>Next Scheduled Maintenance Date *</label>
                  <input type="date" id="maint-next-date" class="eq-input" required value="${defaultNextDate}">
                  <div style="display: flex; gap: 0.35rem; margin-top: 0.35rem;">
                    <button type="button" class="eq-btn-sm" style="font-size: 0.68rem; padding: 0.15rem 0.4rem;" onclick="window.equipmentManager.addDaysToNextMaint(30)">+1M</button>
                    <button type="button" class="eq-btn-sm" style="font-size: 0.68rem; padding: 0.15rem 0.4rem;" onclick="window.equipmentManager.addDaysToNextMaint(90)">+3M</button>
                    <button type="button" class="eq-btn-sm" style="font-size: 0.68rem; padding: 0.15rem 0.4rem;" onclick="window.equipmentManager.addDaysToNextMaint(180)">+6M</button>
                    <button type="button" class="eq-btn-sm" style="font-size: 0.68rem; padding: 0.15rem 0.4rem;" onclick="window.equipmentManager.addDaysToNextMaint(365)">+1Y</button>
                  </div>
                </div>

                <div class="eq-form-group" style="grid-column: span 2;">
                  <label>Parts Replaced / Serviced</label>
                  <input type="text" id="maint-parts" class="eq-input" placeholder="e.g. Battery pack, flow sensor valve, oxygen cell transducer...">
                </div>

                <div class="eq-form-group" style="grid-column: span 2;">
                  <label>Technical Service Remarks & Diagnostic Findings *</label>
                  <textarea id="maint-remarks" class="eq-textarea" rows="3" required placeholder="Describe tests conducted, safety verification measurements, electrical grounding checks..."></textarea>
                </div>
              </div>

              <div class="eq-modal-footer">
                <button type="button" class="eq-btn-sm" id="maint-cancel-btn">Cancel</button>
                <button type="submit" class="eq-btn-sm eq-btn-primary" id="maint-submit-btn">
                  File Maintenance Record
                </button>
              </div>
            </form>
          </div>
        </div>
      `;

      const closeModal = () => { modalContainer.innerHTML = ''; };
      document.getElementById('maint-close-btn').addEventListener('click', closeModal);
      document.getElementById('maint-cancel-btn').addEventListener('click', closeModal);
      const backdrop = document.getElementById('maint-modal-backdrop');
      if (backdrop) {
        backdrop.addEventListener('click', (e) => {
          if (e.target === backdrop) closeModal();
        });
      }

      const form = document.getElementById('record-maintenance-form');
      form.addEventListener('submit', async (e) => {
        e.preventDefault();
        const payload = {
          maintenanceType: document.getElementById('maint-type').value,
          status: document.getElementById('maint-status').value,
          performedByStaffName: document.getElementById('maint-staff').value.trim(),
          cost: parseFloat(document.getElementById('maint-cost').value) || 0,
          conditionAfter: document.getElementById('maint-new-cond').value,
          nextScheduledDate: document.getElementById('maint-next-date').value,
          partsReplaced: document.getElementById('maint-parts').value.trim(),
          remarks: document.getElementById('maint-remarks').value.trim()
        };

        const submitBtn = document.getElementById('maint-submit-btn');
        if (submitBtn) submitBtn.disabled = true;

        try {
          const postRes = await fetch(`${this.apiBaseUrl}/equipment/${equipmentId}/maintenance`, {
            method: 'POST',
            headers: this.getHeaders(),
            body: JSON.stringify(payload)
          });

          if (!postRes.ok) {
            const errJson = await postRes.json();
            throw new Error(errJson.message || 'Failed to file maintenance record');
          }

          this.showToast('Maintenance record filed and equipment service log updated successfully', 'success');
          closeModal();
          await Promise.all([this.loadStats(), this.loadEquipment()]);
        } catch (err) {
          this.showToast(err.message, 'error');
          if (submitBtn) submitBtn.disabled = false;
        }
      });
    } catch (err) {
      this.showToast(err.message, 'error');
    }
  }

  addDaysToNextMaint(days) {
    const input = document.getElementById('maint-next-date');
    if (input) {
      const d = new Date(Date.now() + days * 24 * 60 * 60 * 1000);
      input.value = d.toISOString().split('T')[0];
    }
  }

  // ==========================================================================
  // TIMELINE & AUDIT TRAIL MODAL
  // ==========================================================================

  async openHistoryModal(equipmentId) {
    try {
      const [eqRes, histRes, maintRes] = await Promise.all([
        fetch(`${this.apiBaseUrl}/equipment/${equipmentId}`, { headers: this.getHeaders() }),
        fetch(`${this.apiBaseUrl}/equipment/${equipmentId}/history`, { headers: this.getHeaders() }),
        fetch(`${this.apiBaseUrl}/equipment/${equipmentId}/maintenance`, { headers: this.getHeaders() })
      ]);

      if (!eqRes.ok) throw new Error('Failed to load equipment');
      const eq = (await eqRes.json()).data;
      const history = histRes.ok ? (await histRes.json()).data || [] : [];
      const maintenance = maintRes.ok ? (await maintRes.json()).data || [] : [];

      const modalContainer = document.getElementById('eq-modal-container');
      if (!modalContainer) return;

      modalContainer.innerHTML = `
        <div class="eq-modal-backdrop" id="hist-modal-backdrop">
          <div class="eq-modal-dialog" style="max-width: 780px;">
            <div class="eq-modal-header">
              <div style="display: flex; align-items: center; gap: 0.6rem;">
                <div style="width: 32px; height: 32px; border-radius: 8px; background: rgba(56, 189, 248, 0.15); display: flex; align-items: center; justify-content: center; color: #38bdf8;">
                  <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"></circle><polyline points="12 6 12 12 16 14"></polyline></svg>
                </div>
                <div>
                  <h3 style="margin: 0; font-size: 1.15rem; color: #f8fafc;">Equipment Lifecycle Audit & Service Log</h3>
                  <div style="font-size: 0.75rem; color: #94a3b8;">${this.escapeHtml(eq.equipmentCode)} • ${this.escapeHtml(eq.name)} • Loc: ${this.escapeHtml(eq.locationName || 'N/A')}</div>
                </div>
              </div>
              <button class="eq-modal-close" id="hist-close-btn">&times;</button>
            </div>

            <div class="eq-modal-body">
              <!-- Tabs Navigation -->
              <div style="display: flex; gap: 0.5rem; margin-bottom: 1.25rem; border-bottom: 1px solid rgba(255, 255, 255, 0.08); padding-bottom: 0.5rem;">
                <button id="tab-audit-btn" class="eq-chip-btn active" onclick="window.equipmentManager.switchHistTab('audit')">
                  Audit Events (${history.length})
                </button>
                <button id="tab-maint-btn" class="eq-chip-btn" onclick="window.equipmentManager.switchHistTab('maint')">
                  Maintenance Records (${maintenance.length})
                </button>
              </div>

              <!-- Tab 1: Audit Events Timeline -->
              <div id="hist-tab-audit">
                ${history.length === 0 ? `
                  <p style="text-align: center; color: #64748b; padding: 2rem;">No previous lifecycle audit events logged yet.</p>
                ` : `
                  <div class="eq-timeline">
                    ${history.map(h => `
                      <div class="eq-timeline-item">
                        <div class="eq-timeline-bullet"></div>
                        <div class="eq-timeline-header">
                          <span class="eq-timeline-action">
                            ${this.escapeHtml(h.action ? h.action.replace(/_/g, ' ') : 'EVENT')}
                          </span>
                          <span class="eq-timeline-time">${(h.recordedAt || h.timestamp) ? new Date(h.recordedAt || h.timestamp).toLocaleString() : ''}</span>
                        </div>
                        <div class="eq-timeline-body">
                          <div style="display: flex; justify-content: space-between; font-size: 0.75rem; color: #94a3b8; margin-bottom: 0.35rem;">
                            <span>Status: <strong style="color: #cbd5e1;">${h.previousStatus || 'N/A'} ➔ ${h.newStatus || 'N/A'}</strong></span>
                            <span>Staff: <strong style="color: #38bdf8;">${this.escapeHtml(h.performedBy || h.performedByStaffName || 'Biomedical Engineering')}</strong></span>
                          </div>
                          ${h.previousLocation || h.newLocation ? `
                            <div style="font-size: 0.73rem; color: #64748b; margin-bottom: 0.35rem;">
                              Location: ${this.escapeHtml(h.previousLocation || 'N/A')} ➔ ${this.escapeHtml(h.newLocation || 'N/A')}
                            </div>
                          ` : ''}
                          <div style="color: #f1f5f9; font-size: 0.78rem;">${this.escapeHtml(h.notes || 'No remarks provided.')}</div>
                        </div>
                      </div>
                    `).join('')}
                  </div>
                `}
              </div>

              <!-- Tab 2: Maintenance Records Log -->
              <div id="hist-tab-maint" style="display: none;">
                ${maintenance.length === 0 ? `
                  <p style="text-align: center; color: #64748b; padding: 2rem;">No maintenance service logs on file for this equipment unit.</p>
                ` : `
                  <div style="display: flex; flex-direction: column; gap: 0.85rem;">
                    ${maintenance.map(m => `
                      <div style="background: rgba(2, 6, 23, 0.5); border: 1px solid rgba(255, 255, 255, 0.06); border-radius: 8px; padding: 0.85rem 1rem;">
                        <div style="display: flex; justify-content: space-between; align-items: flex-start; margin-bottom: 0.4rem;">
                          <div>
                            <span style="font-weight: 700; color: #fbbf24; font-size: 0.85rem;">${this.escapeHtml(m.maintenanceType ? m.maintenanceType.replace(/_/g, ' ') : 'SERVICE')}</span>
                            <span style="margin-left: 0.5rem; font-size: 0.72rem; padding: 0.15rem 0.45rem; border-radius: 4px; background: rgba(56, 189, 248, 0.15); color: #38bdf8;">${this.escapeHtml(m.status || 'PASSED')}</span>
                          </div>
                          <span style="font-family: 'JetBrains Mono', monospace; font-size: 0.75rem; color: #94a3b8;">${m.performedAt ? new Date(m.performedAt).toLocaleString() : ''}</span>
                        </div>
                        <div style="font-size: 0.78rem; color: #cbd5e1; margin-bottom: 0.35rem;">
                          Technician: <strong>${this.escapeHtml(m.performedByStaffName || 'Specialist')}</strong>
                          ${m.cost !== null && m.cost !== undefined ? ` • Cost: <span style="color: #34d399; font-family: 'JetBrains Mono', monospace;">$${Number(m.cost).toFixed(2)}</span>` : ''}
                        </div>
                        ${m.partsReplaced ? `
                          <div style="font-size: 0.73rem; color: #94a3b8; margin-bottom: 0.35rem;">
                            Parts Replaced: <em>${this.escapeHtml(m.partsReplaced)}</em>
                          </div>
                        ` : ''}
                        <div style="font-size: 0.78rem; color: #f8fafc; background: rgba(255, 255, 255, 0.02); padding: 0.4rem 0.6rem; border-radius: 4px;">
                          ${this.escapeHtml(m.remarks || 'Routine service protocol completed.')}
                        </div>
                      </div>
                    `).join('')}
                  </div>
                `}
              </div>
            </div>

            <div class="eq-modal-footer">
              <button type="button" class="eq-btn-sm" id="hist-done-btn">Close</button>
            </div>
          </div>
        </div>
      `;

      const closeModal = () => { modalContainer.innerHTML = ''; };
      document.getElementById('hist-close-btn').addEventListener('click', closeModal);
      document.getElementById('hist-done-btn').addEventListener('click', closeModal);
      const backdrop = document.getElementById('hist-modal-backdrop');
      if (backdrop) {
        backdrop.addEventListener('click', (e) => {
          if (e.target === backdrop) closeModal();
        });
      }
    } catch (err) {
      this.showToast(err.message, 'error');
    }
  }

  switchHistTab(tab) {
    const auditTab = document.getElementById('hist-tab-audit');
    const maintTab = document.getElementById('hist-tab-maint');
    const auditBtn = document.getElementById('tab-audit-btn');
    const maintBtn = document.getElementById('tab-maint-btn');

    if (tab === 'audit') {
      if (auditTab) auditTab.style.display = 'block';
      if (maintTab) maintTab.style.display = 'none';
      if (auditBtn) auditBtn.classList.add('active');
      if (maintBtn) maintBtn.classList.remove('active');
    } else {
      if (auditTab) auditTab.style.display = 'none';
      if (maintTab) maintTab.style.display = 'block';
      if (auditBtn) auditBtn.classList.remove('active');
      if (maintBtn) maintBtn.classList.add('active');
    }
  }

  // ==========================================================================
  // FLEET-WIDE AUDIT MODAL
  // ==========================================================================

  async openGlobalAuditModal() {
    try {
      const res = await fetch(`${this.apiBaseUrl}/equipment/history`, {
        headers: this.getHeaders()
      });
      if (!res.ok) throw new Error('Could not fetch global audit history');
      const list = (await res.json()).data || [];

      const modalContainer = document.getElementById('eq-modal-container');
      if (!modalContainer) return;

      modalContainer.innerHTML = `
        <div class="eq-modal-backdrop" id="global-hist-backdrop">
          <div class="eq-modal-dialog" style="max-width: 840px;">
            <div class="eq-modal-header">
              <div style="display: flex; align-items: center; gap: 0.6rem;">
                <div style="width: 32px; height: 32px; border-radius: 8px; background: rgba(56, 189, 248, 0.15); display: flex; align-items: center; justify-content: center; color: #38bdf8;">
                  <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"></circle><polyline points="12 6 12 12 16 14"></polyline></svg>
                </div>
                <div>
                  <h3 style="margin: 0; font-size: 1.15rem; color: #f8fafc;">Hospital Fleet-Wide Equipment Audit Trail</h3>
                  <div style="font-size: 0.75rem; color: #94a3b8;">Showing all chronological service & movement events across equipment inventory</div>
                </div>
              </div>
              <button class="eq-modal-close" id="global-hist-close">&times;</button>
            </div>

            <div class="eq-modal-body" style="max-height: 520px; overflow-y: auto;">
              ${list.length === 0 ? `
                <p style="text-align: center; color: #64748b; padding: 2rem;">No fleet audit events found.</p>
              ` : `
                <div class="eq-timeline">
                  ${list.map(h => `
                    <div class="eq-timeline-item">
                      <div class="eq-timeline-bullet"></div>
                      <div class="eq-timeline-header">
                        <span class="eq-timeline-action">
                          <span style="color: #38bdf8; font-family: 'JetBrains Mono', monospace;">${this.escapeHtml(h.equipmentCode || '')}</span> • ${this.escapeHtml(h.action ? h.action.replace(/_/g, ' ') : 'EVENT')}
                        </span>
                        <span class="eq-timeline-time">${(h.recordedAt || h.timestamp) ? new Date(h.recordedAt || h.timestamp).toLocaleString() : ''}</span>
                      </div>
                      <div class="eq-timeline-body">
                        <div style="display: flex; justify-content: space-between; font-size: 0.75rem; color: #94a3b8; margin-bottom: 0.35rem;">
                          <span>${this.escapeHtml(h.equipmentName || '')}</span>
                          <span>Staff: <strong style="color: #38bdf8;">${this.escapeHtml(h.performedBy || h.performedByStaffName || 'Biomedical Team')}</strong></span>
                        </div>
                        <div style="font-size: 0.73rem; color: #64748b; margin-bottom: 0.35rem;">
                          Status: ${h.previousStatus || 'N/A'} ➔ ${h.newStatus || 'N/A'} | Location: ${this.escapeHtml(h.previousLocation || 'N/A')} ➔ ${this.escapeHtml(h.newLocation || 'N/A')}
                        </div>
                        <div style="color: #f1f5f9; font-size: 0.78rem;">${this.escapeHtml(h.notes || '')}</div>
                      </div>
                    </div>
                  `).join('')}
                </div>
              `}
            </div>

            <div class="eq-modal-footer">
              <button type="button" class="eq-btn-sm" id="global-hist-done">Close</button>
            </div>
          </div>
        </div>
      `;

      const closeModal = () => { modalContainer.innerHTML = ''; };
      document.getElementById('global-hist-close').addEventListener('click', closeModal);
      document.getElementById('global-hist-done').addEventListener('click', closeModal);
      const backdrop = document.getElementById('global-hist-backdrop');
      if (backdrop) {
        backdrop.addEventListener('click', (e) => {
          if (e.target === backdrop) closeModal();
        });
      }
    } catch (err) {
      this.showToast(err.message, 'error');
    }
  }

  // ==========================================================================
  // QR ASSET STICKER MODAL
  // ==========================================================================

  async openQrModal(equipmentId) {
    try {
      const res = await fetch(`${this.apiBaseUrl}/equipment/${equipmentId}`, {
        headers: this.getHeaders()
      });
      if (!res.ok) throw new Error('Could not fetch equipment details');
      const eq = (await res.json()).data;

      const modalContainer = document.getElementById('eq-modal-container');
      if (!modalContainer) return;

      const qrCode = eq.qrCodeIdentifier || ('EQUIP-' + eq.equipmentCode);

      modalContainer.innerHTML = `
        <div class="eq-modal-backdrop" id="qr-modal-backdrop">
          <div class="eq-modal-dialog" style="max-width: 480px; text-align: center;">
            <div class="eq-modal-header" style="justify-content: space-between;">
              <h3 style="margin: 0; font-size: 1.15rem; color: #f8fafc;">Clinical Asset QR Sticker</h3>
              <button class="eq-modal-close" id="qr-close-btn">&times;</button>
            </div>

            <div class="eq-modal-body" style="display: flex; flex-direction: column; align-items: center; gap: 1rem; padding: 1.5rem 1rem;">
              <!-- Physical Clinical Asset Sticker Frame -->
              <div id="printable-asset-sticker" style="background: #ffffff; color: #0f172a; border-radius: 8px; padding: 1.25rem; width: 100%; max-width: 320px; box-shadow: 0 10px 25px rgba(0,0,0,0.5); border: 2px solid #0284c7; text-align: center;">
                <div style="font-size: 0.72rem; font-weight: 800; letter-spacing: 0.08em; color: #0284c7; text-transform: uppercase;">SMART HOSPITAL HYGIENE</div>
                <div style="font-size: 0.95rem; font-weight: 800; margin: 0.2rem 0; color: #0f172a;">${this.escapeHtml(eq.name)}</div>
                <div style="font-family: 'JetBrains Mono', monospace; font-size: 0.8rem; font-weight: 700; color: #64748b; margin-bottom: 0.6rem;">${this.escapeHtml(eq.equipmentCode)}</div>

                <div id="asset-qr-box" style="display: flex; justify-content: center; align-items: center; min-height: 180px; margin: 0.5rem 0;">
                  <!-- Rendered via HospitalQrEngine -->
                </div>

                <div style="font-family: 'JetBrains Mono', monospace; font-size: 0.8rem; font-weight: 800; letter-spacing: 0.05em; color: #0f172a; margin-top: 0.4rem;">
                  ${this.escapeHtml(qrCode)}
                </div>
                <div style="font-size: 0.68rem; color: #475569; margin-top: 0.2rem;">
                  Scan via Platform to Verify Readiness & Maintenance
                </div>
              </div>
            </div>

            <div class="eq-modal-footer" style="justify-content: center; gap: 0.75rem;">
              <button type="button" class="eq-btn-sm" id="qr-print-btn">
                <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="6 9 6 2 18 2 18 9"></polyline><path d="M6 18H4a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2h-2"></path><rect x="6" y="14" width="12" height="8"></rect></svg>
                Print Sticker
              </button>
              <button type="button" class="eq-btn-sm eq-btn-primary" id="qr-done-btn">Done</button>
            </div>
          </div>
        </div>
      `;

      // Render QR code
      const box = document.getElementById('asset-qr-box');
      if (box && window.HospitalQR && typeof window.HospitalQR.generateSvg === 'function') {
        box.innerHTML = window.HospitalQR.generateSvg(qrCode, 170);
      }

      const closeModal = () => { modalContainer.innerHTML = ''; };
      document.getElementById('qr-close-btn').addEventListener('click', closeModal);
      document.getElementById('qr-done-btn').addEventListener('click', closeModal);
      document.getElementById('qr-print-btn').addEventListener('click', () => {
        window.print();
      });

      const backdrop = document.getElementById('qr-modal-backdrop');
      if (backdrop) {
        backdrop.addEventListener('click', (e) => {
          if (e.target === backdrop) closeModal();
        });
      }
    } catch (err) {
      this.showToast(err.message, 'error');
    }
  }

  // ==========================================================================
  // DECOMMISSION & RETIRE
  // ==========================================================================

  async confirmRetire(equipmentId) {
    const eq = this.equipmentList.find(e => e.equipmentId === equipmentId);
    const code = eq ? eq.equipmentCode : `#${equipmentId}`;
    if (!confirm(`Are you sure you want to decommission and retire ${code}? This will archive the unit and remove it from active clinical deployment.`)) {
      return;
    }

    try {
      const res = await fetch(`${this.apiBaseUrl}/equipment/${equipmentId}`, {
        method: 'DELETE',
        headers: this.getHeaders()
      });

      if (!res.ok) throw new Error('Decommissioning failed');
      this.showToast(`Equipment ${code} decommissioned successfully.`, 'info');
      await Promise.all([this.loadStats(), this.loadEquipment()]);
    } catch (err) {
      this.showToast(err.message, 'error');
    }
  }

  // ==========================================================================
  // TOAST NOTIFICATIONS
  // ==========================================================================

  showToast(message, type = 'info') {
    let container = document.getElementById('toast-container');
    if (!container) {
      container = document.createElement('div');
      container.id = 'toast-container';
      container.className = 'toast-container';
      document.body.appendChild(container);
    }

    const toast = document.createElement('div');
    toast.className = `toast toast-${type}`;
    toast.style.cssText = `
      background: rgba(15, 23, 42, 0.95);
      backdrop-filter: blur(12px);
      border: 1px solid ${type === 'error' ? '#ef4444' : (type === 'success' ? '#10b981' : (type === 'warning' ? '#f59e0b' : '#38bdf8'))};
      color: #f8fafc;
      padding: 0.75rem 1.1rem;
      border-radius: 8px;
      font-size: 0.85rem;
      font-weight: 500;
      box-shadow: 0 10px 25px rgba(0,0,0,0.5);
      margin-bottom: 0.5rem;
      display: flex;
      align-items: center;
      gap: 0.6rem;
      animation: fadeIn 0.25s ease;
    `;

    const icon = type === 'error' ? '❌' : (type === 'success' ? '✅' : (type === 'warning' ? '⚠️' : 'ℹ️'));
    toast.innerHTML = `<span>${icon}</span> <span>${this.escapeHtml(message)}</span>`;
    container.appendChild(toast);

    setTimeout(() => {
      toast.style.opacity = '0';
      toast.style.transition = 'opacity 0.3s ease';
      setTimeout(() => toast.remove(), 300);
    }, 4500);
  }

  escapeHtml(str) {
    if (!str) return '';
    return String(str)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#039;');
  }
}

// Global modal styling injection if not loaded
(function injectEquipmentModalStyles() {
  if (document.getElementById('eq-modal-styles')) return;
  const style = document.createElement('style');
  style.id = 'eq-modal-styles';
  style.textContent = `
    .eq-modal-backdrop {
      position: fixed;
      top: 0;
      left: 0;
      width: 100vw;
      height: 100vh;
      background: rgba(0, 0, 0, 0.75);
      backdrop-filter: blur(8px);
      -webkit-backdrop-filter: blur(8px);
      display: flex;
      align-items: center;
      justify-content: center;
      z-index: 9999;
      padding: 1rem;
      animation: fadeIn 0.2s ease;
    }
    .eq-modal-dialog {
      background: #0b1324;
      border: 1px solid rgba(255, 255, 255, 0.12);
      border-radius: 14px;
      width: 100%;
      max-width: 660px;
      max-height: 90vh;
      overflow-y: auto;
      box-shadow: 0 25px 50px -12px rgba(0, 0, 0, 0.7);
      display: flex;
      flex-direction: column;
    }
    .eq-modal-header {
      padding: 1.25rem 1.5rem;
      border-bottom: 1px solid rgba(255, 255, 255, 0.08);
      display: flex;
      align-items: center;
      justify-content: space-between;
    }
    .eq-modal-close {
      background: none;
      border: none;
      color: #94a3b8;
      font-size: 1.5rem;
      cursor: pointer;
      line-height: 1;
      padding: 0.2rem 0.5rem;
      border-radius: 4px;
    }
    .eq-modal-close:hover { color: #f1f5f9; background: rgba(255, 255, 255, 0.08); }
    .eq-modal-body { padding: 1.25rem 1.5rem; flex: 1; }
    .eq-modal-footer {
      padding: 1rem 1.5rem;
      border-top: 1px solid rgba(255, 255, 255, 0.08);
      display: flex;
      align-items: center;
      justify-content: flex-end;
      gap: 0.75rem;
    }
    .eq-form-grid {
      display: grid;
      grid-template-columns: 1fr 1fr;
      gap: 1rem;
    }
    .eq-form-group {
      display: flex;
      flex-direction: column;
      gap: 0.35rem;
    }
    .eq-form-group label {
      font-size: 0.78rem;
      font-weight: 600;
      color: #94a3b8;
      text-transform: uppercase;
      letter-spacing: 0.04em;
    }
    .eq-input, .eq-select, .eq-textarea {
      background: rgba(2, 6, 23, 0.7);
      border: 1px solid rgba(255, 255, 255, 0.12);
      border-radius: 6px;
      color: #f8fafc;
      padding: 0.55rem 0.75rem;
      font-size: 0.85rem;
      font-family: inherit;
    }
    .eq-input:focus, .eq-select:focus, .eq-textarea:focus {
      outline: none;
      border-color: #38bdf8;
      box-shadow: 0 0 0 2px rgba(56, 189, 248, 0.2);
    }
    .eq-input.mono { font-family: 'JetBrains Mono', monospace; }
  `;
  document.head.appendChild(style);
})();

// Export globally
if (typeof window !== 'undefined') {
  window.HospitalEquipmentManager = HospitalEquipmentManager;
}
