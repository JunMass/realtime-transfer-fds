// demo.js screen logic in a Node VM with a synthetic DOM and a controllable fetch.
// No browser, server, database or network. Pure parsing/validation stays in demo-core.test.cjs.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const root = path.resolve(__dirname, '../src/main/resources/static/demo');
const token = 'test-only-operator-'.padEnd(64, 'x');

class FakeElement {
  constructor() {
    this.value = ''; this.textContent = ''; this.className = ''; this.disabled = false;
    this.children = []; this.dataset = {}; this.listeners = new Map();
  }
  addEventListener(type, handler) { this.listeners.set(type, handler); }
  append(...nodes) { this.children.push(...nodes); }
  replaceChildren(...nodes) { this.children = nodes; }
  focus() {}
}

function loadDemo() {
  const elements = new Map();
  const byId = id => {
    if (!elements.has(id)) elements.set(id, new FakeElement());
    return elements.get(id);
  };
  const pending = [];
  const context = {
    console, setTimeout, clearTimeout, AbortController, crypto: globalThis.crypto,
    location: { protocol: 'http:', hostname: '127.0.0.1', host: '127.0.0.1:8080' },
    document: { getElementById: byId, querySelectorAll: () => [], createElement: () => new FakeElement() },
    // Each call waits until the test answers it, so the test decides the response order.
    fetch: url => new Promise((resolve, reject) => pending.push({ url, resolve, reject })),
    addEventListener() {}
  };
  context.window = context;
  vm.createContext(context);
  for (const file of ['demo-core.js', 'demo.js'])
    vm.runInContext(fs.readFileSync(path.join(root, file), 'utf8'), context, { filename: file });

  const submit = id => byId(id).listeners.get('submit')({ preventDefault() {} });
  const take = url => {
    const index = pending.findIndex(call => call.url === url);
    assert.notEqual(index, -1, `expected a pending request to ${url}`);
    return pending.splice(index, 1)[0];
  };
  return { byId, submit, take };
}

function reply(call, status, body) {
  call.resolve({ ok: status >= 200 && status < 300, status, text: async () => JSON.stringify(body) });
}

// Lets pending promise chains inside the VM run before the next step.
async function settle() {
  for (let i = 0; i < 10; i++) await new Promise(resolve => setImmediate(resolve));
}

function account(balance) {
  return { id: 1, accountNumber: 'DEMO-1', balance, createdAt: '2026-11-25T00:00:00Z', updatedAt: '2026-11-25T00:00:00Z' };
}

async function connected() {
  const ui = loadDemo();
  ui.byId('token').value = token;
  const connecting = ui.submit('connect-form');
  await settle();
  reply(ui.take('/actuator/info'), 200, {
    operations: { transferConsumer: { state: 'RUNNING' }, fds: { aggregationEnabled: true } },
    backlog: { snapshot: { fds: { status: 'AVAILABLE', count: 0 } } }
  });
  reply(ui.take('/actuator/health/readiness'), 200, { status: 'UP' });
  await connecting;
  assert.match(ui.byId('connection-status').textContent, /인증 연결됨/);
  return ui;
}

// Starts two lookups of account 1 and returns the older and newer pending requests.
async function twoLookups(ui) {
  ui.byId('account-id').value = '1';
  const first = ui.submit('lookup-form');
  await settle();
  const older = ui.take('/api/accounts/1');
  const second = ui.submit('lookup-form');
  await settle();
  const newer = ui.take('/api/accounts/1');
  return { older, newer, done: Promise.all([first, second]) };
}

function shownAccount(ui) {
  const cards = ui.byId('account-list').children;
  assert.equal(cards.length, 1);
  const balance = cards[0].children[0].children[1];
  return { balance: balance.textContent, stale: cards[0].className.includes('stale') };
}

test('a late response from an older lookup does not overwrite a newer balance', async () => {
  const ui = await connected();
  const lookups = await twoLookups(ui);
  reply(lookups.newer, 200, account(900));
  await settle();
  reply(lookups.older, 200, account(1000));
  await lookups.done;
  assert.deepEqual(shownAccount(ui), { balance: '900', stale: false });
});

test('a late failure from an older lookup does not mark a newer balance as stale', async () => {
  const ui = await connected();
  const lookups = await twoLookups(ui);
  reply(lookups.newer, 200, account(900));
  await settle();
  reply(lookups.older, 503, { code: 'SERVICE_UNAVAILABLE' });
  await lookups.done;
  assert.deepEqual(shownAccount(ui), { balance: '900', stale: false });
});

test('the newest lookup still updates the screen when responses arrive in order', async () => {
  const ui = await connected();
  const lookups = await twoLookups(ui);
  reply(lookups.older, 200, account(1000));
  await settle();
  reply(lookups.newer, 200, account(900));
  await lookups.done;
  assert.deepEqual(shownAccount(ui), { balance: '900', stale: false });
});

test('an insufficient balance result shows the reason, not an unconfirmed transfer', async () => {
  const ui = await connected();
  const id = 'fd500015-0021-4000-8000-000000000009';
  ui.byId('request-id').value = id;
  ui.submit('result-form');
  await settle();
  reply(ui.take('/api/transfers/requests/' + id), 200, { requestId: id, transferId: null, transferStatus: 'UNKNOWN',
    fds: null, alertCount: null, messageFailure: { scope: 'MESSAGE', code: 'INSUFFICIENT_BALANCE' } });
  await settle();
  assert.equal(ui.byId('transfer-status').textContent, '이체 안 됨 · 잔액 부족');
  assert.equal(ui.byId('flow-transfer-text').textContent, '이체 안 됨 · 잔액 부족');
  assert.equal(ui.byId('flow-transfer').className, 'warn');
  assert.equal(ui.byId('transfer-id').textContent, '—');
  assert.match(ui.byId('result-explanation').textContent, /^출금 계좌의 잔액이 부족해 이체하지 않았습니다\./);
  assert.equal(ui.byId('poll-label').textContent, '현재 결과 확인');
});
