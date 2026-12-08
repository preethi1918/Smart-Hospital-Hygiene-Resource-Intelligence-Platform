/**
 * Unified Navigation Sidebar, Auth Client & Reusable UI Kit
 * Shared cleanly across all 20 screens of Smart Hospital Platform
 */
(function () {
  const TOKEN_KEY = 'sh_jwt_token';
  const LEGACY_TOKEN_KEY = 'token';
  const USER_KEY = 'sh_current_user';

  const NAV_SECTIONS = [
    {
      label: 'Command Center',
      items: [
        { title: 'Smart Dashboard', href: '/', icon: '📊', match: ['/', '/index.html'] },
        { title: 'Smart Alerts', href: '/alerts', icon: '🚨', match: ['/alerts', '/alerts.html'], badgeId: 'sh-sidebar-alert-badge' }
      ]
    },
    {
      label: 'Facility Structure',
      items: [
        { title: 'Hospitals', href: '/structure?tab=hospitals', icon: '🏥', tab: 'hospitals' },
        { title: 'Wards', href: '/structure?tab=wards', icon: '🩺', tab: 'wards' },
        { title: 'Rooms', href: '/structure?tab=rooms', icon: '🚪', tab: 'rooms' },
        { title: 'Beds', href: '/structure?tab=beds', icon: '🛏️', tab: 'beds' },
        { title: 'Room Readiness', href: '/readiness', icon: '✅', match: ['/readiness', '/readiness.html'] },
        { title: 'Medical Equipment', href: '/equipment', icon: '🩺', match: ['/equipment', '/equipment.html'] }
      ]
    },
    {
      label: 'Hygiene & Resources',
      items: [
        { title: 'Cleaning & Checklists', href: '/cleaning', icon: '🧹', match: ['/cleaning', '/cleaning.html'] },
        { title: 'Linen Lifecycle', href: '/linen', icon: '🧺', match: ['/linen', '/linen.html'] },
        { title: 'QR Asset Registry', href: '/qr', icon: '🏷️', match: ['/qr', '/qr.html'] },
        { title: 'QR Scanner Terminal', href: '/scan', icon: '📷', match: ['/scan', '/scan.html'] },
        { title: 'Maintenance & Faults', href: '/maintenance', icon: '🔧', match: ['/maintenance', '/maintenance.html'] },
        { title: 'Consumable Inventory', href: '/inventory', icon: '📦', match: ['/inventory', '/inventory.html'] },
        { title: 'Biomedical Waste', href: '/waste', icon: '☣️', match: ['/waste', '/waste.html'] }
      ]
    },
    {
      label: 'Workforce & Intelligence',
      items: [
        { title: 'Staff & Tasks', href: '/staff', icon: '👩‍⚕️', match: ['/staff', '/staff.html'] },
        { title: 'Hygiene & Ops Analytics', href: '/analytics', icon: '📈', match: ['/analytics', '/analytics.html'] },
        { title: 'AI/ML Predictions', href: '/predictions', icon: '🧠', match: ['/predictions', '/predictions.html'] }
      ]
    },
    {
      label: 'Governance',
      items: [
        { title: 'Digital Audit Trail', href: '/audit', icon: '📜', match: ['/audit', '/audit.html'] },
        { title: 'System Settings', href: '/settings', icon: '⚙️', match: ['/settings', '/settings.html'] },
        { title: 'Account & Sign In', href: '/login', icon: '🔐', match: ['/login', '/login.html'] }
      ]
    }
  ];

  function getToken() {
    return localStorage.getItem(TOKEN_KEY) || localStorage.getItem(LEGACY_TOKEN_KEY) || '';
  }

  function setSession(authData) {
    if (!authData || !authData.token) return;
    localStorage.setItem(TOKEN_KEY, authData.token);
    localStorage.setItem(LEGACY_TOKEN_KEY, authData.token);
    localStorage.setItem(USER_KEY, JSON.stringify({
      userId: authData.userId,
      employeeId: authData.employeeId,
      email: authData.email,
      firstName: authData.firstName,
      lastName: authData.lastName,
      fullName: [authData.firstName, authData.lastName].filter(Boolean).join(' ') || authData.email,
      department: authData.department,
      roleCode: authData.roleCode
    }));
    sessionStorage.removeItem('sh_logged_out');
  }

  function getCurrentUser() {
    try {
      const raw = localStorage.getItem(USER_KEY);
      return raw ? JSON.parse(raw) : null;
    } catch (_) {
      return null;
    }
  }

  function logout() {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(LEGACY_TOKEN_KEY);
    localStorage.removeItem(USER_KEY);
    sessionStorage.setItem('sh_logged_out', 'true');
    window.location.href = '/login';
  }

  async function apiFetch(url, options) {
    const opts = Object.assign({ method: 'GET' }, options || {});
    const headers = Object.assign({}, opts.headers || {});
    const token = getToken();
    if (token && !headers['Authorization']) {
      headers['Authorization'] = 'Bearer ' + token;
    }
    if (opts.body && typeof opts.body === 'object' && !(opts.body instanceof FormData)) {
      headers['Content-Type'] = 'application/json';
      opts.body = JSON.stringify(opts.body);
    }
    opts.headers = headers;

    const resp = await fetch(url, opts);
    let json = null;
    try {
      json = await resp.json();
    } catch (_) {
      json = { success: resp.ok, message: resp.statusText };
    }

    if (resp.status === 401) {
      if (!window.location.pathname.includes('login')) {
        toast('Session expired or authentication required. Please sign in.', 'warning');
      }
      throw new Error((json && json.message) || 'Authentication required (401)');
    }
    if (!resp.ok || (json && json.success === false)) {
      throw new Error((json && json.message) || ('Request failed with HTTP ' + resp.status));
    }
    return json;
  }

  function ensureAuthOrRedirect() {
    const path = window.location.pathname;
    if (path.includes('login')) return true;
    if (!getToken()) {
      window.location.href = '/login?next=' + encodeURIComponent(path + window.location.search);
      return false;
    }
    return true;
  }

  function toast(message, type) {
    let container = document.getElementById('toast-container');
    if (!container) {
      container = document.createElement('div');
      container.id = 'toast-container';
      container.className = 'toast-container';
      container.style.cssText = 'position:fixed;bottom:1.2rem;right:1.2rem;z-index:2000;display:flex;flex-direction:column;gap:0.5rem;';
      document.body.appendChild(container);
    }
    const el = document.createElement('div');
    const bgMap = {
      success: 'rgba(16, 185, 129, 0.94)',
      warning: 'rgba(245, 158, 11, 0.94)',
      error: 'rgba(239, 68, 68, 0.94)',
      info: 'rgba(14, 165, 233, 0.94)'
    };
    el.style.cssText = `background:${bgMap[type] || bgMap.info};color:#fff;padding:0.75rem 1.05rem;border-radius:10px;font-size:0.84rem;font-weight:600;box-shadow:0 10px 28px rgba(0,0,0,0.4);max-width:380px;`;
    el.textContent = message;
    container.appendChild(el);
    setTimeout(() => el.remove(), 4200);
  }

  function badgeClassFor(val) {
    const s = String(val || '').toUpperCase();
    if (['READY_FOR_USE', 'CLEAN', 'AVAILABLE', 'AVAILABLE_STERILE', 'ADEQUATE', 'COMPLETED', 'VERIFIED', 'RESOLVED', 'ACTIVE', 'ONLINE', 'STABLE', 'DISPOSED', 'LOW', 'NORMAL', 'VACANT_CLEAN', 'ACTIVE_NORMAL', 'SUCCESSFUL_PASSED'].some(k => s.includes(k))) {
      return 'sh-badge sh-badge-ok';
    }
    if (['CRITICAL', 'OVERDUE', 'DAMAGED', 'DETERIORATING', 'SPILL', 'FAILED', 'REJECTED', 'MALFUNCTION', 'DEPLETED'].some(k => s.includes(k))) {
      return 'sh-badge sh-badge-danger';
    }
    if (['WARNING', 'LOW_STOCK', 'AT_RISK', 'PENDING', 'IN_PROGRESS', 'DIRTY', 'NEEDS', 'DUE_FOR', 'MEDIUM', 'HIGH', 'MAINTENANCE', 'REORDER'].some(k => s.includes(k))) {
      return 'sh-badge sh-badge-warn';
    }
    return 'sh-badge sh-badge-info';
  }

  function formatDateTime(iso) {
    if (!iso) return '—';
    try {
      return new Date(iso).toLocaleString();
    } catch (_) {
      return String(iso);
    }
  }

  function escapeHtml(str) {
    return String(str == null ? '' : str)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;');
  }

  function isNavActive(item) {
    const path = window.location.pathname;
    const params = new URLSearchParams(window.location.search);
    const tab = params.get('tab');
    if (item.tab) {
      const onStructure = path === '/structure' || path === '/structure.html';
      if (!onStructure) return false;
      return (tab || 'hospitals').toLowerCase() === item.tab;
    }
    if (!item.match) return false;
    return item.match.includes(path);
  }

  function mountSidebar() {
    if (window.location.pathname.includes('login')) return;
    if (document.getElementById('sh-sidebar')) return;

    document.body.classList.add('has-sh-sidebar');
    const user = getCurrentUser();
    const displayName = user ? (user.fullName || user.email) : 'Guest Session';
    const roleLabel = user ? user.roleCode : 'SIGN IN REQUIRED';

    const aside = document.createElement('aside');
    aside.id = 'sh-sidebar';
    aside.className = 'sh-sidebar';

    let navHtml = '';
    for (const sec of NAV_SECTIONS) {
      navHtml += `<div class="sh-nav-section">${sec.label}</div>`;
      for (const item of sec.items) {
        const active = isNavActive(item) ? ' active' : '';
        const badgeHtml = item.badgeId ? `<span class="sh-nav-badge" id="${item.badgeId}" style="display:none;">0</span>` : '';
        navHtml += `
          <a href="${item.href}" class="sh-nav-link${active}">
            <span class="sh-nav-left">
              <span class="sh-nav-icon">${item.icon}</span>
              <span>${item.title}</span>
            </span>
            ${badgeHtml}
          </a>`;
      }
    }

    aside.innerHTML = `
      <div class="sh-sidebar-brand">
        <div class="sh-sidebar-logo">SH</div>
        <div class="sh-sidebar-title">
          <strong>Smart Hospital</strong>
          <span>HYGIENE & RESOURCE AI</span>
        </div>
      </div>
      <nav class="sh-sidebar-nav">${navHtml}</nav>
      <div class="sh-sidebar-footer">
        <div class="sh-user-card">
          <div class="sh-user-info">
            <div class="sh-user-name">${escapeHtml(displayName)}</div>
            <div class="sh-user-role">${escapeHtml(roleLabel)}</div>
          </div>
          ${user
            ? `<button class="sh-logout-btn" id="sh-btn-logout">Sign Out</button>`
            : `<a href="/login" class="sh-btn sh-btn-primary" style="padding:0.3rem 0.6rem;font-size:0.72rem;text-decoration:none;">Sign In</a>`}
        </div>
      </div>
    `;

    document.body.prepend(aside);

    const toggleBtn = document.createElement('button');
    toggleBtn.className = 'sh-mobile-toggle';
    toggleBtn.id = 'sh-mobile-menu-toggle';
    toggleBtn.textContent = '☰ Menu';
    toggleBtn.addEventListener('click', () => aside.classList.toggle('open'));
    document.body.appendChild(toggleBtn);

    const logoutBtn = document.getElementById('sh-btn-logout');
    if (logoutBtn) logoutBtn.addEventListener('click', logout);

    // Fetch live active alerts badge if authenticated
    if (getToken()) {
      fetch('/api/system-alerts/stats', {
        headers: { Authorization: 'Bearer ' + getToken() }
      }).then(r => r.ok ? r.json() : null).then(res => {
        if (res && res.data) {
          const open = (res.data.activeCount || 0) + (res.data.acknowledgedCount || 0);
          const badge = document.getElementById('sh-sidebar-alert-badge');
          if (badge && open > 0) {
            badge.textContent = String(open);
            badge.style.display = 'inline-block';
          }
        }
      }).catch(() => {});
    }
  }

  function applyStructureTabFromQuery() {
    if (!(window.location.pathname === '/structure' || window.location.pathname === '/structure.html')) return;
    const tab = (new URLSearchParams(window.location.search).get('tab') || '').toLowerCase();
    if (!tab) return;
    setTimeout(() => {
      const mgr = window.structureManager;
      if (mgr && typeof mgr.switchTab === 'function') {
        mgr.switchTab(tab);
        return;
      }
      const btn = Array.from(document.querySelectorAll('button')).find(b =>
        b.textContent.toLowerCase().includes(tab));
      if (btn) btn.click();
    }, 350);
  }

  document.addEventListener('DOMContentLoaded', () => {
    mountSidebar();
    applyStructureTabFromQuery();
  });

  window.SH = {
    getToken,
    setSession,
    getCurrentUser,
    logout,
    apiFetch,
    ensureAuthOrRedirect,
    toast,
    badgeClassFor,
    formatDateTime,
    escapeHtml
  };
})();
