const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const core = require('../src/main/resources/static/demo/demo-core.js');
const source = fs.readFileSync(path.join(__dirname, '../src/main/resources/static/demo/demo.js'), 'utf8');

// Execute the actual UI event handlers. No server, browser, credentials or network needed.
class Element {
  constructor() { this.children = []; this.listeners = new Map(); this.value = ''; this.className = ''; this.text = ''; }
  set textContent(value) { this.text = String(value); this.children = []; }
  get textContent() { return this.text + this.children.map(child => child.textContent).join(''); }
  append(...children) { this.children.push(...children); }
  replaceChildren(...children) { this.text = ''; this.children = children; }
  addEventListener(type, callback) { this.listeners.set(type, callback); }
  dispatch(type) { return this.listeners.get(type)?.({ preventDefault() {} }); }
  focus() {}
}

async function demo(t) {
  const elements = new Map(), pending = [];
  const get = id => {
    if (!elements.has(id)) elements.set(id, new Element());
    return elements.get(id);
  };
  const response = (raw, status = 200) => ({ ok: status < 400, status, text: async () => raw });
  const context = vm.createContext({
    window: { FdsDemo: core, addEventListener() {} },
    document: { getElementById: get, createElement: () => new Element(), querySelectorAll: () => [] },
    location: { protocol: 'http:', hostname: '127.0.0.1', host: '127.0.0.1:8080' },
    AbortController, setTimeout, clearTimeout,
    fetch: async url => {
      if (url === '/actuator/info') return response('{"operations":{"transferConsumer":{"state":"RUNNING"}}}');
      if (url === '/actuator/health/readiness') return response('{"status":"UP"}');
      assert.match(url, /^\/api\/accounts\/[1-9]\d*$/);
      return new Promise(resolve => pending.push({ url,
        success(balance, id = url.split('/').at(-1)) {
          resolve(response(`{"id":${id},"accountNumber":"test-${id}","balance":${balance}}`));
        },
        fail() { resolve(response('{"code":"ACCOUNT_NOT_FOUND"}', 404)); }
      }));
    }
  });
  vm.runInContext(source, context, { filename: 'demo.js' });
  const connect = async () => {
    get('token').value = 'x'.repeat(64); // Synthetic fixture token, never sent to a server.
    await get('connect-form').dispatch('submit');
  };
  const lookup = id => { get('account-id').value = id; return get('lookup-form').dispatch('submit'); };
  t.after(() => {
    get('disconnect-button').dispatch('click');
    pending.forEach(request => request.fail());
  });
  await connect();
  return { get, pending, lookup, connect,
    card: id => get('account-list').children.find(card => card.textContent.includes(`ID ${id} ·`)),
    notice: () => get('notice').textContent,
    disconnect: () => get('disconnect-button').dispatch('click')
  };
}

test('late older success cannot overwrite a newer account balance', async t => {
  const ui = await demo(t);
  const older = ui.lookup('1'), newer = ui.lookup('1');
  ui.pending[1].success('900'); await newer;
  const displayed = ui.card('1').textContent, notice = ui.notice();
  ui.pending[0].success('1000'); await older;
  assert.equal(ui.card('1').textContent, displayed);
  assert.equal(ui.notice(), notice);
});

test('late older failure cannot mark a newer success stale or show an error', async t => {
  const ui = await demo(t);
  const older = ui.lookup('1'), newer = ui.lookup('1');
  ui.pending[1].success('900'); await newer;
  const notice = ui.notice();
  ui.pending[0].fail(); await older;
  assert.equal(ui.card('1').className, 'account-card');
  assert.equal(ui.notice(), notice);
});

test('newest failure stays visible even if an older success arrives later', async t => {
  const ui = await demo(t);
  const seed = ui.lookup('1'); ui.pending[0].success('1200'); await seed;
  const older = ui.lookup('1'), newer = ui.lookup('1');
  ui.pending[2].fail(); await newer;
  const displayed = ui.card('1').textContent, notice = ui.notice();
  assert.match(ui.card('1').className, /stale/);
  assert.match(ui.get('notice').className, /error/);
  ui.pending[1].success('1000'); await older;
  assert.equal(ui.card('1').textContent, displayed);
  assert.equal(ui.notice(), notice);
});

test('overlapping lookups for different accounts both update their own cards', async t => {
  const ui = await demo(t);
  const first = ui.lookup('1'), second = ui.lookup('2');
  ui.pending[1].success('900'); await second;
  ui.pending[0].success('1000'); await first;
  assert.ok(ui.card('1')); assert.ok(ui.card('2'));
  assert.equal(ui.get('account-count').textContent, '2개 조회');
});

test('refresh and explicit lookup share the same per-account ordering', async t => {
  const ui = await demo(t);
  const seed = ui.lookup('1'); ui.pending[0].success('1000'); await seed;
  const refresh = ui.get('refresh-button').dispatch('click');
  await new Promise(resolve => setImmediate(resolve));
  assert.equal(ui.pending.length, 2);
  const latest = ui.lookup('1');
  ui.pending[2].success('900'); await latest;
  const notice = ui.notice();
  ui.pending[1].fail(); await refresh;
  assert.equal(ui.card('1').className, 'account-card');
  assert.equal(ui.notice(), notice);
});

test('responses from a previous connection cannot affect a reconnected account', async t => {
  const ui = await demo(t);
  const older = ui.lookup('1');
  ui.disconnect(); await ui.connect();
  const latest = ui.lookup('1'); ui.pending[1].success('900'); await latest;
  const displayed = ui.card('1').textContent, notice = ui.notice();
  ui.pending[0].success('1000'); await older;
  assert.equal(ui.card('1').textContent, displayed);
  assert.equal(ui.notice(), notice);
});
