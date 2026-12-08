// Express + WebSocket Server
// Smart Hospital Hygiene & Resource Intelligence Platform

const express = require('express');
const http = require('http');
const https = require('https');
const path = require('path');
const cors = require('cors');
const { WebSocketServer } = require('ws');
const HospitalSimulationEngine = require('./simulationEngine');

const app = express();
const server = http.createServer(app);
const PORT = process.env.PORT || 3000;

app.set('trust proxy', 1);
app.use(cors());
app.use(express.json());
app.use(express.static(path.join(__dirname, '../public')));

// Spring Boot Backend Proxy (supports both HTTP and HTTPS upstream BACKEND_URL)
const BACKEND_URL = (process.env.BACKEND_URL || 'http://127.0.0.1:8080').replace(/\/+$/, '');
const BACKEND_TIMEOUT_MS = Number(process.env.BACKEND_TIMEOUT_MS || 65000);
function proxyToSpringBoot(req, res) {
  const targetUrl = new URL(req.originalUrl, BACKEND_URL);
  const transport = targetUrl.protocol === 'https:' ? https : http;
  const forwardHeaders = {
    ...req.headers,
    host: targetUrl.host
  };
  delete forwardHeaders.connection;
  delete forwardHeaders['content-length'];

  const proxyReq = transport.request(targetUrl, {
    method: req.method,
    headers: forwardHeaders,
    timeout: BACKEND_TIMEOUT_MS
  }, (proxyRes) => {
    res.writeHead(proxyRes.statusCode, proxyRes.headers);
    proxyRes.pipe(res);
  });

  proxyReq.on('timeout', () => {
    proxyReq.destroy(new Error(`Upstream Spring Boot request timed out after ${BACKEND_TIMEOUT_MS}ms`));
  });

  proxyReq.on('error', (err) => {
    console.error(`[Backend Proxy Error] ${req.method} ${req.originalUrl}:`, err.message);
    if (!res.headersSent) {
      res.status(502).json({
        timestamp: new Date().toISOString(),
        status: 502,
        success: false,
        message: `Failed to communicate with Spring Boot backend: ${err.message}`
      });
    }
  });

  if (['POST', 'PUT', 'PATCH'].includes(req.method) && req.body) {
    const bodyStr = typeof req.body === 'object' ? JSON.stringify(req.body) : String(req.body);
    proxyReq.setHeader('Content-Type', 'application/json');
    proxyReq.setHeader('Content-Length', Buffer.byteLength(bodyStr));
    proxyReq.write(bodyStr);
  }
  proxyReq.end();
}

// Express Gateway container health check (independent of backend cold start)
app.get(['/health', '/gateway-health'], (req, res) => {
  res.status(200).json({
    status: 'UP',
    service: 'smart-hospital-express-gateway',
    backendConfigured: Boolean(process.env.BACKEND_URL),
    timestamp: new Date().toISOString()
  });
});

// Intercept Spring Boot Structure, Linen, Equipment, Auth, QR, Cleaning, and Enterprise Module routes
app.use([
  '/api/hospitals*', '/api/buildings*', '/api/floors*', '/api/wards*', '/api/rooms*', '/api/beds*',
  '/api/linen*', '/api/equipment*', '/api/auth*', '/api/qr*', '/api/cleaning*',
  '/api/maintenance*', '/api/inventory*', '/api/waste*', '/api/tasks*', '/api/staff*',
  '/api/readiness*', '/api/ward-hygiene*', '/api/dashboard*', '/api/system-alerts*',
  '/api/audit*', '/api/analytics*', '/api/predictions*', '/api/settings*', '/api/operations*',
  '/api/health*'
], (req, res) => {
  proxyToSpringBoot(req, res);
});

// Initialize Hospital Simulation Engine state (tick loop only starts in standalone server mode)
let wss = null;
function broadcast(data) {
  if (!wss) return;
  const payload = JSON.stringify(data);
  wss.clients.forEach(client => {
    if (client.readyState === 1) { // 1 = OPEN
      client.send(payload);
    }
  });
}

const engine = new HospitalSimulationEngine(broadcast);

// REST API Endpoints
app.get('/api/status', (req, res) => {
  res.json({
    timestamp: new Date().toISOString(),
    zones: engine.zones,
    resources: engine.resources,
    alerts: engine.alerts,
    systemStats: engine.getSystemStats()
  });
});

app.get('/api/zones', (req, res) => {
  res.json(engine.zones);
});

app.get('/api/zones/:id', (req, res) => {
  const zone = engine.zones.find(z => z.id === req.params.id);
  if (!zone) return res.status(404).json({ error: 'Zone not found' });
  res.json(zone);
});

app.get('/api/alerts', (req, res) => {
  res.json(engine.alerts);
});

app.post('/api/alerts/:id/acknowledge', (req, res) => {
  const { staffName } = req.body;
  const alert = engine.acknowledgeAlert(req.params.id, staffName);
  if (!alert) return res.status(404).json({ error: 'Alert not found' });
  res.json({ success: true, alert });
});

app.post('/api/alerts/:id/resolve', (req, res) => {
  const { resolutionNote } = req.body;
  const alert = engine.resolveAlert(req.params.id, resolutionNote);
  if (!alert) return res.status(404).json({ error: 'Alert not found' });
  res.json({ success: true, alert });
});

app.post('/api/actions/refill-dispenser', (req, res) => {
  const { dispenserId } = req.body;
  if (!dispenserId) return res.status(400).json({ error: 'dispenserId required' });
  const result = engine.refillDispenser(dispenserId);
  if (!result) return res.status(404).json({ error: 'Dispenser not found' });
  res.json({ success: true, dispenser: result });
});

app.post('/api/actions/empty-bin', (req, res) => {
  const { binId } = req.body;
  if (!binId) return res.status(400).json({ error: 'binId required' });
  const result = engine.emptyBioBin(binId);
  if (!result) return res.status(404).json({ error: 'Bin not found' });
  res.json({ success: true, bin: result });
});

app.post('/api/actions/start-uvc', (req, res) => {
  const { uvcId, durationMinutes } = req.body;
  if (!uvcId) return res.status(400).json({ error: 'uvcId required' });
  const result = engine.startUvcCycle(uvcId, durationMinutes);
  if (!result) return res.status(404).json({ error: 'UVC unit not found' });
  res.json({ success: true, uvcUnit: result });
});

app.post('/api/actions/simulate-anomaly', (req, res) => {
  const { anomalyType, zoneId } = req.body;
  const alert = engine.injectAnomaly(anomalyType, zoneId);
  res.json({ success: true, alert, anomalyType, zoneId });
});

app.post('/api/actions/reset', (req, res) => {
  engine.resetAll();
  res.json({ success: true, message: 'All hospital zones and simulation data reset to optimal baseline.' });
});

// Clean HTML routes for all 20 platform modules
const htmlRoutes = {
  '/login': 'login.html',
  '/structure': 'structure.html',
  '/hospitals': 'structure.html',
  '/wards': 'structure.html',
  '/rooms': 'structure.html',
  '/beds': 'structure.html',
  '/linen': 'linen.html',
  '/cleaning': 'cleaning.html',
  '/qr': 'qr.html',
  '/scanner': 'scan.html',
  '/scan': 'scan.html',
  '/equipment': 'equipment.html',
  '/maintenance': 'maintenance.html',
  '/inventory': 'inventory.html',
  '/waste': 'waste.html',
  '/staff': 'staff.html',
  '/readiness': 'readiness.html',
  '/analytics': 'analytics.html',
  '/alerts': 'alerts.html',
  '/audit': 'audit.html',
  '/predictions': 'predictions.html',
  '/settings': 'settings.html'
};

Object.entries(htmlRoutes).forEach(([route, file]) => {
  app.get([route, route + '.html'], (req, res) => {
    res.sendFile(path.join(__dirname, '../public', file));
  });
});

// Fallback to index.html
app.get('*', (req, res) => {
  res.sendFile(path.join(__dirname, '../public/index.html'));
});

if (require.main === module) {
  wss = new WebSocketServer({ server });
  wss.on('connection', ws => {
    ws.send(JSON.stringify({
      type: 'INIT_STATE',
      data: {
        zones: engine.zones,
        resources: engine.resources,
        alerts: engine.alerts,
        systemStats: engine.getSystemStats()
      }
    }));

    ws.on('message', message => {
      try {
        const parsed = JSON.parse(message);
        if (parsed.type === 'PING') {
          ws.send(JSON.stringify({ type: 'PONG', timestamp: Date.now() }));
        }
      } catch (e) {
        console.error('Error handling WS client message:', e);
      }
    });
  });

  engine.start();

  server.listen(PORT, '0.0.0.0', () => {
    console.log(`=======================================================`);
    console.log(`🏥 Smart Hospital Hygiene & Resource Intelligence Platform`);
    console.log(`🌐 Express Gateway listening on port ${PORT} (proxy -> ${BACKEND_URL})`);
    console.log(`📡 WebSocket telemetry stream active on port ${PORT}`);
    console.log(`=======================================================`);
  });
}

module.exports = app;
