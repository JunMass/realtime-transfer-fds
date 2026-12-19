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
c.setSubject('검증 기록 기반 포트폴리오 - 2026-12-18')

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
    c.drawString(48, 30, '2026.12.18 | Realtime Transfer FDS 포트폴리오 · 15단계 완료')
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
text('“요청 접수”와 “업무 완료”를 분리하고,<br/>잔액과 실패 상태를 끝까지 설명한다.',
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
section('구현 범위', '계좌 생성·조회, 비동기 이체, 규칙 기반 FDS, 복구·알림 상태 관리, '
    '역할별 API 접근 제어, 운영 지표, 정적 웹 데모, 비공개 EC2 배포와 백업·복귀 검증.', 563, 92)
text('Java 21 · Spring Boot 4.0.8 · JPA · PostgreSQL · Kafka · Redis<br/>'
     'Flyway · Testcontainers · Docker Compose · Nginx · AWS EC2 / S3 / SSM',
     48, 663, 499, 9.5, TEAL)
footer(1, 'README.md · docs/PROJECT_OVERVIEW.md · docs/PROGRESS.md')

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
node(222, 278, 151, '커밋 후 FDS', '내부 이벤트 / Redis')
node(48, 278, 151, '경고 / 알림', 'DB 상태 / 선택 Slack')
arrow(471, 245, 471, 276); arrow(396, 311, 375, 311); arrow(222, 311, 201, 311)
text('실패 경로: Consumer → 실패 감사 → DLT 발행 확인·기록 → ACK', 48, 368, 499, 10, TEAL, True)
section('원자성은 DB 트랜잭션 안에서', '출금·입금·거래 저장은 함께 commit/rollback된다. '
    'Kafka offset commit, Redis 집계, Slack 발송까지 하나의 분산 트랜잭션으로 묶은 것은 아니다.', 414)
section('내부 이벤트와 영속 전달은 다르다', 'AFTER_COMMIT 리스너는 프로세스 내부 Spring 이벤트다. '
    'DB에 남은 미완료 평가 상태와 복구 스캔으로 후속 처리를 보완하며, Outbox나 별도 Kafka 완료 이벤트는 아직 구현하지 않았다.', 514, 110)
text('실행 환경', 48, 642, 499, 12, NAVY, True)
text('로컬: 브라우저 → Spring Boot → Docker 저장소<br/>'
     'EC2: PC → SSM 포트 포워딩 → loopback Nginx → 앱 / 내부 저장소', 48, 670, 499, 10)
footer(2, 'docs/ARCHITECTURE.md · SettlementService.java · TransferCompletedEventListener.java')

# 3. One concrete numerical evidence case.
page(3, 'CONSISTENCY', '중복 요청에도 잔액은 한 번만', 'requestId만으로 끝내지 않고, 잠금·트랜잭션·DB 제약을 함께 사용')
section('문제와 선택', '메모리 중복 집합은 재시작에 약하고, 출금 계좌 Kafka key만으로 입금 계좌 경합까지 '
    '막을 수 없다. requestId와 payload를 확인한 뒤 두 계좌를 ID 오름차순으로 잠그고, 잠금 후 중복을 다시 확인한다.', 174, 115)
box(48, 292, 499, 94, '한 DB 트랜잭션의 범위',
    '계좌 잠금 → 중복 재확인 → 출금 → 입금 → 거래 저장<br/>'
    'request_id UNIQUE는 최종 방어선이며 같은 ID의 다른 payload는 충돌로 판단한다.')
text('EC2 원본 최소 인수 | 2026-10-21', 48, 418, 499, 13, NAVY, True)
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

# 4. Failure semantics and recovery limits.
page(4, 'FAILURE HANDLING', '실패를 분리해야 복구할 수 있다', '이체 실패, 평가 미완료, 메시지 실패를 같은 상태로 덮지 않는다')
box(48, 175, 499, 100, '이체 COMPLETED / FDS FAILED가 동시에 가능한 이유',
    '돈의 이동은 DB에서 이미 commit되었다. Redis 장애나 관측 이력 부족은 별도 평가 문제다. '
    'FDS를 재처리하려고 잔액 변경을 다시 수행하지 않는다.')
section('FDS: 근거와 상태를 함께 저장', 'Redis 시간 구간 집계로 빈도·금액 합계·서로 다른 수취인 수를 '
    '평가한다. JSONB evidence에는 관측값·임계값·시간·이력 상태를 남긴다. '
    '거래/규칙 UNIQUE로 같은 거래의 경고 중복을 방어한다.', 304, 115)
section('이력 부족은 정상 판정이 아니다', 'Redis 관측 이력이 10분 창보다 짧으면 WARMING_UP이다. '
    'PostgreSQL에서 같은 계좌의 창 안 완료 거래를 읽어 모두 Redis가 관측했으면 DATABASE_VERIFIED로 '
    '평가를 완료하고(2026-12 추가), 놓친 거래가 있으면 FDS_INSUFFICIENT_HISTORY로 남긴다. '
    '복구 스캔 완료가 모든 실패 거래의 성공을 뜻하지는 않는다.', 425, 116)
section('메시지: 재시도할 오류와 종료할 오류를 구분', '일시 오류는 제한 재시도, 잔액 부족 등은 실패 감사와 DLT 경로로 처리한다. '
    '결과가 불명인 상황은 임의 성공으로 바꾸지 않는다. '
    'DLT 발행과 DB 기록은 원자적이지 않아 DLT 중복 가능성은 남는다.', 550, 112)
text('검증 근거의 경계', 48, 675, 499, 11, TEAL, True)
text('12단계 Redis 장애 검사는 Settlement 직접 호출 경로와 이력 fixture를 사용했다. HTTP/Kafka 전체 경로 검증과 구분한다.',
     48, 696, 499, 8.8, GRAY, leading=13)
footer(4, 'docs/FDS_RECOVERY.md · docs/FDS_AGGREGATION.md · docs/STAGE_12_ACCEPTANCE.md (S6) · docs/DEPLOYMENT_ACCEPTANCE.md')

# 5. Evidence matrix with version/date separation.
page(5, 'VERIFICATION', '측정한 것과 주장할 수 있는 것', '날짜·코드·환경이 다른 결과를 합쳐 현재 버전의 보장으로 사용하지 않는다')
box(48, 175, 499, 102, '2,400건 | 12단계 본 측정',
    '2026-10-02: 12회 × 200건 완료 및 계좌별 잔액 대조 PASS. '
    '별도 warm-up을 수행했다. 당시 환경의 결과이며 현재 Boot 4 재측정이나 최대 TPS 인증은 아니다.')
box(48, 292, 499, 102, '833개 | Boot 4 이관 테스트 기록',
    '2026-10-19: 로컬 XML 90클래스, 실패·오류·건너뜀 0 및 코드 커밋 CI 근거. '
    '최종 로컬 전체 명령의 완전한 로그·exit/시간은 미보존이며, 이후 UI 변경 전체를 포함하지 않는다.')
box(48, 409, 499, 102, 'JS 8개 + MVC/보안 31개 | UI 선택 검사',
    '2026-10-21: 선택 검사와 합성 응답 기반 브라우저 확인. '
    '실제 웹 → Kafka → DB 흐름은 2026-12-18 로컬 수동 테스트로 따로 확인했다. 서로 다른 검사 수를 전체 회귀 결과로 합산하지 않는다.')
section('기존 데이터를 보존하는 배포', '이미지 식별 → 백업/checksum → 격리 사본 인수 → 구버전+백업 복귀 시험 '
    '→ 원본 교체 전 백업 → 비활성 기동/조회 → 처리 활성화/최소 인수 순서로 검증했다.', 540, 101)
text('실제 해결 사례', 48, 649, 499, 11, TEAL, True)
text('Kafka 복원 디렉터리 root/700으로 UID 1000이 meta.properties를 읽지 못했다. '
     '격리 대상 경로·소유권을 확인하고 권한을 바로잡은 뒤 저장소와 기준 데이터를 확인했다.', 48, 675, 499, 9.5)
footer(5, 'docs/STAGE_12_ACCEPTANCE.md · docs/BOOT_4_MIGRATION.md · docs/DEMO_UI.md · docs/STAGE_14_STATUS.md')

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
page(7, 'DEMO & NEXT', '직접 확인할 수 있는 포트폴리오', '핵심 구현·설명 자료·웹 수동 테스트·단계 종료 검증 완료 · 2026-12-18 15단계 완료')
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
section('15단계 완료 근거', '2026-12-18 캐시 없는 전체 clean build에서 851개 테스트가 모두 통과했다(PostgreSQL·Kafka Testcontainers 포함). '
    '웹 수동 테스트 11개 항목과 함께 이 결과로 15단계를 완료로 판단했다. 데모 화면은 6쪽에 있다. '
    'AWS 계정 정지로 EC2 재배포는 하지 않는다.', 565, 105)
text('<link href="https://github.com/JunMass/realtime-transfer-fds" color="#087E83">'
     'GitHub  github.com/JunMass/realtime-transfer-fds</link>', 48, 684, 499, 10, TEAL, True)
text('세부 근거는 저장소 docs/ 문서. 날짜·코드 버전이 다른 결과는 각 문서의 기록을 따른다.', 48, 707, 499, 8.5, GRAY)
footer(7, 'docs/LOCAL_DEMO_TEST_GUIDE.md · docs/STAGE_15_MANUAL_TEST.md · docs/STAGE_15_REVIEW.md · docs/STAGE_14_OPERATIONS.md')
c.save()
reader = PdfReader(str(OUT))
assert len(reader.pages) == PAGES
for i, p in enumerate(reader.pages, 1):
    extracted = p.extract_text()
    assert len(extracted) > 400, (i, len(extracted))
    assert '\ufffd' not in extracted
print(f'PDF_OK pages={PAGES} bytes={OUT.stat().st_size} path={OUT}')
