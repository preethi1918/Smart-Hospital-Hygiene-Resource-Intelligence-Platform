/**
 * Automated Verification Suite for Medical Equipment & Maintenance Intelligence Module
 * Tests:
 * 1. Auth Handshake (JWT Token)
 * 2. Equipment Stats API (/api/equipment/stats)
 * 3. Equipment Inventory Fetching (/api/equipment)
 * 4. Multi-Category & Status Filtering
 * 5. Equipment Registration (/api/equipment POST)
 * 6. Equipment Identification (/api/equipment/search/{identifier})
 * 7. Equipment Profile Update (/api/equipment/{id} PUT)
 * 8. Maintenance Service Recording (/api/equipment/{id}/maintenance POST)
 * 9. Maintenance Log Retrieval (/api/equipment/{id}/maintenance GET)
 * 10. Audit History Timeline (/api/equipment/{id}/history GET & /api/equipment/history GET)
 * 11. Automated Overdue Maintenance Scanning (/api/equipment/detect-maintenance-due POST)
 * 12. QR Code Lookup Integration (/api/qr/lookup/{qrCode})
 * 13. Express Web Proxy & Static Asset Availability (/equipment, /css/equipment.css, /js/equipmentManager.js)
 */

const http = require('http');

const API_BASE = 'http://localhost:8080';
const NODE_BASE = 'http://localhost:3000';

function httpRequest(url, options = {}, postData = null) {
  return new Promise((resolve, reject) => {
    const parsed = new URL(url);
    const reqOptions = {
      hostname: parsed.hostname,
      port: parsed.port,
      path: parsed.pathname + parsed.search,
      method: options.method || 'GET',
      headers: options.headers || {}
    };

    const req = http.request(reqOptions, (res) => {
      let data = '';
      res.on('data', chunk => data += chunk);
      res.on('end', () => {
        let json = null;
        try {
          json = JSON.parse(data);
        } catch (e) {
          json = data;
        }
        resolve({ statusCode: res.statusCode, headers: res.headers, body: json });
      });
    });

    req.on('error', reject);
    if (postData) {
      const payload = typeof postData === 'object' ? JSON.stringify(postData) : postData;
      req.setHeader('Content-Type', 'application/json');
      req.setHeader('Content-Length', Buffer.byteLength(payload));
      req.write(payload);
    }
    req.end();
  });
}

let passed = 0;
let failed = 0;

function assert(condition, message) {
  if (condition) {
    console.log(`  ✅ PASS: ${message}`);
    passed++;
  } else {
    console.error(`  ❌ FAIL: ${message}`);
    failed++;
  }
}

async function runEquipmentSuite() {
  console.log('================================================================');
  console.log('🩺 RUNNING MEDICAL EQUIPMENT & MAINTENANCE INTELLIGENCE SUITE');
  console.log('================================================================\n');

  try {
    // Test 1: Authentication Handshake
    console.log('📌 Test 1: Authenticating Biomedical Admin Staff...');
    const authRes = await httpRequest(`${API_BASE}/api/auth/login`, { method: 'POST' }, {
      email: 'admin@hospital.com',
      password: 'Admin@123456'
    });
    assert(authRes.statusCode === 200, `Login returns HTTP 200 (Got: ${authRes.statusCode})`);
    const token = authRes.body?.data?.token;
    assert(!!token, 'JWT Token successfully acquired');
    const authHeaders = { 'Authorization': `Bearer ${token}` };

    // Test 2: Equipment Analytics & Fleet KPI Stats
    console.log('\n📌 Test 2: Verifying Fleet Analytics & KPI Metrics...');
    const statsRes = await httpRequest(`${API_BASE}/api/equipment/stats`, { headers: authHeaders });
    assert(statsRes.statusCode === 200, 'Equipment stats returned HTTP 200');
    const stats = statsRes.body?.data || {};
    assert(stats.totalEquipment !== undefined, `Total fleet equipment count present: ${stats.totalEquipment}`);
    assert(stats.availableCount !== undefined, `Available units count: ${stats.availableCount}`);
    assert(stats.maintenanceCount !== undefined, `Maintenance units count: ${stats.maintenanceCount}`);
    assert(stats.overdueMaintenanceCount !== undefined, `Overdue maintenance units count: ${stats.overdueMaintenanceCount}`);

    // Test 3: Equipment Inventory Retrieval
    console.log('\n📌 Test 3: Retrieving Medical Equipment Inventory...');
    const listRes = await httpRequest(`${API_BASE}/api/equipment`, { headers: authHeaders });
    assert(listRes.statusCode === 200, 'Equipment catalog retrieved successfully');
    const equipmentList = listRes.body?.data || [];
    assert(equipmentList.length >= 5, `Retrieved at least 5 baseline equipment units (Found: ${equipmentList.length})`);

    const sample = equipmentList[0];
    assert(!!sample.equipmentId, `Equipment contains equipmentId: ${sample.equipmentId}`);
    assert(!!sample.equipmentCode, `Equipment contains equipmentCode: ${sample.equipmentCode}`);
    assert(!!sample.name, `Equipment contains name: ${sample.name}`);
    assert(!!sample.category, `Equipment contains category: ${sample.category}`);
    assert(!!sample.status, `Equipment contains status: ${sample.status}`);
    assert(!!sample.condition, `Equipment contains condition: ${sample.condition}`);
    assert(sample.nextMaintenanceDue !== undefined, `Next maintenance date present: ${sample.nextMaintenanceDue}`);

    // Test 4: Category and Status Filtering
    console.log('\n📌 Test 4: Testing Category & Status Query Filtering...');
    const ventRes = await httpRequest(`${API_BASE}/api/equipment?category=VENTILATOR`, { headers: authHeaders });
    assert(ventRes.statusCode === 200, 'Filtered by category=VENTILATOR HTTP 200');
    const ventilators = ventRes.body?.data || [];
    assert(ventilators.every(e => e.category === 'VENTILATOR'), 'All returned units belong to category VENTILATOR');

    const availRes = await httpRequest(`${API_BASE}/api/equipment?status=AVAILABLE`, { headers: authHeaders });
    assert(availRes.statusCode === 200, 'Filtered by status=AVAILABLE HTTP 200');
    const availables = availRes.body?.data || [];
    assert(availables.every(e => e.status === 'AVAILABLE'), 'All returned units have status AVAILABLE');

    // Test 5: Register New Equipment Unit
    console.log('\n📌 Test 5: Registering New Clinical Equipment Unit...');
    const testCode = 'EQ-TEST-' + Math.floor(1000 + Math.random() * 9000);
    const newEqPayload = {
      equipmentCode: testCode,
      name: 'Automated External Defibrillator Pro',
      category: 'DEFIBRILLATOR',
      serialNumber: 'SN-TEST-8812',
      modelNumber: 'AED-PLUS-2026',
      manufacturer: 'Zoll Medical',
      status: 'AVAILABLE',
      condition: 'EXCELLENT',
      locationName: 'Cardiology Crash Cart 1',
      purchaseDate: '2026-01-10',
      nextMaintenanceDue: '2026-12-01',
      notes: 'Biphasic waveform with real CPR feedback sensor'
    };

    const createRes = await httpRequest(`${API_BASE}/api/equipment`, { method: 'POST', headers: authHeaders }, newEqPayload);
    assert(createRes.statusCode === 201, `Equipment registration returned HTTP 201 (Got: ${createRes.statusCode})`);
    const created = createRes.body?.data || {};
    assert(created.equipmentCode === testCode, `Registered with code: ${created.equipmentCode}`);
    const createdId = created.equipmentId;

    // Test 6: Search / Lookup by Identifier
    console.log('\n📌 Test 6: Identifier Lookup via Code and QR Tag...');
    const searchRes = await httpRequest(`${API_BASE}/api/equipment/search/${testCode}`, { headers: authHeaders });
    assert(searchRes.statusCode === 200, `Equipment successfully resolved by code ${testCode}`);
    assert(searchRes.body?.data?.equipmentId === createdId, 'Resolved equipment ID matches');

    // Test 7: Update Equipment Profile
    console.log('\n📌 Test 7: Updating Equipment Profile...');
    const updatePayload = {
      equipmentCode: testCode,
      name: 'Automated External Defibrillator Pro (Relocated)',
      category: 'DEFIBRILLATOR',
      serialNumber: 'SN-TEST-8812',
      modelNumber: 'AED-PLUS-2026',
      manufacturer: 'Zoll Medical',
      status: 'IN_USE',
      condition: 'EXCELLENT',
      locationName: 'Emergency Trauma Room 1',
      purchaseDate: '2026-01-10',
      nextMaintenanceDue: '2026-12-01',
      notes: 'Deployed to Emergency Trauma Room 1 for active patient telemetry'
    };
    const updateRes = await httpRequest(`${API_BASE}/api/equipment/${createdId}`, { method: 'PUT', headers: authHeaders }, updatePayload);
    assert(updateRes.statusCode === 200, 'Equipment updated successfully');
    assert(updateRes.body?.data?.status === 'IN_USE', 'Status updated to IN_USE');
    assert(updateRes.body?.data?.locationName === 'Emergency Trauma Room 1', 'Location updated');

    // Test 8: Record Maintenance Service
    console.log('\n📌 Test 8: Recording Preventive Maintenance Service...');
    const maintPayload = {
      maintenanceType: 'PREVENTIVE_PLANNED',
      status: 'SUCCESSFUL_PASSED',
      performedByStaffName: 'Dr. Sarah Lin (Lead Bioengineer)',
      cost: 320.50,
      conditionAfter: 'EXCELLENT',
      nextScheduledDate: '2027-04-15',
      partsReplaced: 'Capacitor discharge bank, electro-pads set A',
      remarks: 'Quarterly shock energy delivery test: 200J delivered within 1.2% tolerance.'
    };
    const maintRes = await httpRequest(`${API_BASE}/api/equipment/${createdId}/maintenance`, { method: 'POST', headers: authHeaders }, maintPayload);
    assert(maintRes.statusCode === 201, `Maintenance log filed successfully (HTTP 201)`);
    assert(maintRes.body?.data?.status === 'SUCCESSFUL_PASSED', 'Maintenance status recorded as SUCCESSFUL_PASSED');

    // Test 9: Retrieve Maintenance Records for Equipment
    console.log('\n📌 Test 9: Retrieving Maintenance Service History...');
    const recordsRes = await httpRequest(`${API_BASE}/api/equipment/${createdId}/maintenance`, { headers: authHeaders });
    assert(recordsRes.statusCode === 200, 'Maintenance records retrieved HTTP 200');
    const records = recordsRes.body?.data || [];
    assert(records.length >= 1, `Found ${records.length} maintenance record(s)`);
    assert(records[0].performedByStaffName === 'Dr. Sarah Lin (Lead Bioengineer)', 'Technician name verified');

    // Test 10: Verify Lifecycle History Audit Trail
    console.log('\n📌 Test 10: Verifying Equipment Lifecycle Audit Trail...');
    const histRes = await httpRequest(`${API_BASE}/api/equipment/${createdId}/history`, { headers: authHeaders });
    assert(histRes.statusCode === 200, 'Audit history retrieved HTTP 200');
    const history = histRes.body?.data || [];
    assert(history.length >= 2, `Audit trail recorded at least 2 lifecycle events (Found: ${history.length})`);
    console.log(`   * Events recorded: ${history.map(h => h.action).join(' ➔ ')}`);

    const allHistRes = await httpRequest(`${API_BASE}/api/equipment/history`, { headers: authHeaders });
    assert(allHistRes.statusCode === 200, 'Global fleet audit history returned HTTP 200');
    assert((allHistRes.body?.data || []).length > 0, 'Global audit trail contains records');

    // Test 11: Auto-Detect Overdue Maintenance
    console.log('\n📌 Test 11: Triggering Automated Overdue Maintenance Scan...');
    const detectRes = await httpRequest(`${API_BASE}/api/equipment/detect-maintenance-due`, { method: 'POST', headers: authHeaders });
    assert(detectRes.statusCode === 200, 'Auto-detect maintenance scan executed HTTP 200');
    console.log(`   * Flagged units: ${(detectRes.body?.data || []).length}`);

    // Test 12: Zero-PHI QR Code Lookup
    console.log('\n📌 Test 12: Zero-PHI QR Code Lookup for Medical Equipment...');
    const qrRes = await httpRequest(`${API_BASE}/api/qr/lookup/EQUIP-501`, { headers: authHeaders });
    assert(qrRes.statusCode === 200, 'QR lookup for EQUIP-501 returned HTTP 200');
    assert(qrRes.body?.data?.resourceType === 'EQUIPMENT', 'Resource type correctly identified as EQUIPMENT');
    assert(!!qrRes.body?.data?.resourceName, `Resource Name: ${qrRes.body?.data?.resourceName}`);

    // Test 13: Express Web Proxy & Static Asset Endpoints
    console.log('\n📌 Test 13: Verifying Node / Express Web Proxy Routes...');
    const [pageRes, cssRes, jsRes, apiProxyRes] = await Promise.all([
      httpRequest(`${NODE_BASE}/equipment`),
      httpRequest(`${NODE_BASE}/css/equipment.css`),
      httpRequest(`${NODE_BASE}/js/equipmentManager.js`),
      httpRequest(`${NODE_BASE}/api/equipment`, { headers: authHeaders })
    ]);

    assert(pageRes.statusCode === 200, 'GET /equipment returns HTTP 200');
    assert(typeof pageRes.body === 'string' && pageRes.body.includes('HOSPITAL MEDICAL EQUIPMENT'), 'equipment.html HTML contains expected title');
    assert(cssRes.statusCode === 200, 'GET /css/equipment.css returns HTTP 200');
    assert(jsRes.statusCode === 200, 'GET /js/equipmentManager.js returns HTTP 200');
    assert(apiProxyRes.statusCode === 200, 'GET /api/equipment via Express proxy returns HTTP 200');

    console.log('\n================================================================');
    console.log(`🎉 TEST SUITE COMPLETE: ${passed} Passed, ${failed} Failed`);
    console.log('================================================================');

    if (failed > 0) {
      process.exit(1);
    }
  } catch (err) {
    console.error('\n❌ Unhandled error in test suite:', err);
    process.exit(1);
  }
}

runEquipmentSuite();
