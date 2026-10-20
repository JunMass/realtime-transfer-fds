# 14단계 인프라 보안 후보 이미지

## 최신 빌드·검사 결과 — 2026-10-19

LZ4 1.11.4를 포함한 새 [Kafka 후보](kafka4.README.md) `realtime-transfer-fds/kafka:candidate-20261019-lz4-a94221d0`의 strict build와 오프라인 smoke를 통과했다(`RESOLVED_ARTIFACTS=30`, `KAFKA4_DEPENDENCY_SMOKE_OK`). 기존 10월 5일 이미지/증거를 덮어쓰지 않았으며, 아래 10월 15일의 Nginx·PostgreSQL OpenSSL 후보와 10월 5일 Redis zlib 후보도 새 DB로 다시 검사했다.

Grype 0.118.0의 고정 scanner 이미지와 기존 high gate를 유지했다. 정책 파일 SHA-256은 `fd2e9297a34e94a3778b466ef16a098a6ef9d887d9c7828281bf2f7c0693569d`이며 ignore는 비어 있고 VEX·정책 예외를 추가하지 않았다. 다섯 이미지의 첫 검사에 동일한 DB(`2026-10-18T06:27:17Z`)를 사용했고 각 보고서의 ignored match는 0이다.

| 인프라 후보 태그 (`realtime-transfer-fds/` 아래) | gate exit | Critical | High | Medium | Low | Negligible |
| --- | --- | --- | --- | --- | --- | --- |
| nginx:candidate-20261015-openssl | 0 | 0 | 0 | 3 | 0 | 0 |
| postgres:candidate-20261015-openssl | 0 | 0 | 0 | 4 | 0 | 0 |
| redis:candidate-20261005-zlib | 0 | 0 | 0 | 3 | 2 | 0 |
| kafka:candidate-20261019-lz4-a94221d0 | 0 | 0 | 0 | 79 | 25 | 3 |

원본 archive/JSON·식별값·체크섬은 Git 밖 `D:\Project\realtime-transfer-fds-evidence\boot4-validation-20261019-a94221d0`의 `images/`, `reports/`, `scan-summary.json`, `SHA256SUMS`에 보존했다. **인프라 4개는 통과했지만 첫 Boot 4 앱 검사는 Tomcat/Jackson 매칭 Critical 3·High 5로 차단됐다(exit 2).** 이 절은 최초 다섯 이미지 검사 기록이며 앱 보완 뒤의 최종 회귀·재검사 결과를 대신하지 않는다. 최신 앱 판정은 [검사 기록](../../docs/STAGE_14_IMAGE_SCAN.md)을 따른다.

검사 통과는 자체 `fds-zlib` 패키지의 advisory 식별 사각지대를 해소하거나 취약점 부재를 보장하지 않는다. 이번 새 이미지의 broker/DB/서비스 기동·기존 데이터·offset·재기동/복원·EC2 원격 인수는 실행하지 않았다. 과거 사본 인수 결과를 이번 새 이미지에 적용하지 않으며 Compose/배포 manifest/승인 묶음을 자동 교체하거나 14단계를 완료로 표시하지 않는다.

## 이전 보완 — OpenSSL 3.5.9-r0, 2026-10-15

[openssl.Dockerfile](openssl.Dockerfile)은 이전 Nginx/PostgreSQL zlib 후보를 그대로 기반으로 `libcrypto3=3.5.9-r0`·`libssl3=3.5.9-r0`만 설치한다. Alpine 3.24 stable 서명 저장소를 유지하고 fds-zlib/pcre2·서비스 entrypoint/명령을 보존한다. broad upgrade·edge 저장소·예외는 사용하지 않는다. [공식 수정 공지](https://openssl-library.org/news/secadv/20260929.txt), [APK 배포](https://dl-cdn.alpinelinux.org/alpine/v3.24/main/x86_64/), [패키지 정의](https://raw.githubusercontent.com/alpinelinux/aports/3.24-stable/main/openssl/APKBUILD)를 확인했다.

개발 PC의 **기존 후보 Docker Desktop index ID**를 대조한 뒤 실행한 최종 명령이다. 이 ID를 EC2의 native manifest/config ID와 혼동하지 않는다. 다른 PC에는 기반 이미지도 별도로 전달해야 하며 Git만으로 이미지가 생기지 않는다.

```powershell
docker build --platform linux/amd64 --pull=false --build-arg SERVICE_BASE=realtime-transfer-fds/nginx:candidate-20261005-zlib@sha256:b05d1c65b730054edb8e4e5630d33ea14b99c32914338489484ad2e0d15fb669 --file deploy/images/openssl.Dockerfile --tag realtime-transfer-fds/nginx:candidate-20261015-openssl deploy/images

docker build --platform linux/amd64 --pull=false --build-arg SERVICE_BASE=realtime-transfer-fds/postgres:candidate-20261005-zlib@sha256:82d5fd61eff0ac13b0bd16febb3ce2cdb9b87fad496c6337fdc8a4a77458d58d --file deploy/images/openssl.Dockerfile --tag realtime-transfer-fds/postgres:candidate-20261015-openssl deploy/images
```

최종 build exit 0(두 패키지 최초 설치 뒤 최종 recipe는 cache 재사용), Dockerfile `--check` 경고 0이다. 읽기 전용·네트워크 없는 일회성 컨테이너에서 정확한 APK revision·fds-zlib 소유권을 확인했고 Nginx 1.30.5는 OpenSSL 3.5.9 로딩, PostgreSQL은 16.15 버전을 출력했다. listener/DB start·기존 데이터/비밀 연결은 하지 않았다.

| 새 후보 | Docker Desktop index | Linux amd64 manifest | image config |
| --- | --- | --- | --- |
| nginx:candidate-20261015-openssl | `332d8129fea8448f45b2c0cc237cbde97cdd6e5360bc0dbad5839b34acbda755` | `60f11589f1dc6237d74dcb46b808ca7ae705117216c511ed74deafd9dd3d1f24` | `0e6e851072494184bf8b1a3f54e5c8c24116b35134fd9e88603889243096483d` |
| postgres:candidate-20261015-openssl | `e066f381019633cc37d63c20bb95ef2628df9c4f6863064c094f181627c3d1b1` | `7414957a4b2a953fb18a050d12a412da809609af26cf15dcc3e3108371d7f6d9` | `fa4953dbe2ef24ccf8bdb3643ca61713cd07fb71cd4ac908f4700c95def9a7fb` |

표의 모든 식별값은 SHA-256이며 repository prefix는 `realtime-transfer-fds/`다. 10월 15일 작성 당시에는 새 archive/scan·서비스/데이터 호환성이 미확인이었고 배포 manifest/Compose/전달 묶음에 연결하지 않았다. **설치/버전 확인 자체는 high gate 통과가 아니다.** 이후 archive 검사 결과는 위 10월 19일 절을 따르며 서비스/데이터 인수는 여전히 별도다. 이전 후보·보고서를 보존한다.

## 이전 Kafka 4.2.2 보완 후보 — 2026-10-05

[별도 Dockerfile](kafka4.Dockerfile), [정렬된 의존성/lock/checksum·명령·한계](kafka4.README.md)를 추가했다. strict 후보 build·짧은 오프라인 확인과 Grype high gate exit 0/Critical 0·High 0을 확인했다. Medium 이하 경고는 남고 실제 EC2는 변경하지 않았다. 기존 3.9.2 후보/증거는 보존한다. 후보 유지보수/라이선스 인수·서비스/데이터 호환성·최종 이미지/커밋 연결·교체/rollback은 후속이다. [최신 검사 기록](../../docs/STAGE_14_IMAGE_SCAN.md)을 따른다.

## 이전 Kafka Java 부분 보완 — 2026-10-05

[Kafka 후보](kafka.Dockerfile), [resolver/lock/checksum과 빌드·한계](kafka.README.md)를 보완했다. strict 후보 build와 짧은 오프라인 라이브러리/CLI 확인은 통과했다. Critical/High 1/20 → 0/2이며 Jetty 때문에 gate 실패다. 다음은 지원 계열 전환/backport 방식 결정이며 EC2 적용·서비스 호환성 인수는 아직 하지 않았다. [최신 검사 기록](../../docs/STAGE_14_IMAGE_SCAN.md)을 따른다.

## 이전 Kafka OS·JRE 부분 보완 — 2026-10-05

[kafka.Dockerfile](kafka.Dockerfile), [범위·빌드·남은 작업](kafka.README.md)을 추가했다. 공식 Kafka 3.9.2 배포본을 유지하고 runtime을 Temurin 21 Noble로 바꿨다. 기존 JRE에 묶인 CDS archive/옵션만 제거했다. 후보 build와 오프라인 JRE/Kafka 버전·스크립트 구문 확인을 통과했다. Java JAR와 EC2는 변경하지 않았으며 최신 취약점 결과는 [검사 기록](../../docs/STAGE_14_IMAGE_SCAN.md)을 따른다.

## 최신 추가 결과 — zlib backport, 2026-10-05

[zlib.Dockerfile](zlib.Dockerfile)과 [출처·패키징·검증 설명](zlib/README.md)을 추가했다. Nginx·Redis·PostgreSQL 후보 3개 build/짧은 라이브러리 검증이 통과했으며 Grype exit 0/Critical 0·High 0이었다. 자체 패키지 식별의 사각지대가 있으므로 scanner 통과만으로 보안 인수를 완료하지 않는다. Kafka와 서비스 호환성·원격 적용은 남아 있다. 아래는 이전 pcre2/OpenSSL 후보의 당시 결과다.

```powershell
docker build --platform linux/amd64 --pull=false --file deploy/images/zlib.Dockerfile --build-arg SERVICE_BASE=nginx@sha256:1dcab0ce2a09f2f162804e5d06198736fd064d757e024d64f11d6bd57ee753f0 --build-arg EXTRA_PACKAGES=pcre2=10.49-r0 --tag realtime-transfer-fds/nginx:candidate-20261005-zlib deploy/images
docker build --platform linux/amd64 --pull=false --file deploy/images/zlib.Dockerfile --build-arg SERVICE_BASE=redis@sha256:ca0acbb137c1dc3339c8b147a58fd6f42775d4599327b50e7b116c23de501af2 --build-arg "EXTRA_PACKAGES=libcrypto3=3.3.7-r2 libssl3=3.3.7-r2" --tag realtime-transfer-fds/redis:candidate-20261005-zlib deploy/images
docker build --platform linux/amd64 --pull=false --file deploy/images/zlib.Dockerfile --build-arg SERVICE_BASE=postgres@sha256:1a66d744c1b459e13b05a8fca341da84cb63383e99ce262210efee5a319d4551 --tag realtime-transfer-fds/postgres:candidate-20261005-zlib deploy/images
```

context는 `deploy/images`만 사용하고 COPY 대상도 `zlib/`만이다. 실제 비밀값이 있는 상위 deploy 전체를 build context로 넘기지 않는다.

2026-10-05: 기존 서비스 계열의 공식 이미지를 기반으로 **수정 패키지만 버전 고정 설치**하는 후보다. 실제 EC2의 `compose.deploy.yml`에는 아직 연결하지 않았다. 현재 두 후보 모두 zlib High 1건이 남아 high gate 실패이며 서비스 기동/데이터 호환성 인수는 미실행이다.

| 파일 | 공식 기반 / 보완 | 이번 결과 |
| --- | --- | --- |
| [nginx.Dockerfile](nginx.Dockerfile) | Nginx 1.30.5 Alpine slim amd64 digest / pcre2 10.49-r0 | pcre2 High 제거, Critical 0 / High 1 |
| [redis.Dockerfile](redis.Dockerfile) | Redis 7.4.11 Alpine amd64 digest / libcrypto3·libssl3 3.3.7-r2 | OpenSSL High 6매칭 제거, Critical 0 / High 1 |

기반은 Linux amd64 manifest digest를 고정하고 `apk`의 공식 저장소 서명 검증을 유지한다. 패키지 revision이 없으면 빌드를 실패시킨다. edge 저장소·서명 우회·scanner ignore를 사용하지 않는다. 정확한 패키지 버전 지정은 재현에 도움이 되지만 의존 패키지·빌드 도구까지 byte-for-byte 동일한 이미지를 보장하지 않으므로 최종 이미지 config/digest와 archive checksum을 별도로 기록한다.

프로젝트 루트에서 빌드한 명령은 다음과 같다. `deploy/images`만 build context로 사용하므로 실제 env/secrets/credentials가 있는 상위 `deploy` 디렉터리를 context로 넘기지 않는다. Dockerfile에는 COPY/ADD가 없다.

```powershell
docker build --platform linux/amd64 --pull=false --file deploy/images/nginx.Dockerfile --tag realtime-transfer-fds/nginx:candidate-20261005-pcre2 deploy/images
docker build --platform linux/amd64 --pull=false --file deploy/images/redis.Dockerfile --tag realtime-transfer-fds/redis:candidate-20261005-openssl deploy/images
```

태그는 후보 확인용이며 EC2 배포용 최종 승인 참조가 아니다. 새 빌드의 출력은 새 검사 증거로 남긴다. 이번 검사 archive·원본 JSON은 Git 제외 `build/stage14-evidence/20261005-os-patches/`에 있다. [검사 결과·식별값](../../docs/STAGE_14_IMAGE_SCAN.md), [현재 진행과 남은 작업](../../docs/STAGE_14_STATUS.md)을 따른다.

빌드 중 첫 Nginx 시도에서는 패키지 설치가 성공한 뒤 `apk info -v` 출력 문자열 비교가 실패했다. 해당 출력 형식 의존 비교를 제거하고 정확한 `apk add package=revision` 제약으로 설치한 뒤, 최종 archive의 Grype 매칭으로 보완 효과를 확인했다. 이후 두 Docker build는 exit 0이었다.

남은 zlib에는 [공식 CVE 수정 커밋](https://github.com/madler/zlib/commit/df84af25dc1942490e1d1c899a07619152a46148)이 존재한다. 검사 당시 Alpine 3.21/3.23/3.24의 공식 패키지 정의는 여전히 1.3.2-r0이며 해당 backport를 제공한다고 확인하지 못했다. 따라서 “업스트림 수정 없음”과 “배포판/스캐너 수정 버전 없음”을 구분한다. 임의 파일 교체·버전 이름 변경으로 스캔을 통과시키지 않고 패치 출처·패키징·검증 근거를 갖춰 후속 보완한다.

Kafka는 공식 3.9.2 source에도 구버전 Netty/Jackson/Jetty 등이 남아 있어 앱의 dependency override가 broker JAR까지 바꾸지 않는다. Kafka의 정렬된 의존성·지원 JRE/OS와 배포본 구성은 다음 보완 범위다. 이번에 Kafka JAR나 KRaft metadata를 변경하지 않았다. 서비스 통합·전체 회귀 검증은 14단계 마무리에 모아서 수행한다.
