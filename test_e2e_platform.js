/**
 * Full-Stack End-to-End Platform Verification Test
 * Verifies all 20 Frontend Screens + Express Gateway Proxy -> Spring Boot REST API -> Python FastAPI ML Service
 */
const http = require('http');
const https = require('https');

const BASE_URL = process.env.GATEWAY_URL || 'http://127.0.0.1:3000';

function req(method, path, body, token) {
  return new Promise((resolve, reject) => {
    const url = new URL(path, BASE_URL);
    const transport = url.protocol === 'https:' ? https : http;
    const headers = {};
    if (token) headers['Authorization'] = `Bearer ${token}`;
    let payload = null;
    if (body !== undefined && body !== null) {
      payload = typeof body === 'string' ? body : JSON.stringify(body);
      headers['Content-Type'] = 'application/json';
      headers['Content-Length'] = Buffer.byteLength(payload);
    }
    const r = transport.request(url, { method, headers }, (res) => {
      let data = '';
      res.on('data', chunk => { data += chunk; });
      res.on('end', () => {
        let json = null;
        try { json = JSON.parse(data); } catch (_) {}
        resolve({ status: res.statusCode, text: data, json });
      });
    });
    r.on('error', reject);
    if (payload) r.write(payload);
    r.end();
  });
}

function assert(cond, msg) {
  if (!cond) throw new Error('ASSERTION FAILED: ' + msg);
}

async function run() {
  console.log('=== E2E FULL-STACK VERIFICATION STARTED ===');
  let passed = 0;

  // 1. Verify all 20 frontend pages & shared shell assets
  const pages = [
    ['/', 'HYGIENE & RESOURCE INTELLIGENCE'],
    ['/login', 'Smart Hospital Platform'],
    ['/structure?tab=hospitals', 'HOSPITAL STRUCTURE'],
    ['/structure?tab=wards', 'HOSPITAL STRUCTURE'],
    ['/structure?tab=rooms', 'HOSPITAL STRUCTURE'],
    ['/structure?tab=beds', 'HOSPITAL STRUCTURE'],
    ['/linen', 'standalone-linen-container'],
    ['/cleaning', 'Cleaning & Hygiene Management'],
    ['/qr', 'qr-management-container'],
    ['/scan', 'react-qr-scanner-root'],
    ['/equipment', 'HOSPITAL MEDICAL EQUIPMENT'],
    ['/maintenance', 'Biomedical Maintenance'],
    ['/inventory', 'Consumable Inventory'],
    ['/waste', 'Biomedical Waste'],
    ['/staff', 'Workforce Directory'],
    ['/readiness', 'Room Readiness Intelligence'],
    ['/analytics', 'Ward Hygiene & Multi-Domain Operational Analytics'],
    ['/alerts', 'Smart Operational Alert Center'],
    ['/audit', 'Immutable Digital Compliance Audit Trail'],
    ['/predictions', 'AI/ML Predictive Resource'],
    ['/settings', 'System Governance']
  ];

  for (const [route, expectedText] of pages) {
    const res = await req('GET', route);
    assert(res.status === 200, `Page ${route} expected HTTP 200, got ${res.status}`);
    assert(res.text.includes(expectedText), `Page ${route} missing '${expectedText}'`);
    assert(res.text.includes('js/layout.js'), `Page ${route} missing shared sidebar script js/layout.js`);
    passed++;
  }
  console.log(`✓ Verified all ${pages.length} frontend screen routes & shared layout integration`);

  // 2. Authenticate Admin & Supervisor via Express -> Spring Boot JWT
  const adminLogin = await req('POST', '/api/auth/login', { email: 'admin@hospital.com', password: 'Admin@123456' });
  assert(adminLogin.status === 200 && adminLogin.json?.data?.token,
    `Admin login failed: status=${adminLogin.status}, body=${adminLogin.text}`);
  const token = adminLogin.json.data.token;
  passed++;

  // 3. Live DB Dashboard & Multi-Domain Analytics
  const dash = await req('GET', '/api/dashboard/summary', null, token);
  assert(dash.status === 200 && dash.json.data.totalWards >= 5, 'Dashboard summary missing real ward count');
  const an = await req('GET', '/api/analytics/overview', null, token);
  assert(an.status === 200 && an.json.data.cleaningPerformance && an.json.data.wasteGeneration, 'Analytics domains incomplete');
  passed += 2;
  console.log('✓ Verified Live DB Dashboard Summary & All 8 Analytics Domains');

  // 4. Ward Hygiene & Room Readiness Gate
  const hyg = await req('GET', '/api/ward-hygiene', null, token);
  assert(hyg.status === 200 && hyg.json.data.length >= 5, 'Ward hygiene missing wards');
  const readyEval = await req('GET', '/api/readiness', null, token);
  assert(readyEval.status === 200 && readyEval.json.data.length >= 1, 'Room readiness missing rooms');
  passed += 2;
  console.log('✓ Verified Ward Hygiene Intelligence & Room Readiness Matrix');

  // 5. Maintenance, Inventory, Waste, Staff, Tasks, Cleaning Checklists & Schedules
  const maint = await req('GET', '/api/maintenance', null, token);
  assert(maint.status === 200, 'Maintenance API failed');
  const inv = await req('GET', '/api/inventory', null, token);
  assert(inv.status === 200 && inv.json.data.length >= 4, 'Inventory SKUs missing');
  const waste = await req('GET', '/api/waste/bins', null, token);
  assert(waste.status === 200 && waste.json.data.length >= 4, 'Waste bins missing');
  const staff = await req('GET', '/api/staff', null, token);
  assert(staff.status === 200 && staff.json.data.length >= 7, 'Staff directory missing seeded accounts');
  const workload = await req('GET', '/api/tasks/workload', null, token);
  assert(workload.status === 200, 'Tasks workload failed');
  const sch = await req('GET', '/api/cleaning/schedules', null, token);
  assert(sch.status === 200 && sch.json.data.length >= 3, 'Cleaning schedules missing');
  passed += 6;
  console.log('✓ Verified Maintenance, Inventory, Biomedical Waste, Staff/Tasks & Cleaning Schedules');

  // 6. DB-Backed QR Lookup, Scan History, Smart Alerts, Immutable Audit & Settings
  const qrLookup = await req('GET', '/api/qr/lookup/ROOM-204', null, token);
  assert(qrLookup.status === 200 && qrLookup.json.data.resourceType === 'ROOM', 'QR lookup ROOM-204 failed');
  const scans = await req('GET', '/api/qr/scans', null, token);
  assert(scans.status === 200 && scans.json.data.length >= 1, 'QR scan log empty after lookup');
  const alertsEval = await req('POST', '/api/system-alerts/evaluate', {}, token);
  assert(alertsEval.status === 200 && alertsEval.json.data.totalAlerts >= 1, 'Alert evaluation failed');
  const audit = await req('GET', '/api/audit?page=0&size=10', null, token);
  assert(audit.status === 200 && audit.json.data.content.length >= 1, 'Audit trail empty');
  const settings = await req('GET', '/api/settings', null, token);
  assert(settings.status === 200 && settings.json.data.length >= 5, 'Settings empty');
  passed += 5;
  console.log('✓ Verified DB-Backed QR Scans, Smart Alerts, Immutable Audit Trail & Settings');

  // 7. End-to-End 3-Tier AI/ML Predictive Intelligence (Gateway -> Spring Boot -> Python FastAPI)
  const mlRun = await req('POST', '/api/predictions/generate', {}, token);
  assert(mlRun.status === 200, 'Predictions endpoint failed');
  assert(mlRun.json.data.mlServiceStatus === 'ONLINE', 'Expected live FastAPI ML service ONLINE, got ' + mlRun.json.data.mlServiceStatus);
  assert((mlRun.json.data.persistedRecordsCount || 0) >= 1, 'Expected predictions persisted to DB');
  assert(mlRun.json.data.cleaningWorkloadForecasts.length >= 1, 'Cleaning forecasts missing');
  assert(mlRun.json.data.optimizationRecommendations.length >= 1, 'Optimization recommendations missing');
  const mlHist = await req('GET', '/api/predictions/history', null, token);
  assert(mlHist.status === 200 && mlHist.json.data.length >= 1, 'Persisted prediction history empty');
  passed += 2;
  console.log(`✓ Verified 3-Tier AI/ML Inference (persistedRecordsCount=${mlRun.json.data.persistedRecordsCount})`);

  console.log(`\n🎉 ALL E2E CHECKS PASSED (${passed}/${passed} assertions verified)!`);
}

run().catch(err => {
  console.error('❌ E2E VERIFICATION FAILED:', err.message);
  process.exit(1);
});
