const http = require('http');
const fs = require('fs');
const path = require('path');
const dir = __dirname;
const scenarioFile = path.join(dir, 'scenario.json');
const logFile = path.join(dir, 'requests.log');

function send(res, code, body) {
  const data = JSON.stringify(body);
  res.writeHead(code, { 'Content-Type': 'application/json; charset=utf-8', 'Content-Length': Buffer.byteLength(data) });
  res.end(data);
}

const server = http.createServer((req, res) => {
  const u = new URL(req.url, 'http://127.0.0.1');
  const p = u.pathname;
  fs.appendFileSync(logFile, new Date().toISOString() + ' ' + req.method + ' ' + p + u.search + '\n');
  let s;
  try { s = JSON.parse(fs.readFileSync(scenarioFile, 'utf8')); } catch (e) { return send(res, 500, { message: 'scenario unreadable' }); }
  if (s.meStatus && s.meStatus !== 200) return send(res, s.meStatus, s.meError || { message: '网络或服务异常，请稍后重试' });
  if (p === '/api/me') return send(res, 200, s.me);
  if (p === '/api/clinic/briefing-context') return send(res, 200, s.briefingContext);
  if (p === '/api/clinic/briefing/interpretation') return send(res, 200, s.ai);
  if (p === '/api/clinic/briefing') return send(res, 200, s.briefing);
  if (p === '/api/clinic/appointment-summary') return send(res, 200, s.visitSummary);
  if (p === '/api/clinic/exchange-context') return send(res, 200, s.exchange);
  if (p === '/api/clinic/appointment-context') return send(res, 200, s.appointmentContext);
  if (p === '/api/clinic/opening') return send(res, 200, s.opening);
  if (p === '/api/clinic/appointments') return send(res, 200, u.searchParams.get('affected') === '1' ? s.affected : s.appointments);
  if (/^\/api\/clinic\/appointments\/\d+$/.test(p)) return send(res, 200, s.appointmentDetail);
  if (p === '/api/clinic/patients') return send(res, 200, s.patients);
  if (/^\/api\/clinic\/patients\/\d+$/.test(p)) return send(res, 200, s.patientDetail);
  return send(res, 404, { message: 'mock: no route for ' + p });
});

server.listen(18990, '0.0.0.0', () => fs.appendFileSync(logFile, 'listening on 18990\n'));
