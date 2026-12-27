(function () {
  'use strict';
  const core = window.FdsDemo;
  const $ = id => document.getElementById(id);
  const accounts = new Map();
  const accountOrder = core.latestTracker();
  const controllers = new Set();
  let token = '', connected = false, writing = false, epoch = 0;
  let lastCommand = null, pollVersion = 0, pollTimer = null, polling = false;
  let connectionBusy = false, consumerRunning = false;
  const resubmitted = new Set();
  const errorNames = {
    UNAUTHORIZED: '인증되지 않았습니다. 토큰을 확인하고 다시 연결하세요.',
    FORBIDDEN: '이 작업의 권한이 없습니다. 생성·이체에는 OPERATOR 토큰이 필요합니다.',
    ACCOUNT_NOT_FOUND: '해당 ID의 계좌가 없습니다.',
    DUPLICATE_ACCOUNT_NUMBER: '이미 사용 중인 계좌번호입니다. 다른 번호를 입력하세요.',
    INVALID_REQUEST: '입력값을 확인하세요.',
    TRANSFER_REQUEST_UNAVAILABLE: '접수 응답을 확정할 수 없습니다. 같은 requestId로 결과를 먼저 조회하세요.',
    TRANSFER_RESULT_NOT_AVAILABLE: '아직 결과가 없습니다. 처리 대기·진행·실패 중 어느 것인지 확정할 수 없습니다.',
    TRANSFER_RESULT_UNAVAILABLE: '결과 저장소를 조회할 수 없습니다. 잠시 후 같은 requestId로 다시 조회하세요.'
  };
  class ApiError extends Error {
    constructor(status, data) {
      super(errorNames[data?.code] || `HTTP ${status}: 요청을 처리하지 못했습니다.`);
      this.status = status;
      this.code = data?.code;
      this.fields = Array.isArray(data?.fieldErrors) ? data.fieldErrors : [];
    }
  }
  function notice(message, type = '') { $('notice').textContent = message; $('notice').className = 'notice ' + type; }
  function controls() {
    document.querySelectorAll('[data-auth]').forEach(button => { button.disabled = !connected || writing; });
    $('transfer-submit').disabled = !connected || writing || !consumerRunning;
    $('duplicate-button').disabled = $('transfer-submit').disabled || !lastCommand;
    $('refresh-button').disabled = !connected;
    $('disconnect-button').disabled = !connected && !connectionBusy;
    $('connect-button').disabled = connectionBusy || writing;
    $('stop-poll-button').disabled = !polling;
  }
  function phase(id, text, state = '') { $(id).className = state; $(id + '-text').textContent = text; }
  function stopPoll(message) {
    pollVersion++;
    clearTimeout(pollTimer);
    polling = false;
    if (message) $('poll-label').textContent = message;
    controls();
  }
  function clearResult() {
    ['result-request-id', 'transfer-id', 'transfer-status', 'fds-status', 'alert-count'].forEach(id => { $(id).textContent = '—'; });
    phase('flow-request', '응답 대기'); phase('flow-transfer', '결과 미확인'); phase('flow-fds', '결과 미확인');
    $('response-json').textContent = '아직 응답이 없습니다.';
    $('result-explanation').textContent = '아직 조회한 요청이 없습니다.';
  }
  function clearSession() {
    epoch++;
    controllers.forEach(controller => controller.abort());
    controllers.clear(); token = ''; connected = false; connectionBusy = false;
    writing = false; lastCommand = null; stopPoll('조회 대기');
    $('token').value = ''; accounts.clear(); accountOrder.clear(); renderAccounts(); clearResult();
    consumerRunning = false; resubmitted.clear();
    ['request-id', 'source-id', 'target-id', 'account-id', 'account-number'].forEach(id => { $(id).value = ''; });
    ['amount', 'initial-balance'].forEach(id => { $(id).value = $(id).defaultValue || ''; });
    $('duplicate-help').textContent = '이체 요청 후 사용할 수 있습니다. 잔액과 거래 ID를 비교해 보세요.';
    ['readiness', 'consumer', 'fds-enabled'].forEach(id => { $(id).textContent = '미확인'; $(id).className = ''; });
    $('backlog').textContent = '—'; $('connection-status').textContent = '토큰을 입력해 시작하세요.';
    controls();
  }
  async function api(path, options = {}) {
    if (!token) throw new Error('먼저 데모 토큰으로 연결하세요.');
    const controller = new AbortController(); controllers.add(controller);
    const timeout = setTimeout(() => controller.abort(), 12000);
    const currentEpoch = epoch;
    try {
      const response = await fetch(path, { method: options.method || 'GET', body: options.body,
        headers: { Accept: 'application/json', Authorization: 'Bearer ' + token,
          ...(options.body ? { 'Content-Type': 'application/json' } : {}) },
        credentials: 'omit', mode: 'same-origin', redirect: 'error', cache: 'no-store',
        referrerPolicy: 'no-referrer', signal: controller.signal });
      const raw = await response.text();
      if (currentEpoch !== epoch) throw new Error('연결이 변경되어 이전 응답을 사용하지 않습니다.');
      let data;
      try { data = core.parseJson(raw); } catch (_) { throw new Error('JSON 응답을 읽지 못했습니다. 결과를 다시 조회하세요.'); }
      if (!response.ok) throw new ApiError(response.status, data);
      return { status: response.status, data, raw };
    } catch (error) {
      if (currentEpoch !== epoch) throw error;
      if (error.name === 'AbortError' || error instanceof TypeError)
        throw new Error(options.method === 'POST'
          ? '전송 결과가 불명확합니다. 자동 재전송하지 않았습니다. 이체는 같은 requestId로 조회하고, 계좌 생성은 중복 생성 여부를 확인하세요.'
          : '서버 응답을 받지 못했습니다. 서버 실행 또는 SSM 연결을 확인하세요.');
      throw error;
    } finally { clearTimeout(timeout); controllers.delete(controller); }
  }
  function report(error) {
    const fields = error.fields?.map(field => `${field.field}: ${field.message}`).join(' · ');
    notice(error.message + (fields ? ' ' + fields : ''), 'error');
  }
  function renderAccounts() {
    const list = $('account-list'); list.replaceChildren();
    $('account-count').textContent = accounts.size + '개 조회';
    if (!accounts.size) {
      const empty = document.createElement('div'); empty.className = 'empty-state';
      const icon = document.createElement('span'); icon.className = 'empty-icon'; icon.textContent = '▤';
      const title = document.createElement('h3'); title.textContent = '첫 계좌를 준비해 보세요';
      const hint = document.createElement('p'); hint.textContent = '기존 ID를 조회하거나 아래에서 합성 계좌를 만드세요.';
      empty.append(icon, title, hint); list.append(empty); return;
    }
    accounts.forEach(account => {
      const card = document.createElement('article'); card.className = 'account-card' + (account.stale ? ' stale' : '');
      const top = document.createElement('div'); top.className = 'account-card-top';
      const name = document.createElement('div'); name.className = 'account-name'; name.textContent = account.accountNumber;
      const id = document.createElement('small'); id.textContent = `ID ${account.id} · ${account.stale ? '갱신 실패 · 이전 값' : '조회 ' + account.observedAt}`; name.append(id);
      const balance = document.createElement('div'); balance.className = 'balance'; balance.textContent = core.formatMoney(account.balance);
      const unit = document.createElement('small'); unit.textContent = '원'; balance.append(unit); top.append(name, balance);
      const actions = document.createElement('div'); actions.className = 'account-actions';
      [['source-id', '출금으로'], ['target-id', '입금으로']].forEach(([target, label]) => {
        const button = document.createElement('button'); button.type = 'button'; button.textContent = label;
        button.addEventListener('click', () => { $(target).value = account.id; $(target).focus(); }); actions.append(button);
      });
      card.append(top, actions); list.append(card);
    });
  }
  function rememberAccount(data) {
    const key = core.id(data.id);
    if (typeof data.accountNumber !== 'string' || typeof data.balance !== 'string') throw new Error('계좌 응답 형식이 올바르지 않습니다.');
    accounts.set(key, { ...data, id: key, stale: false, observedAt: new Date().toLocaleTimeString('ko-KR') });
    renderAccounts();
  }
  async function loadAccount(id) {
    const key = core.id(id);
    const currentEpoch = epoch, ticket = accountOrder.begin(key);
    try {
      const response = await api('/api/accounts/' + key);
      if (!accountOrder.isLatest(key, ticket)) return;
      if (core.id(response.data.id) !== key) throw new Error('조회한 ID와 계좌 응답이 일치하지 않습니다.');
      rememberAccount(response.data);
      return response.data;
    }
    catch (error) {
      if (currentEpoch !== epoch || !accountOrder.isLatest(key, ticket)) return;
      if (accounts.has(key)) { accounts.get(key).stale = true; renderAccounts(); }
      throw error;
    }
  }
  async function balances() {
    const currentEpoch = epoch;
    const tasks = await Promise.allSettled([...accounts.keys()].map(loadAccount));
    if (currentEpoch !== epoch) return;
    const failed = tasks.filter(task => task.status === 'rejected').length;
    if (failed) notice(`계좌 ${failed}개의 잔액을 갱신하지 못했습니다. 이전 값 표시를 확인하세요.`, 'error');
  }
  async function operations() {
    const currentEpoch = epoch;
    const [info, readiness] = await Promise.allSettled([api('/actuator/info'), api('/actuator/health/readiness')]);
    if (currentEpoch !== epoch) return;
    consumerRunning = false;
    if (info.status !== 'fulfilled') {
      ['readiness', 'consumer', 'fds-enabled'].forEach(id => { $(id).textContent = '미확인'; $(id).className = ''; });
      $('backlog').textContent = '—';
      throw info.reason;
    }
    const ops = info.value.data.operations;
    if (!ops) throw new Error('운영 상태 응답을 확인할 수 없습니다.');
    const consumer = ops.transferConsumer?.state;
    $('consumer').textContent = consumer === 'RUNNING' ? '실행 중' : consumer === 'DISABLED' ? '비활성' : consumer || '미확인';
    $('consumer').className = consumer === 'RUNNING' ? 'good' : 'warn';
    const enabled = ops.fds?.aggregationEnabled;
    $('fds-enabled').textContent = enabled === true ? '활성' : enabled === false ? '비활성' : '미확인';
    $('fds-enabled').className = enabled === true ? 'good' : 'warn';
    const backlog = info.value.data.backlog?.snapshot?.fds;
    $('backlog').textContent = backlog?.status === 'AVAILABLE' && backlog.count !== null && backlog.count !== undefined
      ? String(backlog.count) + (backlog.countIsLowerBound ? '+' : '') : '미확인';
    if (readiness.status === 'fulfilled') {
      $('readiness').textContent = readiness.value.data.status === 'UP' ? '준비 완료' : readiness.value.data.status || '미확인';
      $('readiness').className = readiness.value.data.status === 'UP' ? 'good' : 'warn';
    } else {
      $('readiness').textContent = readiness.reason.status === 503 ? '준비 안 됨' : '조회 실패';
      $('readiness').className = 'warn';
    }
    consumerRunning = consumer === 'RUNNING';
    return consumer;
  }
  function displayResult(response, id) {
    const data = response.data, view = core.result(data, id);
    // A failure audit has no submission ID. It can belong to an earlier send.
    if (resubmitted.has(id) && data.transferStatus === 'UNKNOWN' && data.messageFailure?.scope === 'MESSAGE') {
      view.transfer = '재전송 결과 미확정';
      view.explanation = '실패 기록이 있지만 이번 재전송의 결과인지 구분할 수 없습니다. 같은 요청 ID로 완료 여부를 확인하세요.';
      view.done = false;
    }
    if (data.transferStatus === 'COMPLETED') resubmitted.delete(id);
    $('response-json').textContent = response.raw;
    $('transfer-id').textContent = data.transferId ?? '—';
    $('transfer-status').textContent = view.transfer;
    $('fds-status').textContent = view.fds;
    $('alert-count').textContent = data.alertCount == null ? '—' : data.alertCount + '건';
    phase('flow-request', '처리 기록 확인', 'done');
    phase('flow-transfer', view.transfer, data.transferStatus === 'COMPLETED' ? 'done' : 'warn');
    phase('flow-fds', view.fds, view.fdsState === 'COMPLETED' ? 'done' : view.fdsState === 'FAILED' ? 'warn' : '');
    $('result-explanation').textContent = view.explanation + (data.fds?.nextRetryAt ? ` 재시도 가능 시각: ${data.fds.nextRetryAt}` : '');
    return view.done;
  }
  async function observe(id) {
    stopPoll();
    $('result-request-id').textContent = id;
    const version = pollVersion, currentEpoch = epoch, deadline = Date.now() + 60000;
    polling = true; $('poll-label').textContent = '결과 확인 중 · 최대 60초'; controls();
    const tick = async () => {
      if (version !== pollVersion || currentEpoch !== epoch) return;
      let done = false;
      try {
        const response = await api('/api/transfers/requests/' + id);
        if (version !== pollVersion || currentEpoch !== epoch) return;
        done = displayResult(response, id);
      } catch (error) {
        if (version !== pollVersion || currentEpoch !== epoch) return;
        $('result-explanation').textContent = error.message;
        if (error.status !== 404 && error.status !== 503) { stopPoll('조회 중단'); report(error); return; }
        $('poll-label').textContent = error.status === 404 ? '결과 미확인 · 조회 중' : '조회 일시 불가 · 조회 중';
      }
      if (done || Date.now() >= deadline) {
        stopPoll(done ? '현재 결과 확인' : '자동 조회 종료');
        if (!done) $('result-explanation').textContent += ' 자동 조회 시간이 끝났습니다. 같은 requestId로 결과를 다시 조회하세요. 자동 재전송은 하지 않습니다.';
        await balances();
        return;
      }
      pollTimer = setTimeout(tick, 2000);
    };
    await tick();
  }
  async function send(command, duplicate) {
    if (!connected || writing) return;
    if (!consumerRunning) { notice('Consumer 실행 상태를 새로고침한 뒤 전송하세요.', 'error'); return; }
    const currentEpoch = epoch;
    writing = true; lastCommand = command; stopPoll(); controls(); clearResult();
    $('request-id').value = command.requestId;
    $('duplicate-help').textContent = `고정 요청 ${command.requestId} · ${command.sourceAccountId} → ${command.targetAccountId} · ${core.formatMoney(command.amount)}원`;
    notice(duplicate ? '동일 requestId·계좌·금액으로 한 번 더 전송하고 있습니다.' : '이체 요청을 전송하고 있습니다.');
    try {
      const response = await api('/api/transfers', { method: 'POST', body: command.body });
      if (currentEpoch !== epoch) return;
      if (response.status !== 202 || core.requestId(response.data.requestId) !== command.requestId)
        throw new Error('접수 응답을 확정할 수 없습니다. 같은 requestId로 먼저 조회하세요.');
      phase('flow-request', '202 · 접수됨', 'done');
      notice(duplicate ? '중복 요청이 접수됐습니다. 거래 ID와 갱신된 잔액을 비교하세요.' : '요청이 접수됐습니다. 이체와 FDS 결과를 확인합니다.', 'success');
    } catch (error) {
      if (currentEpoch !== epoch) return;
      report(error); phase('flow-request', error.status && error.status < 500 ? '접수 거절' : '접수 미확인', 'warn');
      if (error.status && error.status < 500) { $('result-explanation').textContent = error.message; return; }
      $('result-explanation').textContent = error.message;
    } finally { if (currentEpoch === epoch) { writing = false; controls(); } }
    if (currentEpoch !== epoch) return;
    if (duplicate) resubmitted.add(command.requestId);
    await observe(command.requestId);
  }
  $('connect-form').addEventListener('submit', async event => {
    event.preventDefault(); if (connectionBusy || writing) return;
    const entered = $('token').value.trim();
    if (!/^[A-Za-z0-9_-]{43,128}$/.test(entered)) { notice('43~128자의 원문 데모 토큰을 입력하세요. 해시나 Bearer 접두사는 넣지 마세요.', 'error'); return; }
    if (location.protocol !== 'https:' && !['127.0.0.1', 'localhost', '[::1]'].includes(location.hostname)) {
      notice('HTTPS 또는 로컬/SSM 포워딩 주소로 접속하세요.', 'error'); return;
    }
    clearSession(); token = entered; connectionBusy = true; controls();
    const currentEpoch = epoch;
    try {
      const consumer = await operations();
      if (currentEpoch !== epoch) return;
      connected = true; $('connection-status').textContent = '인증 연결됨 · 같은 서버의 API 사용';
      notice(consumer === 'RUNNING' ? '연결됐습니다. 계좌를 준비하고 이체를 요청하세요.' : '연결됐습니다. Consumer가 실행 중이 아니면 접수된 이체가 처리되지 않을 수 있습니다.', consumer === 'RUNNING' ? 'success' : '');
    } catch (error) { if (currentEpoch === epoch) { token = ''; report(error); $('connection-status').textContent = '연결 실패 · 토큰과 서버 상태를 확인하세요.'; } }
    finally { if (currentEpoch === epoch) { connectionBusy = false; controls(); } }
  });
  $('disconnect-button').addEventListener('click', () => { clearSession(); notice('연결을 해제하고 토큰과 조회 기록을 지웠습니다. 이미 전송한 요청은 취소되지 않습니다.'); });
  $('lookup-form').addEventListener('submit', async event => {
    event.preventDefault(); if (!connected) return; const currentEpoch = epoch;
    try { const account = await loadAccount($('account-id').value); if (currentEpoch === epoch && account) notice(`계좌 ${account.id}의 잔액을 조회했습니다.`, 'success'); }
    catch (error) { if (currentEpoch === epoch) report(error); }
  });
  $('create-form').addEventListener('submit', async event => {
    event.preventDefault(); if (!connected || writing) return; const currentEpoch = epoch;
    try {
      const body = core.account($('account-number').value, $('initial-balance').value);
      writing = true; controls();
      const response = await api('/api/accounts', { method: 'POST', body });
      if (currentEpoch !== epoch) return;
      if (response.status !== 201) throw new Error('계좌 생성 응답을 확인할 수 없습니다. 자동 재전송하지 않았습니다.');
      // The creation response is the newest observation; an earlier lookup of the same ID must not override it.
      accountOrder.begin(core.id(response.data.id));
      rememberAccount(response.data);
      if (!$('source-id').value) $('source-id').value = response.data.id;
      else if (!$('target-id').value && $('source-id').value !== response.data.id) $('target-id').value = response.data.id;
      notice(`계좌 ${response.data.id}를 생성했습니다.`, 'success'); $('account-number').value = '';
    } catch (error) { if (currentEpoch === epoch) report(error); }
    finally { if (currentEpoch === epoch) { writing = false; controls(); } }
  });
  $('transfer-form').addEventListener('submit', event => {
    event.preventDefault(); if (!connected || writing) return;
    try { void send(core.transfer(crypto.randomUUID(), $('source-id').value, $('target-id').value, $('amount').value), false); }
    catch (error) { report(error); }
  });
  $('duplicate-button').addEventListener('click', () => { if (lastCommand) void send(lastCommand, true); });
  $('result-form').addEventListener('submit', event => {
    event.preventDefault(); if (!connected || writing) return;
    try { const id = core.requestId($('request-id').value); clearResult(); void observe(id); }
    catch (error) { report(error); }
  });
  $('stop-poll-button').addEventListener('click', () => { stopPoll('자동 조회 중지'); notice('조회만 중지했습니다. 이미 접수된 이체는 계속 처리될 수 있습니다.'); });
  $('refresh-button').addEventListener('click', async () => {
    if (!connected) return; const currentEpoch = epoch; $('refresh-button').disabled = true;
    try { await operations(); if (currentEpoch === epoch) await balances(); }
    catch (error) { if (currentEpoch === epoch) report(error); }
    finally { if (currentEpoch === epoch) controls(); }
  });
  document.querySelectorAll('[data-amount]').forEach(button => button.addEventListener('click', () => { $('amount').value = button.dataset.amount; }));
  window.addEventListener('pagehide', clearSession);
  $('origin').textContent = location.host || '서버에서 열어주세요';
  controls();
}());
