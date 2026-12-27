/* Shared validation and response interpretation. No credentials or browser storage. */
(function (root, factory) {
  const api = factory();
  if (typeof module === 'object' && module.exports) module.exports = api;
  else root.FdsDemo = api;
}(typeof globalThis === 'object' ? globalThis : this, function () {
  'use strict';
  const uuidPattern = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
  function id(value) {
    const text = String(value).trim();
    if (!/^[1-9]\d{0,18}$/.test(text) || BigInt(text) > 9223372036854775807n)
      throw new Error('계좌 ID는 Long 범위의 양의 정수로 입력하세요.');
    return text;
  }
  function money(value, allowZero = false) {
    const text = String(value).trim();
    if (!/^(0|[1-9]\d{0,16})(\.\d{1,2})?$/.test(text))
      throw new Error('금액은 정수부 17자리·소수부 2자리 이내로 입력하세요. 쉼표나 지수 표기는 사용할 수 없습니다.');
    if (!allowZero && cents(text) === 0n) throw new Error('이체 금액은 0보다 커야 합니다.');
    return text;
  }
  function cents(text) {
    const [whole, fraction = ''] = text.split('.');
    return BigInt(whole) * 100n + BigInt(fraction.padEnd(2, '0'));
  }
  function requestId(value) {
    const text = String(value).trim();
    if (!uuidPattern.test(text)) throw new Error('requestId는 UUID 형식으로 입력하세요.');
    return text.toLowerCase();
  }
  function transfer(request, source, target, amount) {
    const value = Object.freeze({ requestId: requestId(request), sourceAccountId: id(source),
      targetAccountId: id(target), amount: money(amount) });
    if (value.sourceAccountId === value.targetAccountId) throw new Error('출금·입금 계좌는 달라야 합니다.');
    // Emit validated numeric lexemes directly: Number would round long IDs and decimal amounts.
    return Object.freeze({ ...value, body: `{"requestId":${JSON.stringify(value.requestId)},"sourceAccountId":${value.sourceAccountId},"targetAccountId":${value.targetAccountId},"amount":${value.amount}}` });
  }
  function account(number, balance) {
    const name = String(number).trim();
    if (!name || name.length > 50) throw new Error('계좌번호는 공백을 제외하고 1~50자로 입력하세요.');
    return `{"accountNumber":${JSON.stringify(name)},"initialBalance":${money(balance, true)}}`;
  }
  function parseJson(text) {
    // Keep every JSON number's original spelling (including BigDecimal scale and 64-bit IDs).
    const preserved = text.replace(/"(?:[^"\\]|\\.)*"|-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?/g,
      token => token.startsWith('"') ? token : JSON.stringify(token));
    return JSON.parse(preserved);
  }
  function formatMoney(value) {
    const text = String(value ?? '');
    if (!/^-?\d+(\.\d+)?$/.test(text)) return '—';
    const [whole, fraction] = text.split('.');
    const grouped = whole.replace(/\B(?=(\d{3})+(?!\d))/g, ',');
    return grouped + (fraction && /[1-9]/.test(fraction) ? '.' + fraction : '');
  }
  // Allow-listed TransferDltErrorCode values only. Every case means no money moved for this message.
  // The API keeps transferStatus UNKNOWN on purpose: the record covers this message, not a later
  // message sent again with the same requestId (API_SPEC, transfer result lookup).
  const messageFailures = new Map([
    ['INSUFFICIENT_BALANCE', ['잔액 부족', '출금 계좌의 잔액이 부족해 이체하지 않았습니다.']],
    ['ACCOUNT_NOT_FOUND', ['계좌 없음', '출금 또는 입금 계좌를 찾을 수 없어 이체하지 않았습니다.']],
    ['BALANCE_LIMIT_EXCEEDED', ['잔액 한도 초과', '입금 후 받는 계좌의 잔액이 허용 범위를 넘게 되어 이체하지 않았습니다.']],
    ['REQUEST_CONFLICT', ['요청 충돌', '같은 requestId에 다른 이체 내용이 있어 이체하지 않았습니다.']],
    ['INVALID_MESSAGE', ['잘못된 요청', '이체 명령을 해석할 수 없어 처리하지 않았습니다.']],
    ['RETRIES_EXHAUSTED', ['재시도 소진', '일시적인 오류가 이어져 정해진 재시도를 모두 쓰고 이체하지 않았습니다.']]
  ]);
  function result(data, expectedId) {
    if (!data || requestId(data.requestId) !== requestId(expectedId))
      throw new Error('조회 응답의 requestId가 일치하지 않습니다.');
    const fds = data.fds;
    if (data.transferStatus === 'COMPLETED') {
      const known = fds && ['PENDING', 'PROCESSING', 'COMPLETED', 'FAILED'].includes(fds.status);
      const state = known ? fds.status : 'UNKNOWN';
      let explanation = '이체가 완료됐습니다. FDS 후속 평가 결과를 확인하고 있습니다.';
      if (state === 'COMPLETED') explanation = '이체와 FDS 평가가 완료됐습니다. FDS 완료는 안전한 거래 판정과는 다릅니다.';
      if (state === 'FAILED') explanation = fds.failureCode === 'FDS_INSUFFICIENT_HISTORY'
        ? '이체는 완료됐지만 FDS 관측 이력이 부족합니다. 이 거래의 자동 재평가를 뜻하지 않습니다.'
        : '이체는 완료됐고 FDS 평가에 실패했습니다. ' +
          (fds.nextRetryAt ? '자동 복구가 활성화된 경우 재시도할 수 있습니다.' : '예약된 재시도가 없습니다.');
      return { transfer: '이체 완료', fds: { PENDING: '평가 대기', PROCESSING: '평가 중', COMPLETED: '평가 완료', FAILED: '평가 실패', UNKNOWN: '미확인' }[state],
        fdsState: state, done: state === 'COMPLETED' || state === 'FAILED', explanation };
    }
    if (data.transferStatus === 'UNKNOWN' && data.messageFailure?.scope === 'MESSAGE') {
      const code = data.messageFailure.code || 'MESSAGE_PROCESSING_FAILED';
      const known = messageFailures.get(code);
      if (known) return { transfer: `이체 안 됨 · ${known[0]}`, fds: '—', fdsState: 'UNKNOWN', done: true,
        explanation: `${known[1]} 조회 시점에 이 requestId로 처리된 이체가 없어 잔액은 바뀌지 않았고, ` +
          `이 메시지는 더 이상 자동으로 재시도하지 않습니다(${code}). ` +
          '다만 이 기록은 이번 메시지의 결과라서, 같은 requestId로 다시 보낸 요청의 결과까지 정하지는 않습니다.' };
      return { transfer: '처리 실패 기록', fds: '—', fdsState: 'UNKNOWN', done: true,
        explanation: `메시지 처리 실패 기록: ${code}. 조회 시점에 이 requestId로 완료된 이체는 없습니다. ` +
          '이 requestId 전체의 영구 실패를 확정하는 응답은 아닙니다.' };
    }
    return { transfer: '결과 미확인', fds: '미확인', fdsState: 'UNKNOWN', done: false,
      explanation: '아직 처리 결과를 확정할 수 없습니다. 같은 requestId로 다시 조회하세요.' };
  }
  // Responses can arrive in any order. Per key, only the most recently started request may change the
  // screen. Tickets keep increasing across clear() so a request from before a reset never matches again.
  function latestTracker() {
    const latest = new Map();
    let next = 0;
    return Object.freeze({
      begin(key) { next += 1; latest.set(key, next); return next; },
      isLatest(key, ticket) { return latest.get(key) === ticket; },
      clear() { latest.clear(); }
    });
  }
  return { id, money, requestId, transfer, account, parseJson, formatMoney, result, latestTracker };
}));
