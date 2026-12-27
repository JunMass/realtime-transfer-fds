"""Build the Korean portfolio PDF with ReportLab; no app/server access."""
from pathlib import Path
from reportlab.pdfgen import canvas
from reportlab.lib.colors import HexColor, white
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import Paragraph
from reportlab.lib.styles import ParagraphStyle
from reportlab.lib.utils import ImageReader
from PIL import Image
from pypdf import PdfReader

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'output' / 'pdf' / 'Realtime_Transfer_FDS_Portfolio.pdf'
OUT.parent.mkdir(parents=True, exist_ok=True)
SHOTS = ROOT / 'docs' / 'images' / 'stage15'
PAGES = 7
pdfmetrics.registerFont(TTFont('KR', 'C:/Windows/Fonts/malgun.ttf'))
pdfmetrics.registerFont(TTFont('KR-Bold', 'C:/Windows/Fonts/malgunbd.ttf'))
pdfmetrics.registerFontFamily('KR', normal='KR', bold='KR-Bold')
W, H = 595.276, 841.89
NAVY, TEAL, INK, GRAY, PALE, LINE = map(HexColor,
    ['#142B43', '#087E83', '#213449', '#607080', '#EFF5F7', '#D8E2E8'])
c = canvas.Canvas(str(OUT), pagesize=(W, H), pageCompression=1)
c.setTitle('Realtime Transfer FDS | 백엔드 포트폴리오')
c.setAuthor('Realtime Transfer FDS')
c.setSubject('검증 기록 기반 포트폴리오 - 2026-12-27')

def rect(x, top, width, height, color, radius=0):
    c.setFillColor(color)
    if radius:
        c.roundRect(x, H-top-height, width, height, radius, fill=1, stroke=0)
    else:
        c.rect(x, H-top-height, width, height, fill=1, stroke=0)

def text(s, x, top, width=499, size=10.5, color=INK, bold=False, leading=None):
    style = ParagraphStyle('p', fontName='KR-Bold' if bold else 'KR',
        fontSize=size, leading=leading or size*1.6, textColor=color,
        wordWrap='CJK', spaceAfter=0)
    p = Paragraph(s, style)
    _, h = p.wrap(width, 1000)
    assert top+h < 790, (s[:50], top, h)
    p.drawOn(c, x, H-top-h)
    return top+h

def line(top):
    c.setStrokeColor(LINE)
    c.setLineWidth(.65)
    c.line(48, H-top, W-48, H-top)

def page(n, topic, title, subtitle):
    rect(0, 0, W, 8, TEAL)
    text('REALTIME TRANSFER FDS', 48, 27, 300, 9, NAVY, True)
    text(f'0{n} / {topic}', 390, 27, 160, 8.5, GRAY)
    text(title, 48, 72, 499, 25, NAVY, True, 34)
    text(subtitle, 48, 120, 499, 10, GRAY)

def footer(n, sources):
    line(734)
    text('근거  '+sources, 48, 744, 499, 7.6, GRAY, leading=11)
    c.setFont('KR', 8)
    c.setFillColor(GRAY)
    c.drawString(48, 30, '2026.12.27 | Realtime Transfer FDS 포트폴리오')
    c.drawRightString(W-48, 30, f'{n} / {PAGES}')
    c.showPage()

def section(label, body, top, height=91):
    text(label, 48, top, 499, 13, NAVY, True)
    text(body, 48, top+27, 499, 10.5)
    return top+height

def shot(name, x, top, width, crop=None):
    img = Image.open(SHOTS / name).convert('RGB')
    if crop:
        img = img.crop(crop)
    height = width * img.height / img.width
    assert top + height < 734, (name, top, height)
    c.drawImage(ImageReader(img), x, H-top-height, width=width, height=height)
    c.setStrokeColor(LINE)
    c.setLineWidth(.65)
    c.rect(x, H-top-height, width, height, fill=0, stroke=1)
    return top + height

def box(x, top, w, h, title, body):
    rect(x, top, w, h, PALE, 7)
    text(title, x+15, top+13, w-30, 12, TEAL, True)
    bottom = text(body, x+15, top+40, w-30, 10)
    assert bottom <= top+h-8, title

# 1. Reader-oriented overview, not a decorative empty cover.
page(1, 'OVERVIEW', 'Realtime Transfer FDS', '중복·동시성·부분 실패를 다루는 비동기 이체 백엔드')
rect(48, 174, 499, 110, NAVY, 8)
text('같은 이체가 다시 들어와도 잔액은 한 번만.<br/>탐지가 실패하면 이체와 분리해 복구한다.',
     68, 192, 460, 19, white, True, 29)
text('합성 데이터 기반 학습용 프로젝트 · 단일 Spring Boot 애플리케이션',
     68, 255, 460, 9, HexColor('#C7DDE4'))
section('해결하려는 문제',
    '같은 이체 요청이 다시 전달되어도 잔액은 한 번만 변경되어야 한다. '
    '동시에 같은 계좌를 수정할 때 정합성을 지켜야 하며, 이체 이후 탐지·알림이 실패하더라도 '
    '이미 완료한 이체와 실패한 후속 작업을 구분할 수 있어야 한다.', 312, 110)
box(48, 427, 241, 109, '01  잔액 정합성',
    'requestId 검증 + DB UNIQUE<br/>순서 있는 비관적 잠금<br/>출금·입금·거래의 단일 트랜잭션')
box(305, 427, 242, 109, '02  실패의 가시성',
    '제한 재시도 + 감사 이력 + DLT<br/>이체/FDS/알림 상태 분리<br/>복구 대상과 미확정 결과 구분')
line(563)
for x, metric, label in [
        (48, '948건', '로컬 전체 테스트 통과'),
        (206, '123,200건', '수정 후 31분 정산·평가 완료'),
        (390, '1,982.97 → 1행', '20~25분 거래당 DB 반환량')]:
    text(metric, x, 578, 158, 18, NAVY, True)
    text(label, x, 612, 158, 9, GRAY)
text('Java 21 · Spring Boot 4.0.8 · JPA · PostgreSQL · Kafka · Redis<br/>'
     'Flyway · Testcontainers · Docker Compose · Nginx · AWS EC2 / S3 / SSM',
     48, 663, 499, 9.5, TEAL)
footer(1, 'README.md · docs/FDS_SOAK_RESULTS.md · docs/PROGRESS.md')

# 2. Vector architecture with explicit transaction boundaries.
page(2, 'ARCHITECTURE', '처리 흐름과 트랜잭션 경계', '비동기 접수부터 이체, 탐지, 알림까지 - 하나의 서버 안에서 역할을 분리')
def node(x, y, w, label, sub):
    rect(x, y, w, 66, PALE, 6)
    text(label, x+12, y+10, w-24, 11, NAVY, True)
    text(sub, x+12, y+35, w-24, 8.8, GRAY)
def arrow(x1, y1, x2, y2):
    c.setStrokeColor(TEAL)
    c.setLineWidth(1.4)
    c.line(x1, H-y1, x2, H-y2)
    import math
    angle = math.atan2(y2-y1, x2-x1)
    for a in (angle-.5, angle+.5):
        c.line(x2, H-y2, x2-6*math.cos(a), H-(y2-6*math.sin(a)))
node(48, 179, 151, 'API / 인증', '발행 확인 후 HTTP 202')
node(222, 179, 151, 'Kafka', 'transfer-command')
node(396, 179, 151, 'Consumer', '상태 확인 / 오류 분류')
arrow(199, 212, 220, 212); arrow(373, 212, 394, 212)
node(396, 278, 151, 'PostgreSQL', '이체 DB 트랜잭션')
node(222, 278, 151, '커밋 후 FDS', 'Redis 이력 / DB 대조')
node(48, 278, 151, '경고 / 알림', 'DB 상태 / 선택 Slack')
arrow(471, 245, 471, 276); arrow(396, 311, 375, 311); arrow(222, 311, 201, 311)
text('실패 경로  Consumer → 실패 감사 → DLT 발행 확인·기록 → ACK', 48, 368, 499, 10, TEAL, True)
section('이체와 완료 시각을 한 번에 저장', '출금·입금·거래 저장은 한 DB 트랜잭션에서 처리한다. PostgreSQL이 INSERT 시점에 완료 시각을 생성하고 '
    'RETURNING으로 ID와 함께 돌려준다. 이벤트와 FDS 검증에 DB 시각을 사용해 앱과 DB의 시계 차이로 생기던 미래 거래 오판을 막았다.', 410)
section('이체 완료 후 탐지에 실패하면', '커밋 후 내부 이벤트로 FDS를 호출한다. 기본은 동기 실행이며 별도 작업자를 켜면 Kafka ACK가 평가 완료보다 빠를 수 있다. '
    '내부 이벤트 전달이 끊겨도 DB에는 PENDING이 남는다. 복구 스케줄러를 켜면 정책에 따라 미완료 건을 다시 평가한다.', 521)
text('실행 환경', 48, 642, 499, 12, NAVY, True)
text('현재 로컬 데모  ·  브라우저 → Spring Boot → Docker 저장소<br/>'
     '2026년 10월 EC2 검증  ·  PC → SSM 포트 포워딩 → Nginx → 앱 / 내부 저장소', 48, 670, 499, 10)
footer(2, 'docs/ARCHITECTURE.md · SettlementService.java · TransferCompletedEventListener.java')

# 3. One concrete numerical evidence case.
page(3, 'CONSISTENCY', '중복 요청에도 잔액은 한 번만', 'requestId만으로 끝내지 않고, 잠금·트랜잭션·DB 제약을 함께 사용')
section('문제와 선택', '메모리 중복 집합은 재시작에 약하고, 출금 계좌 Kafka key만으로 입금 계좌 경합까지 '
    '막을 수 없다. requestId와 payload를 확인한 뒤 두 계좌를 ID 오름차순으로 잠그고, 잠금 후 중복을 다시 확인한다.', 174, 115)
box(48, 292, 499, 94, '한 DB 트랜잭션의 범위',
    '계좌 잠금 → 중복 재확인 → 출금 → 입금 → 거래 저장<br/>'
    'request_id UNIQUE는 최종 방어선이며 같은 ID의 다른 payload는 충돌로 판단한다.')
text('EC2 중복 이체 검증  | 2026-10-21', 48, 418, 499, 13, NAVY, True)
text('동일 requestId · 동일 1,000원 요청을 두 번 제출한 실제 기록', 48, 446, 499, 10, GRAY)
rows = [('검증 항목', '실행 전', '실행 후'), ('총 거래', '7건', '8건'),
        ('출금 계좌 잔액', '984,000원', '983,000원'), ('입금 계좌 잔액', '16,000원', '17,000원')]
for i, row in enumerate(rows):
    top = 477+i*34
    rect(48, top, 499, 34, NAVY if i==0 else (PALE if i%2 else white))
    for x, w, val in zip([60, 263, 412], [192, 138, 125], row):
        text(val, x, top+8, w, 10, white if i==0 else INK, i==0)
text('두 요청의 접수는 202, 실제 거래와 잔액 변경은 한 번이었다.', 48, 628, 499, 11, TEAL, True)
text('잠금에는 대기·경합 비용이 있다. 잠금 순서 통일이 모든 교착을 없애지는 않으며, '
     'DB와 Kafka 전체의 exactly-once를 보장하는 결과는 아니다.', 48, 665, 499, 10)
footer(3, 'docs/STAGE_14_STATUS.md · docs/PORTFOLIO_CASES.md · SettlementConcurrencyIntegrationTest.java')

# 4. A reproducible correctness case and separate recovery evidence.
page(4, 'FAILURE HANDLING', '이체 완료와 탐지 실패를 분리하다',
     '이체를 다시 실행하지 않고 DB에 남은 거래로 평가 근거를 복원한다.')
section('거래 ID가 같아도 경고를 놓칠 수 있다',
    '3.00을 이체한 뒤 Redis의 금액만 1.00으로 바꾸고 다시 3.00을 이체했다. '
    '두 저장소에 같은 거래 ID가 있지만 Redis 합계로는 임계값 5.00을 넘지 못한다.', 172)
box(48, 263, 241, 100, 'Redis 이력으로 계산',
    '1.00 + 3.00 = 4.00<br/>금액 합계 경고 누락 가능')
box(305, 263, 242, 100, 'PostgreSQL로 재계산',
    '3.00 + 3.00 = 6.00<br/>경고에 DATABASE_REBUILT 기록')
section('판정 근거를 어디까지 신뢰할까',
    '평소에는 거래 ID 집합과 빈도·금액 합계·수취인 수를 대조한다. 일치하면 관측 기간이 짧아도 DATABASE_VERIFIED로 완료할 수 있다. '
    '창이 10,000건을 넘으면 확인한 경고는 남기고 이체 완료와 FDS 이력 부족을 따로 기록한다.', 388)
line(489)
text('별도 복합 장애 시험  |  PostgreSQL · Kafka · Redis', 48, 507, 499, 13, NAVY, True)
for y, label, detail in [
        (549, '12초 동시 중단', '요청 8건에 503이 돌아왔다. liveness는 200, readiness는 503이었다.'),
        (593, '복원 후 74.67초', '같은 ID로 재요청한 뒤 200건의 평가 완료를 확인했다. 194건은 첫 시도에, 6건은 두 번째에 성공했다.'),
        (642, '200건 재전송', '거래 200건과 경고 520건이 유지됐다. Kafka 소비 지연과 DLT는 모두 0건이었다.')]:
    text(label, 48, y, 121, 10, TEAL, True)
    text(detail, 173, y, 374, 10)
text('복원 뒤 3초 간격으로 확인한 첫 완료 시점이다. 영구 데이터 유실이나 노드 삭제는 시험하지 않았다.',
     48, 696, 499, 9, GRAY)
footer(4, 'FdsIntegrationTest.historicalAmountMismatch · docs/FDS_AGGREGATION.md · docs/FDS_SOAK_RESULTS.md')

# 5. Separate the refill window from the full test.
page(5, 'PERFORMANCE', '20분 뒤에 급증한 이력 조회',
     '같은 20개 계좌로 31분씩 실행해 Redis 보관 기한이 지난 뒤의 동작을 비교했다.')
section('포화 상태가 풀려도 빠진 거래는 남는다',
    'Redis가 한 계좌의 이력 1,000건을 채우면 새 거래 저장을 생략하고 DB에서 집계한다. '
    '20분 뒤 오래된 이력이 만료돼 새 거래를 다시 저장하자, 누락이 남은 구간까지 일반 대조 경로로 돌아가 수천 행을 가져왔다.', 166)
box(48, 261, 499, 99, '생략한 마지막 거래 시각을 기록',
    '생략한 완료 시각의 최댓값을 Redis에 남겼다. 이 시각이 평가 창의 시작보다 뒤에 있으면 '
    'PostgreSQL이 직접 집계해 한 행을 돌려준다. DB가 내부에서 읽는 행 수는 창 크기에 따라 달라진다.')
rows = [
    ('측정 항목', '수정 전', '수정 후'),
    ('20~25분  ·  거래당 DB 반환 행', '1,982.97행', '1행'),
    ('20~25분  ·  거래당 이력 SQL 시간', '2.529ms', '1.931ms'),
    ('전체  ·  거래당 이력 SQL 시간', '1.703ms', '1.781ms'),
    ('전체  ·  정산 및 평가 완료', '100,800건', '123,200건'),
    ('전체  ·  잔액 및 경고 불일치', '0건', '0건')]
for i, row in enumerate(rows):
    top = 381+i*31
    rect(48, top, 499, 31, NAVY if not i else (PALE if i%2 else white))
    for x, w, val in zip([60, 306, 433], [240, 117, 108], row):
        color = white if not i else (TEAL if i == 1 else INK)
        text(val, x, top+7, w, 10, color, i < 2)
section('전체 평균 SQL 시간은 소폭 늘었다',
    '동시 요청 8개와 소비자 3개로 200건씩 한 계좌 집중과 10쌍 분산을 번갈아 실행했다. '
    '앞 회차의 FDS 완료를 기다려 두 실행의 유입률이 달랐다. 처리 건수 차이만으로 최대 TPS나 전체 성능 개선 폭을 추정할 수 없다.', 586)
text('<link href="https://github.com/JunMass/realtime-transfer-fds/blob/main/docs/FDS_SOAK_RESULTS.md" '
     'color="#087E83">부하 조건과 전체 측정표 보기 →</link>', 48, 695, 499, 9.5, TEAL, True)
footer(5, 'docs/FDS_SOAK_RESULTS.md · docs/PORTFOLIO_CASES.md · fds-window.lua · FdsHistoryVerifier.java')

# 6. Real local demo screens (2026-12-18 capture; 04 recaptured 2026-12-19 by lookup; token not on screen).
page(6, 'DEMO SCREENS', '로컬 데모 화면', '2026-12-18 로컬 실행 캡처(③은 12-19에 같은 요청 다시 조회) · 합성 데이터 · 토큰은 화면에 없다')
top = text('① 정상 이체 — 거래 13: 이체 완료 · FDS 평가 완료 · 탐지 경고 0건', 48, 156, 499, 9.5, NAVY, True)
top = shot('02-transfer-completed.png', 48, top+5, 499, (262, 1236, 1408, 1580))
top = text('② 같은 요청 재전송 — "중복 요청이 접수됐습니다". 결과는 같은 거래 ID 13, 잔액 A 98,000 / B 2,000 그대로', 48, top+12, 499, 9.5, NAVY, True)
top = shot('03-duplicate-request.png', 48, top+5, 499, (262, 340, 1408, 516))
top = text('③ 잔액 부족 — 이체 안 됨 · 잔액 부족. 잔액은 그대로이고, 자동 재시도 없이 실패 기록과 DLT로 처리', 48, top+12, 499, 9.5, NAVY, True)
top = shot('04-insufficient-balance.png', 48, top+5, 499, (24, 140, 1132, 368))
top = text('④ FDS 경고 — 거래 6, 탐지 경고 1건. 결과 API에는 규칙 코드가 없어 HIGH_FREQUENCY는 DB로 확인', 48, top+12, 499, 9.5, NAVY, True)
shot('05-fds-high-frequency.png', 48, top+5, 499, (24, 140, 1132, 345))
footer(6, 'docs/STAGE_15_MANUAL_TEST.md (화면 캡처) · docs/images/stage15/ · docs/DEMO_UI.md')

# 7. Honest handoff: what can be shown now and what is not guaranteed.
page(7, 'LOCAL DEMO', '직접 확인할 수 있는 포트폴리오', '로컬 시연 방법과 검증 범위 · 화면은 2026년 12월 18~19일에 캡처했다.')
section('작은 웹 데모', '기존 API 위에 토큰 연결, 계좌 생성/조회, 새 이체, 같은 요청 재전송, '
    '결과/FDS 상태와 잔액 확인을 제공한다. 토큰은 메모리에만 보관하고 POST를 자동 재시도하지 않는다. '
    '고객별 계좌 소유권 인증이나 인터넷 뱅킹 화면은 아니다.', 176, 115)
box(48, 298, 499, 110, '로컬 시연 순서',
    '준비·처리 활성화 → 계좌 생성 → 정상 이체 → 같은 UUID 재전송<br/>'
    '→ 잔액 부족 → FDS 빈도·관측 시간 확인 → 역할별 권한 확인<br/>'
    'PC Docker와 로컬 서버로 실행하며 EC2는 필요 없다. 2026-12-18 전 항목 통과.')
section('현재 보장하지 않는 범위', '2026-10 단일 EC2/SSM 데모로 배포·백업·복귀를 검증했지만, 2026-12-18 AWS 계정이 정지돼 '
    '지금은 접속할 수 없다. 공개 HTTPS·고가용성·PITR·독립 새 호스트 전체 복구, '
    'DB/Kafka/Redis 전체 exactly-once와 중복 없는 Slack 전달은 보장하지 않는다.', 439, 113)
section('로컬 전체 테스트와 후속 CI 검증',
    '2026-12-27 로컬 clean build에서 97개 클래스 948건이 모두 통과했다. 빌드 캐시를 끄고 실행했고 5분 23초가 걸렸다. '
    '이후 Kafka 의존성을 4.2.2로 변경한 PR #34의 CI에서 빌드·테스트, 데모 JavaScript, 이미지 빌드·취약점 검사를 통과했다.', 565, 105)
text('<link href="https://github.com/JunMass/realtime-transfer-fds" color="#087E83">'
     'GitHub  github.com/JunMass/realtime-transfer-fds</link>', 48, 684, 499, 10, TEAL, True)
text('세부 근거는 저장소 docs/ 문서. 날짜·코드 버전이 다른 결과는 각 문서의 기록을 따른다.', 48, 707, 499, 8.5, GRAY)
footer(7, 'docs/LOCAL_DEMO_TEST_GUIDE.md · docs/STAGE_15_MANUAL_TEST.md · docs/PROGRESS.md · PR #34')
c.save()
reader = PdfReader(str(OUT))
assert len(reader.pages) == PAGES
for i, p in enumerate(reader.pages, 1):
    extracted = p.extract_text()
    assert len(extracted) > 400, (i, len(extracted))
    assert '\ufffd' not in extracted
print(f'PDF_OK pages={PAGES} bytes={OUT.stat().st_size} path={OUT}')
