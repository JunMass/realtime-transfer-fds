# 14단계 후보 이미지 유지보수와 전달 범위

기준일: 2026-10-21. **최종 후보의 격리 인수와 원본 EC2 교체·정상/중복 최소 인수를 완료했고, 개인 비공개 학습 범위의 유지보수 기준을 정리했다.** 법적 적합성·공개 이미지 재배포 승인은 아니다. 후보 식별은 [생성 당시 manifest](../deploy/candidate-images.json), 출처는 [별도 receipt](CANDIDATE_BUNDLE.md), 검사 증거는 [이미지 검사](STAGE_14_IMAGE_SCAN.md), 실제 배포 인수는 [교체 기록](DEPLOYMENT_REPLACEMENT.md)을 따른다. manifest·receipt·보고서는 당시 증거이므로 배포 완료에 맞춰 내용을 소급 변경하지 않는다. 기존 이미지/백업은 [수동 보관 기준](STAGE_14_OPERATIONS.md)에 따라 보존한다.

## 적용 범위와 관리 원칙

- 현재 범위는 개인 학습용 단일 EC2/SSM 데모다. 공개 DB·Kafka·Redis 서비스, 유료 서비스, Docker Hub 등으로 후보 이미지를 공개 재배포하는 작업은 포함하지 않는다. 이 범위 제한 자체가 라이선스 의무를 없애지는 않는다.
- 프로젝트 유지보수 담당자가 배포/재개 직전 공식 보안 공지·사용 버전·새 검사 DB를 확인한다. 데모를 장기 실행한다면 최소 주 1회 검토하는 기준을 제안한다. 자동 감시/스케줄러를 설정하거나 상시 대응 SLA를 약속한 것은 아니다.
- Critical/High 매칭은 배포 gate 실패로 유지한다. 수정 버전 부재나 자체 패키지 이름을 근거로 ignore/VEX를 자동 추가하지 않는다. Medium 이하도 항목·판단 근거를 남긴다. 새로운 scan을 실행하기 전 과거 보고서를 최신 판정으로 설명하지 않는다.
- 변경할 때는 새 고유 후보 태그 → 고정 기반/lock/patch checksum → 빌드/빠른 확인 → archive/config/report hash → 검사 판정 → source receipt 순으로 연결한다. 기존 manifest를 새 이미지에 맞춰 무작정 수정하거나 기존 증거를 덮어쓰지 않는다. 저장소/라이브러리 교체의 실제 서비스 회귀는 대단계 종료 인수에서 수행한다.

## 후보별로 추적할 것

| 대상 | 현재 보완과 확인 근거 | 갱신/공식 이미지 복귀 조건 |
| --- | --- | --- |
| Nginx 1.30.5 | `candidate-20261015-openssl`: pcre2 10.49-r0·자체 zlib·OpenSSL 3.5.9-r0 | Nginx·Alpine·pcre2/OpenSSL 공지를 확인하고 공식 이미지가 필요한 수정을 포함하면 새 digest로 재검사/인수 |
| PostgreSQL 16.15 | `candidate-20261015-openssl`: 자체 zlib·OpenSSL 3.5.9-r0 | PostgreSQL·Alpine 공지 확인; 공식 패키지 수정과 collation/volume 호환성을 확인한 뒤 자체 패키지 제거 검토 |
| Redis 7.4.11 | OpenSSL 3.3.7-r2 및 자체 zlib, 기존 archive/scan | Redis·Alpine·OpenSSL 공지 확인; 서버 버전과 OS 패치를 따로 추적. major/license 변경을 자동 적용하지 않음 |
| Kafka 4.2.2 | `candidate-20261019-lz4-a94221d0`: Temurin 21 Noble·Jetty/Jackson/SLF4J2·LZ4 1.11.4, strict lock·최종 resolved JAR 30개 | Kafka·Temurin/Ubuntu·Jetty·Jackson·Log4j/SLF4J/LZ4 공지와 실제 좌표 추적. 공식 배포본에 필요한 수정이 포함되고 동일 기능/기존 데이터 인수를 통과하면 override 제거 검토 |
| 앱 | clean 소스 `c382011`의 Boot 4.0.8·Tomcat 11.0.27·Jackson 3.1.8·LZ4 1.11.4, Java 21 이미지 | 앱/JRE 의존성 변경은 별도 커밋·새 이미지·판정으로 기록. Boot BOM이 수정판을 포함하면 임시 override 재검토 |

최종 이미지 5개는 2026-10-20 같은 검사 DB/정책에서 Critical/High 0/0이었다. 이후 EC2 native ID·linux/amd64·앱 revision을 대조하고 같은 후보의 격리 기능/재기동과 원본 최소 인수를 확인했다. 이는 새 시점의 scan이나 영구적인 무취약점 판정이 아니다. Desktop index·config digest·EC2 native ID는 서로 다른 식별 대상이며 [검사 기록](STAGE_14_IMAGE_SCAN.md)과 [진행 기록](PROGRESS.md)의 종류별 값을 따른다.

### 자체 zlib: scanner 외 수동 확인이 필요

`fds-zlib`는 Alpine 공식 보안 지원 패키지가 아니다. 패키지 이름으로 자동 advisory 매핑이 누락될 수 있으므로 upstream zlib 1.3.2와 패치 0001~0006 및 자체 0007을 별도로 추적한다. 현재 CVE-2026-85091 관련 수정 출처·원본 실패/수정본 통과는 [패치 기록](../deploy/images/zlib/README.md)에 있다. 신규 advisory의 해당 코드 포함 여부를 매번 확인하며 이전 회귀 성공을 새로운 CVE 수정의 증거로 쓰지 않는다. 공식 vendor backport가 나오면 단순 버전 문자열이 아니라 패치 내용과 최종 libz 소유권을 비교한다.

## 라이선스 확인과 미완료 경계

다음은 공식 문서 및 저장소 패키징의 확인 기록이다. 전체 OS/JRE/전이 JAR별 의무를 모두 검증한 법률 검토 결과는 아니며, **이미지 공개 재배포는 승인하지 않는다.**

| 구성 | 확인한 조건/현재 근거 | 실제 전달 전 남은 확인 |
| --- | --- | --- |
| zlib | 출처를 오인시키지 않고 수정 사실·원문 고지를 보존해야 한다. APKBUILD는 README와 BACKPORT 파일을 설치한다. [공식 조건](https://www.zlib.net/zlib_license.html) | 과거 선택 archive 확인과 현재 recipe 보존을 구분. 공개 전달 범위 확대 전 최종 archive·patch/source 확인 |
| Kafka/Apache 계열 | 배포 시 LICENSE·변경 표시·해당 NOTICE를 보존한다. recipe는 원본 고지와 JAR별 추출 텍스트/inventory를 유지한다. [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0) | 최종 30개 resolved JAR 각각의 실제 조건과 OS/JRE의 전체 법률 검토는 미수행. 모든 JAR가 Apache라고 단정하지 않음 |
| Redis 7.4.11 | RSALv2 또는 SSPLv1의 선택 조건이다. Redis 8의 AGPL 추가 선택을 7.4에 소급하지 않는다. [해당 태그 LICENSE](https://raw.githubusercontent.com/redis/redis/7.4.11/LICENSE.txt), [공식 버전별 안내](https://redis.io/legal/licenses/) | 실제 사용/수신자/재배포 방식에 맞는 조건 확인과 고지 보존; 라이선스 선택을 사용자 대신 확정하지 않음 |
| Nginx | 원문 저작권·조건·면책 고지 보존. [공식 LICENSE](https://nginx.org/LICENSE) | 서비스뿐 아니라 pcre2/OpenSSL/OS 등 구성별 고지 확인 |
| PostgreSQL | 원문 저작권 및 허가/면책 고지 보존. [공식 license](https://www.postgresql.org/about/licence/) | 최종 배포본과 OS/library 고지 확인 |

법적 적합성이나 상용 이용 판단이 필요한 범위로 확대할 때는 해당 원문 및 필요한 전문 검토를 먼저 진행한다. recipe/NOTICE 존재, checksum 일치, scanner 통과는 서로 다른 확인이며 서로를 대신하지 않는다.

### 현재 recipe의 고지·출처 보존

[Kafka resolver](../deploy/images/kafka4-dependencies.gradle)는 원본 배포본을 복사하고 최종 JAR를 그대로 보존하며, 사용 가능한 LICENSE/NOTICE/COPYING 텍스트를 `dependency-notices/`에 추출한다. `DEPENDENCY_OVERRIDES.json`과 `LICENSE-OVERRIDES.txt`도 생성한다. [Kafka Dockerfile](../deploy/images/kafka4.Dockerfile)은 이 전체 산출물과 공식 `/etc/kafka`를 복사한다. 최종 빌드 기록의 `RESOLVED_ARTIFACTS=30`은 아래 10월 5일 고지 파일 30개와 다른 수치다.

[zlib APKBUILD](../deploy/images/zlib/APKBUILD)는 `/usr/share/licenses/fds-zlib/README`·`BACKPORT`를 설치하고 [OpenSSL 후속 recipe](../deploy/images/openssl.Dockerfile)는 자체 zlib 보존을 검사한다. 최종 전달 source receipt에는 `deploy/images` 소스도 포함했다. 이는 코드의 보존 절차와 출처 연결 근거이지 독립 서명이나 최종 이미지 5개 전체 고지의 새 법률 감사가 아니다. 이번 문서 작업에서 archive 전체를 다시 검사하지 않았다.

### 후속 선택 고지 파일 확인 — 2026-10-05

EC2에 전달한 것과 같은 개발 PC archive를 오프라인으로 읽고 layer whiteout/상속을 반영했다. Nginx/PG/Redis 최종 파일의 `fds-zlib/README`·`BACKPORT`, Kafka LICENSE·NOTICE·LICENSE-OVERRIDES.txt·DEPENDENCY_OVERRIDES.json의 존재/크기를 확인했다. Kafka resolved JAR inventory는 29개, 별도 추출 고지 파일은 30개다. 실제 수치는 [진행 기록](PROGRESS.md)을 따른다. 이 과정에서 서비스나 컨테이너를 기동하지 않았다.

이는 선택한 고지 파일의 보존 확인이며 모든 OS/JRE/29 JAR 각각의 원문/수신자별 의무를 해석한 최종 법적 인수가 아니다. Redis 조건 선택·공개 이미지 재배포·상용 이용을 승인하지 않고 기존 관리 범위를 유지한다.

## 완료한 범위와 다음 갱신 조건

최종 후보의 native load·격리 서비스/선택 데이터 인수와 사용자 승인 뒤 원본 교체·최소 이체/멱등 인수는 완료했다. 교체 전에는 현재 원본 6개 volume·private 설정을 77M snapshot으로 보존했다. 기존 S3 데이터 백업과 별도 구버전 사본 복원 근거도 유지한다. 현재 원본 8거래와 백업 7거래를 구분하며 같은 서버 백업·과거 복원을 독립 재해 복구나 새 쓰기 보존 downgrade로 확대하지 않는다. Kafka metadata 승격/재format은 하지 않았다.

앞으로 후보가 바뀌면 새 출처/검사와 해당 변경의 호환성 인수를 먼저 확보하고, 원본 변경 전 실제 쓰기 중단·현재 volume/설정 연결·새 복구 경계를 확인한다. 원격 기동·교체·삭제·비밀 외부 보관은 문서 작성만으로 실행하지 않는다. [운영·보관 기준](STAGE_14_OPERATIONS.md)과 [면접 복습](STAGE_14_REVIEW.md)에 현재 보장과 미검증 범위를 연결했다. 개인 비공개 데모 종료를 전체 OS/JRE/JAR의 법적 적합성·공개 재배포 승인으로 해석하지 않는다.
