// Optional local browser smoke test. Only synthetic HTTP fixtures; no backend/DB calls.
// Set PUPPETEER_MODULE, BROWSER_EXECUTABLE and DEMO_TEST_OUTPUT to local absolute paths.
const assert = require('node:assert/strict');
const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');
const { once } = require('node:events');
const puppeteer = require(process.env.PUPPETEER_MODULE || 'puppeteer');
const root = path.resolve(__dirname, '../src/main/resources/static/demo');
const output = process.env.DEMO_TEST_OUTPUT;
if (!output || !path.isAbsolute(output)) throw new Error('DEMO_TEST_OUTPUT must be an absolute evidence directory.');
fs.mkdirSync(output, { recursive: true });
const token = 'test-only-operator-'.padEnd(64, 'x');
const reader = 'test-only-reader-'.padEnd(64, 'x');
const ledger = new Map();
const transfers = new Map();
const posts = [];
let mode = 'normal', failures = 0;
const errors = [];
const server = http.createServer(async (req, res) => {
  const route = req.url.split('?')[0];
  const reply = (status, data) => { res.writeHead(status, { 'Content-Type': 'application/json', 'Cache-Control': 'no-store' }); res.end(JSON.stringify(data)); };
  try {
    const name = route.replace('/demo/', '');
    if (req.method === 'GET' && ['index.html', 'demo.css', 'demo-core.js', 'demo.js'].includes(name)) {
      res.writeHead(200, { 'Content-Type': name.endsWith('.css') ? 'text/css' : name.endsWith('.js') ? 'text/javascript' : 'text/html',
        'Content-Security-Policy': "default-src 'none'; script-src 'self'; style-src 'self'; connect-src 'self'; img-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'" });
      res.end(fs.readFileSync(path.join(root, name))); return;
    }
    if (![token, reader].some(value => req.headers.authorization === 'Bearer ' + value)) return reply(401, { code: 'UNAUTHORIZED' });
    if (req.method === 'POST' && req.headers.authorization === 'Bearer ' + reader) return reply(403, { code: 'FORBIDDEN' });
    if (route === '/actuator/info') return mode === 'unavailable' ? reply(503, {}) : reply(200, {
      operations: { transferConsumer: { state: 'RUNNING' }, fds: { aggregationEnabled: true } },
      backlog: { snapshot: { fds: { status: 'AVAILABLE', count: 0 } } }
    });
    if (route === '/actuator/health/readiness') return reply(200, { status: 'UP' });
    if (req.method === 'POST') {
      let body = ''; for await (const chunk of req) body += chunk;
      const data = JSON.parse(body);
      if (route === '/api/accounts') {
        const id = ledger.size + 1;
        const account = { id, accountNumber: data.accountNumber, balance: data.initialBalance };
        ledger.set(id, account); return reply(201, account);
      }
      if (route === '/api/transfers') {
        posts.push(body);
        if (!transfers.has(data.requestId)) {
          ledger.get(data.sourceAccountId).balance -= data.amount;
          ledger.get(data.targetAccountId).balance += data.amount;
          transfers.set(data.requestId, { requestId: data.requestId, transferId: transfers.size + 1,
            transferStatus: 'COMPLETED', fds: { status: 'FAILED', failureCode: 'FDS_INSUFFICIENT_HISTORY' }, alertCount: 0 });
        }
        if (mode === 'ambiguous') { failures = 1; return reply(503, { code: 'TRANSFER_REQUEST_UNAVAILABLE' }); }
        return reply(202, { requestId: data.requestId });
      }
    }
    if (route.startsWith('/api/accounts/')) {
      const account = ledger.get(Number(route.split('/').pop()));
      return reply(account ? 200 : 404, account || { code: 'ACCOUNT_NOT_FOUND' });
    }
    if (route.startsWith('/api/transfers/requests/')) {
      if (mode === 'pending' || failures-- > 0) return reply(404, { code: 'TRANSFER_RESULT_NOT_AVAILABLE' });
      const result = transfers.get(route.split('/').pop());
      return reply(result ? 200 : 404, result || { code: 'TRANSFER_RESULT_NOT_AVAILABLE' });
    }
    reply(404, {});
  } catch (error) { errors.push(error.message); reply(500, {}); }
});
let browser;
(async () => {
  server.listen(0, '127.0.0.1'); await once(server, 'listening');
  const origin = 'http://127.0.0.1:' + server.address().port;
  browser = await puppeteer.launch({ executablePath: process.env.BROWSER_EXECUTABLE,
    headless: true, userDataDir: fs.mkdtempSync(path.join(output, 'browser-')),
    args: ['--no-first-run', '--disable-extensions', '--disable-background-networking'] });
  const page = await browser.newPage();
  await page.setViewport({ width: 1440, height: 1100, deviceScaleFactor: 1 });
  page.on('pageerror', error => errors.push(error.message));
  page.on('request', request => {
    if (!request.url().startsWith(origin + '/')) errors.push('Unexpected external request');
  });
  const value = async (id, text) => page.$eval('#' + id, (el, next) => { el.value = next; }, text);
  const submit = async id => page.$eval('#' + id, el => el.requestSubmit());
  const waitText = async (id, text) => page.waitForFunction((id, text) => document.getElementById(id).textContent.includes(text), { timeout: 10000 }, id, text);
  const connect = async secret => { await value('token', secret); await submit('connect-form'); await waitText('connection-status', '인증 연결됨'); };
  await page.goto(origin + '/demo/index.html');
  await connect(token);
  assert.equal(await page.$eval('#token', el => el.value), '');
  for (const [name, balance] of [['DEMO-A-001', '100000'], ['DEMO-B-001', '0']]) {
    await value('account-number', name); await value('initial-balance', balance); await submit('create-form');
    await waitText('notice', '생성했습니다');
    await page.waitForFunction(() => !document.querySelector('#create-form button').disabled);
  }
  assert.equal(ledger.size, 2);
  await submit('transfer-form'); await waitText('transfer-status', '이체 완료');
  await page.waitForFunction(() => document.getElementById('account-list').textContent.includes('99,000'));
  const firstId = await page.$eval('#request-id', el => el.value);
  await value('amount', '9999'); await value('source-id', '2'); await value('target-id', '1');
  await page.click('#duplicate-button'); await waitText('transfer-status', '이체 완료');
  assert.equal(posts.length, 2); assert.equal(posts[0], posts[1]); assert.equal(transfers.size, 1);
  assert.equal(ledger.get(1).balance, 99000);
  assert.equal(await page.$eval('#request-id', el => el.value), firstId);
  await waitText('fds-status', '평가 실패');
  await waitText('result-explanation', '이체는 완료');
  console.log('PASS account creation, balances, immutable duplicate, independent FDS state');
  await value('source-id', '1'); await value('target-id', '2'); await value('amount', '1000');
  await page.evaluate(() => window.scrollTo(0, 0));
  await page.screenshot({ path: path.join(output, 'desktop.png'), fullPage: true });
  await page.setViewport({ width: 390, height: 844, deviceScaleFactor: 1 });
  await page.evaluate(() => window.scrollTo(0, 0));
  assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), 'mobile horizontal overflow');
  await page.screenshot({ path: path.join(output, 'mobile.png'), fullPage: true });
  console.log('PASS mobile layout (390px)');
  mode = 'ambiguous';
  await value('source-id', '1'); await value('target-id', '2'); await value('amount', '1000');
  await submit('transfer-form'); await waitText('notice', '접수 응답을 확정');
  await waitText('transfer-status', '이체 완료');
  assert.equal(posts.length, 3, 'ambiguous response must not auto POST');
  assert.equal(transfers.size, 2);
  console.log('PASS ambiguous POST 503 + GET 404 recovery, no automatic POST retry');
  mode = 'pending'; await submit('result-form'); await waitText('poll-label', '결과 미확인');
  await page.click('#stop-poll-button'); assert.equal(posts.length, 3);
  mode = 'unavailable'; await page.click('#refresh-button'); await waitText('consumer', '미확인');
  assert.equal(await page.$eval('#backlog', el => el.textContent), '—');
  console.log('PASS result 404 stays unknown, stop polling, unavailable metrics stay unknown');
  await page.click('#disconnect-button');
  assert.equal(await page.$eval('#request-id', el => el.value), '');
  assert.equal(await page.$eval('#account-count', el => el.textContent), '0개 조회');
  mode = 'normal'; await connect(reader);
  await value('account-number', 'READER-DENIED'); await submit('create-form'); await waitText('notice', '권한이 없습니다');
  assert.equal(ledger.size, 2);
  assert.deepEqual(await page.evaluate(() => [localStorage.length, sessionStorage.length, document.cookie]), [0, 0, '']);
  await page.reload(); await waitText('connection-status', '토큰을 입력');
  assert.deepEqual(errors, []);
  console.log('PASS reader write rejection, disconnect/reload, no credential persistence, no external requests');
  console.log('BROWSER_SMOKE_OK (synthetic fixture only)');
})().catch(error => { console.error(error); process.exitCode = 1; }).finally(async () => {
  if (browser) await browser.close();
  server.closeAllConnections(); server.close();
});
