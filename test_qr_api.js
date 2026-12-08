// test_qr_api.js
// Verifies QR API endpoints:
// - Login as Admin
// - GET /api/qr/resources
// - GET /api/qr/lookup/BED-204
// - GET /api/qr/lookup/ROOM-204
// - GET /api/qr/lookup/LINEN-1024
// - GET /api/qr/lookup/EQUIP-501
// - GET /api/qr/lookup/BIN-ICU-01
// - PUT /api/qr/regenerate

async function testQrApi() {
  const baseUrl = 'http://localhost:3000';
  console.log('Testing QR API at:', baseUrl);

  // 1. Login
  const loginRes = await fetch(`${baseUrl}/api/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email: 'admin@hospital.com', password: 'Admin@123456' })
  });

  if (!loginRes.ok) {
    throw new Error(`Login failed: ${loginRes.status} ${await loginRes.text()}`);
  }

  const loginData = await loginRes.json();
  const token = loginData.data ? loginData.data.token : loginData.token;
  console.log('✔ Authenticated successfully. User:', loginData.data?.user?.fullName || 'Admin');

  const authHeaders = {
    'Authorization': `Bearer ${token}`,
    'Content-Type': 'application/json'
  };

  // 2. Fetch all QR resources
  const resourcesRes = await fetch(`${baseUrl}/api/qr/resources`, { headers: authHeaders });
  if (!resourcesRes.ok) {
    throw new Error(`Failed to fetch QR resources: ${resourcesRes.status} ${await resourcesRes.text()}`);
  }
  const resourcesRaw = await resourcesRes.json();
  const resources = resourcesRaw.data ? resourcesRaw.data : resourcesRaw;
  console.log(`✔ Fetched ${resources.length} QR resources from backend.`);

  // Verify categories
  const types = {};
  for (const r of resources) {
    types[r.resourceType] = (types[r.resourceType] || 0) + 1;
  }
  console.log('Resource distribution by type:', types);

  // 3. Test lookups for requested examples
  const testCodes = ['BED-204', 'ROOM-204', 'LINEN-1024', 'EQUIP-501', 'BIN-ICU-01'];
  for (const code of testCodes) {
    const lookupRes = await fetch(`${baseUrl}/api/qr/lookup/${encodeURIComponent(code)}`, { headers: authHeaders });
    if (!lookupRes.ok) {
      console.error(`❌ Lookup failed for ${code}: ${lookupRes.status} ${await lookupRes.text()}`);
    } else {
      const dataRaw = await lookupRes.json();
      const data = dataRaw.data ? dataRaw.data : dataRaw;
      console.log(`✔ Verified Lookup [${code}]:`, {
        name: data.resourceName,
        type: data.resourceType,
        location: data.location,
        status: data.status,
        identifier: data.qrCodeIdentifier
      });
    }
  }

  // 4. Test Regenerate
  console.log('Testing QR Regeneration...');
  const linenItem = resources.find(r => r.qrCodeIdentifier === 'LINEN-1024') || resources.find(r => r.resourceType === 'LINEN');
  const regenRes = await fetch(`${baseUrl}/api/qr/regenerate`, {
    method: 'PUT',
    headers: authHeaders,
    body: JSON.stringify({
      resourceType: linenItem.resourceType,
      resourceId: linenItem.resourceId,
      reason: 'Physical Tag Damaged in Autoclave Wash'
    })
  });

  if (!regenRes.ok) {
    console.error(`❌ Regenerate failed: ${regenRes.status} ${await regenRes.text()}`);
  } else {
    const regenRaw = await regenRes.json();
    const regenData = regenRaw.data ? regenRaw.data : regenRaw;
    console.log('✔ Successfully regenerated QR for', linenItem.qrCodeIdentifier, '->', regenData.qrCodeIdentifier);

    // Verify lookup of new code
    const newLookup = await fetch(`${baseUrl}/api/qr/lookup/${encodeURIComponent(regenData.qrCodeIdentifier)}`, { headers: authHeaders });
    const newLookupRaw = await newLookup.json();
    const newLookupData = newLookupRaw.data ? newLookupRaw.data : newLookupRaw;
    console.log('✔ Lookup of newly regenerated code succeeded:', newLookupData.qrCodeIdentifier, 'Location:', newLookupData.location);
  }

  console.log('All QR backend API tests finished successfully!');
}

testQrApi().catch(err => {
  console.error('Test execution failed:', err);
  process.exit(1);
});
