# 분석 작업과 Outbox 접수

후속 Worker 구현과 결과 저장·재시도 규칙은 [analysis-worker.md](analysis-worker.md)를 참고한다. 아래의 초기 구현 시점 제한 중 Worker 미구현 항목은 후속 문서로 대체한다.

별도 분석 요청 방식의 첫 단계다. 사용자 데이터 저장 API는 변경하지 않는다.
기존 `POST /api/analysis/request`와 일일 배치는 동기 방식으로 유지한다.
새 API로의 앱 전환은 팀원과 배포 시점을 합의한 뒤 진행한다.

## 추가 API

- `POST /api/analysis/jobs`: JWT 인증 필요. 본문의 사용자 ID를 받지 않고 인증된 이메일로 사용자를 조회한다. 오늘 웨어러블과 최신 인바디로 입력 스냅샷을 만들고 분석 작업과 Outbox를 하나의 트랜잭션에 저장한다. 인바디는 없어도 된다.
- 응답: HTTP 202, 본문 `status: 202`, `data: {jobId, status: "PENDING", targetDate, requestedAt}`. Location 헤더는 작업 조회 경로다.
- `GET /api/analysis/jobs/{jobId}`: 본인의 작업 상태만 조회할 수 있다. 존재하지 않거나 타인의 작업이면 접근을 거부한다.

## 데이터

`analysis_jobs`: UUID 작업 ID, UUID 사용자 ID, 분석 날짜, 상태, UTC 요청 시각.
`analysis_outbox`: UUID 이벤트 ID, 작업 참조, JSON 입력 스냅샷, 전송 상태, 생성 시각.

메시지 필드: `schemaVersion`, `jobId`, `trigger=MANUAL_REQUEST`, `userId`, `targetDate`,
`requestedAt`, `source {wearableRecordId, inbodyRecordId}`, `input {activeCalories,
sleepDurationMinutes, avgHeartRate, weight, bodyFatPercentage, skeletalMuscleMass}`.
웨어러블 ID는 UUID, 인바디 ID는 Long이다. 이메일과 토큰은 메시지에 넣지 않는다.
Worker는 향후 `input`을 기존 `analyze_health_data()`에 전달한다.

## DB 적용

`docs/sql/analysis-outbox.sql`은 검토용 PostgreSQL 생성 스크립트이며 자동 실행하지 않는다.
현재 저장소는 JPA 스키마 설정을 사용한다. 운영 배포 전 기존 테이블 유무와
`ddl-auto` 정책을 확인하고 수동 스크립트와 자동 생성을 중복 실행하지 않는다.
이 변경에서는 실제 AWS/RDS에 접속하거나 배포하지 않았다.

## 현재 제한과 다음 단계

- 접수·조회와 SQS 발행기를 구현했다. 발행기는 기본 비활성화이며 Worker가 없으므로 분석 작업은 PENDING에 남는다. Outbox의 SENT는 SQS 접수 성공을 뜻하며 분석 완료가 아니다.
- 기존 앱의 분석 API는 그대로다. 새 API 전환 시 접수 후 상태 조회 UI가 필요하다.
- POST에는 `Idempotency-Key` 헤더가 필수다 (영문·숫자·._:-, 1~128자). 같은 사용자의 같은 키는 날짜나 입력이 바뀌어도 원래 작업을 반환한다. 재시도에는 같은 키, 새 분석에는 새 키를 사용한다. 사용자별 DB 잠금과 사용자·키 고유 제약으로 동시 중복을 방지한다. 동일 날짜 결과 순서와 코칭 중복 방지는 Worker 연결 시 구현한다.
- Outbox 발행기의 동시 실행 제어·재시도·SENT 갱신을 구현했다. 실제 AWS SQS/DLQ 구성과 Worker 결과 수신 API는 아직 구현하지 않았다.
- 결과 저장과 코칭 생성은 백엔드에서 처리하는 방향이다. 결과 저장 성공 후에만 Worker가 메시지를 삭제하도록 연결한다.
- 새 접수 API의 분석 날짜는 Asia/Seoul Clock을 따른다. 저장 시각은 UTC Instant다. 기존 동기 API와 배치는 이번 수정 대상이 아니므로 전환 전 날짜 기준을 별도로 통일해야 한다.
- UserService.deleteUser는 사용자 잠금 후 Outbox → 작업 → 사용자 순서로 같은 트랜잭션에서 삭제한다. 기존 건강 기록 등의 외래키로 사용자 삭제가 실패하면 전체가 롤백된다. 모든 도메인의 탈퇴 정리·정기 보존 정책이나 향후 SQS로 이미 전달된 메시지 삭제까지 구현한 것은 아니다.

## 검증

`./gradlew test --tests '*AnalysisJobIntegrationTest' --tests '*AnalysisJobApiTest'`

격리된 H2와 JPA 컨텍스트로 동시 저장, 직렬화 실패 시 실제 롤백,
웨어러블 부재 시 미생성, 최신 인바디 스냅샷 유지, 타인 조회 거부를 검증한다.
MVC 테스트는 무인증 차단과 HTTP 202 접수 응답을 확인한다. 운영 데이터와 외부 서비스는 사용하지 않는다.

새 스키마를 아직 적용하지 않은 경우 생성 SQL을 사용한다. 이전 버전의 analysis_jobs가 이미 존재한다면 request_key의 기존 데이터 채움과 NOT NULL·고유 제약 추가를 별도 마이그레이션으로 검토해야 한다. 운영 DB 적용은 아직 수행하지 않았다.

## PostgreSQL 검증 결과와 재실행

2026-09-16: 별도 PostgreSQL 16 컨테이너에서 통합 테스트 11개와 API 테스트 3개가 통과했다.
생성 SQL도 빈 테스트 DB에 직접 적용해 테이블·고유 제약·외래키 생성을 확인했다.
이는 로컬 PostgreSQL 검증이며 운영 RDS·ECS 환경 검증은 아니다.

`AnalysisJobPostgresTest`는 `OUTBOX_PG_TEST=true`일 때만 실행한다.
`OUTBOX_PG_PORT`에는 별도 임시 컨테이너의 로컬 포트를 지정한다.
DB 이름과 사용자 이름은 `outbox_test`, 비밀번호는 로컬 시험 전용 `outbox_local_test_only`다.
이 테스트는 테이블을 생성·삭제하므로 같은 자격증명을 사용하는 임시 DB만 연결한다.

PowerShell 실행 예시:
```powershell
$env:OUTBOX_PG_TEST = 'true'
$env:OUTBOX_PG_PORT = '<임시 컨테이너의 로컬 포트>'
.\gradlew.bat test --tests '*AnalysisJobPostgresTest' --tests '*AnalysisJobApiTest' --no-daemon
Remove-Item Env:OUTBOX_PG_TEST, Env:OUTBOX_PG_PORT
```

## Outbox → SQS 발행기

발행기는 백엔드의 스케줄러로 동작한다. 기본적으로 꺼져 있으며 활성화할 때 다음 환경변수를 설정한다.
Outbox는 전용 단일 스레드 스케줄러를 사용한다. 기존 분석 배치와 실행 스레드를 분리해 긴 배치나 SQS 대기로 서로 실행이 지연되는 것을 방지한다.

```text
ANALYSIS_OUTBOX_ENABLED=true
ANALYSIS_OUTBOX_REGION=ap-northeast-2
ANALYSIS_OUTBOX_QUEUE_URL=https://sqs.ap-northeast-2.amazonaws.com/<account-id>/<queue-name>
```

Standard 큐를 사용한다. 폴링 간격은 기본 5초이며 `analysis.outbox.poll-delay-ms` 속성으로 조정한다.
AWS SDK의 기본 자격증명 체인을 사용하고 키를 코드에 넣지 않는다. ECS에서는 Task Role에 대상 큐의 `sqs:SendMessage` 권한을 부여한다. 별도 KMS 키로 암호화한 큐는 해당 키 권한도 검토한다.

새 테이블에는 `docs/sql/analysis-outbox.sql`을 사용한다. 기존 Outbox 테이블이 있다면 발행기를 끈 상태에서 `docs/sql/analysis-outbox-publisher-upgrade.sql`로 재시도 열을 추가하고 기존 행의 다음 시도 시각을 채운다. 생성 스크립트는 기존 테이블 업그레이드용이 아니다.

한 번에 최대 10개를 순차 처리하며, 각 기록은 별도 트랜잭션에서 `FOR UPDATE SKIP LOCKED`로 잠근다. 다른 발행기가 처리 중인 기록은 건너뛴다. SQS 호출은 시도당 3초, 전체 8초 제한이다.
성공하면 SENT와 전송 시각을 기록한다. SDK 오류는 PENDING으로 유지하고 5초, 10초, 20초, 40초, 80초, 160초, 이후 최대 300초 간격으로 재시도한다. 시도 횟수는 발행기 호출 기준이며 SDK 내부 재시도 횟수는 포함하지 않는다.
오류 저장·로그에는 예외 종류와 이벤트 식별자만 사용하고 메시지 본문이나 자격증명을 기록하지 않는다. 실패 기록은 자동 폐기하지 않으며 장기 실패 알림과 운영 대응은 후속 작업이다. 이 전송 실패는 소비자용 SQS DLQ로 자동 이동하지 않는다.

SQS가 수신한 직후 DB 커밋이 실패하면 같은 메시지가 재전송될 수 있다. Standard SQS 자체도 중복 전달할 수 있으므로 Worker와 결과 저장 단계에서 `jobId` 기준 중복 처리를 구현해야 한다. 사용자 탈퇴 후 이미 큐에 들어간 메시지의 처리 여부도 Worker 연결 시 확인해야 한다.

2026-09-16 발행기 검증: PostgreSQL 16 통합 테스트 15개(기존 접수 테스트 11개 포함), 기본 비활성화 설정 테스트 1개, API 테스트 3개가 통과했다. 정확한 본문 전송, 성공 후 재전송 방지, 실패 후 대기·재시도, SQS 성공 후 DB 실패 시 롤백·재전송, 다른 트랜잭션이 잠근 기록 건너뛰기를 확인했다. SQS 클라이언트는 모의 객체이며 실제 AWS 연결 검증은 별도로 필요하다.

위 임시 DB 환경변수를 설정한 후 발행기 포함 검증 명령:
```powershell
.\gradlew.bat test --tests '*OutboxPublisherPostgresTest' --tests '*OutboxPublisherConfigTest' --tests '*AnalysisJobApiTest' --no-daemon
```

2026-09-16 추가 점검: 기존 배치와 Outbox의 스케줄러 공유 문제를 수정했다. 배치 실행 스레드를 막아도 Outbox 실행 스레드가 작업을 수행하는 회귀 검증을 추가해 총 20개 테스트가 통과했다(통합 15, 설정·스케줄러 2, API 3). 별도 임시 DB에서 기존 행에 업그레이드 SQL을 적용하고 `next_attempt_at=created_at`, `attempt_count=0`으로 채워지는 것도 확인했다. 실제 AWS 전송과 Worker 중복 처리 검증은 여전히 후속 작업이다.

2026-09-16 더블체크: 활성화한 실제 Spring 설정과 스케줄링 후처리기를 사용해 Outbox가 전용 스레드에서 폴링하는지 검증했다(빈 저장소 모의 객체로 AWS 호출 없음). PostgreSQL에서는 한 메시지가 SDK 클라이언트 오류로 실패해도 다른 준비된 메시지를 전송하고 실패 기록은 재시도 대기 상태로 유지하는지 확인했다. 총 22개 테스트가 통과했다(통합 16, 설정·스케줄러 3, API 3). 이번 점검에서는 제품 코드 변경 없이 테스트를 보강했다.
