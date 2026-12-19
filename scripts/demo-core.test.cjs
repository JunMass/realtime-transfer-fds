const { test } = require('node:test');
const assert = require('node:assert/strict');
const core = require('../src/main/resources/static/demo/demo-core.js');
const uuid = 'fd500015-0021-4000-8000-000000000001';

test('64-bit account IDs and decimal amounts retain every digit in JSON payloads', () => {
  const request = core.transfer(uuid, '9223372036854775807', '9007199254740993', '99999999999999999.99');
  assert.ok(request.body.includes('"sourceAccountId":9223372036854775807'));
  assert.ok(request.body.includes('"targetAccountId":9007199254740993'));
  assert.ok(request.body.includes('"amount":99999999999999999.99'));
  assert.ok(Object.isFrozen(request));
  assert.equal(core.parseJson(request.body).amount, '99999999999999999.99');
});
test('IDs reject fractions, exponent notation, unsafe coercion and overflow', () => {
  for (const id of ['0', '-1', '2.0', '2e0', '01', '9223372036854775808', '1,true', ''])
    assert.throws(() => core.id(id));
  assert.equal(core.id(' 1 '), '1');
});
test('amount validation keeps creation zero separate from transfer and limits scale', () => {
  assert.equal(core.money('0.00', true), '0.00');
  assert.throws(() => core.money('0.00'));
  for (const value of ['-1', '1e2', '1,000', '1.001', '100000000000000000', 'Infinity', '.1'])
    assert.throws(() => core.money(value));
  assert.equal(core.money('0.01'), '0.01');
});
test('request identity and source/target validation prevent incompatible transfers', () => {
  assert.throws(() => core.transfer(uuid, '1', '1', '10'));
  assert.throws(() => core.transfer('wrong', '1', '2', '10'));
  const original = core.transfer(uuid, '1', '2', '10.50');
  assert.equal(original.requestId, uuid);
  assert.equal(core.parseJson(original.body).amount, '10.50');
});
test('account names are JSON escaped, trimmed and bounded', () => {
  const body = core.account(' A"\\<script> ', '0');
  assert.equal(core.parseJson(body).accountNumber, 'A"\\<script>');
  assert.throws(() => core.account('  ', '0'));
  assert.throws(() => core.account('x'.repeat(51), '0'));
});
test('lossless JSON reading preserves decimals/longs without touching quoted content', () => {
  const value = core.parseJson('{"id":9223372036854775807,"balance":99999999999999999.99,"text":"amount 12 \\"quoted\\"","zero":0,"ok":true,"missing":null}');
  assert.equal(value.text, 'amount 12 "quoted"');
  assert.equal(value.id, '9223372036854775807');
  assert.equal(value.balance, '99999999999999999.99');
  assert.equal(value.zero, '0');
  assert.equal(value.ok, true);
  assert.equal(value.missing, null);
  assert.equal(core.formatMoney(value.balance), '99,999,999,999,999,999.99');
  assert.equal(core.formatMoney('1000.00'), '1,000');
});
test('settlement success is not confused with FDS history failure or an alert', () => {
  const view = core.result({ requestId: uuid, transferStatus: 'COMPLETED', alertCount: '1',
    fds: { status: 'FAILED', failureCode: 'FDS_INSUFFICIENT_HISTORY' } }, uuid);
  assert.equal(view.transfer, '이체 완료');
  assert.equal(view.fds, '평가 실패');
  assert.equal(view.done, true);
  assert.match(view.explanation, /관측 이력이 부족/);
  assert.equal(core.result({ requestId: uuid, transferStatus: 'COMPLETED', fds: { status: 'PENDING' } }, uuid).done, false);
});
test('per-key request order lets only the most recently started request update the screen', () => {
  const order = core.latestTracker();
  const older = order.begin('1'), newer = order.begin('1'), other = order.begin('2');
  assert.equal(order.isLatest('1', older), false);
  assert.equal(order.isLatest('1', newer), true);
  assert.equal(order.isLatest('2', other), true);
  order.clear();
  assert.equal(order.isLatest('1', newer), false);
  const fresh = order.begin('1');
  assert.ok(fresh > newer, 'tickets must not repeat after a reset');
  assert.equal(order.isLatest('1', newer), false);
});
test('insufficient balance reads as not transferred while the request stays unknown', () => {
  const view = core.result({ requestId: uuid, transferStatus: 'UNKNOWN',
    messageFailure: { scope: 'MESSAGE', code: 'INSUFFICIENT_BALANCE' } }, uuid);
  assert.equal(view.transfer, '이체 안 됨 · 잔액 부족');
  assert.equal(view.done, true);
  assert.equal(view.fdsState, 'UNKNOWN');
  assert.match(view.explanation, /^출금 계좌의 잔액이 부족해 이체하지 않았습니다\./);
  assert.match(view.explanation, /잔액은 바뀌지 않았고/);
  assert.match(view.explanation, /더 이상 자동으로 재시도하지 않습니다/);
  assert.match(view.explanation, /\(INSUFFICIENT_BALANCE\)/);
  assert.match(view.explanation, /같은 requestId로 다시 보낸 요청의 결과까지 정하지는 않습니다/);
});
test('every allow-listed message failure code has its own reason', () => {
  const reasons = { INSUFFICIENT_BALANCE: '잔액 부족', ACCOUNT_NOT_FOUND: '계좌 없음',
    BALANCE_LIMIT_EXCEEDED: '잔액 한도 초과', REQUEST_CONFLICT: '요청 충돌', INVALID_MESSAGE: '잘못된 요청',
    RETRIES_EXHAUSTED: '재시도 소진' };
  for (const [code, reason] of Object.entries(reasons)) {
    const view = core.result({ requestId: uuid, transferStatus: 'UNKNOWN', messageFailure: { scope: 'MESSAGE', code } }, uuid);
    assert.equal(view.transfer, `이체 안 됨 · ${reason}`, code);
    assert.ok(view.explanation.includes(`(${code})`), code);
  }
});
test('generic or unexpected failure codes keep the cautious wording and mismatched responses are rejected', () => {
  for (const code of ['MESSAGE_PROCESSING_FAILED', undefined, 'constructor', '__proto__', 'toString']) {
    const view = core.result({ requestId: uuid, transferStatus: 'UNKNOWN', messageFailure: { scope: 'MESSAGE', code } }, uuid);
    assert.equal(view.transfer, '처리 실패 기록', String(code));
    assert.match(view.explanation, /영구 실패를 확정하는 응답은 아닙니다/);
  }
  assert.throws(() => core.result({ requestId: uuid.replace(/1$/, '2') }, uuid));
});
