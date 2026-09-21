# SQS 분석 Worker

## 구조

`analysis-server/worker.py`가 SQS에서 한 건씩 수신하고, 백엔드에서 작업을 선점한 뒤 기존 `analyzer.py`의 `analyze_health_data()`를 실행한다. DB 접속 정보는 Worker에 제공하지 않는다.

1. `POST /internal/analysis/jobs/{jobId}/claim`
2. 백엔드에 저장된 Outbox 입력 스냅샷으로 분석
3. `POST /internal/analysis/jobs/{jobId}/complete`에 선점 토큰과 결과 전송
4. 백엔드 트랜잭션 커밋 후 `DONE` 응답을 받으면 SQS 메시지 삭제

SQS 본문의 jobId는 식별에 사용하며, 실제 분석 입력은 백엔드의 원본 스냅샷을 사용한다. 기존 HTTP 분석 API와 APK는 그대로 유지된다.

## 무결성과 재시도

- 사용자 행 잠금으로 접수·탈퇴·Worker 완료 및 기존 동기 분석의 일별 결과 쓰기를 직렬화한다.
- 선점은 120초, SQS 메시지 표시 제한 시간은 수신 시 300초로 지정한다. `PROCESSING` 작업의 선점이 만료되면 새 토큰으로 다시 선점할 수 있다.
- 완료 시 토큰과 만료 시간을 검증한다. 이전 Worker가 뒤늦게 보낸 결과는 `STALE`로 거부한다.
- 작업 결과 JSON, 일별 분석 결과, 코칭 메시지, `DONE` 상태는 같은 트랜잭션으로 저장한다.
- 완료 응답 손실이나 SQS 삭제 실패 후 재수신해도 `DONE` 작업은 분석·저장을 반복하지 않고 메시지만 삭제한다.
- 같은 날짜 요청이 역순으로 완료되면 오래된 결과는 작업별 JSON에 보관하고 최신 완료 요청의 일별 결과를 덮어쓰지 않는다. 요청 시간이 같으면 jobId 문자열 순서로 결정한다.
- 사용자/작업 삭제 후 도착한 메시지는 `GONE`으로 응답하여 분석 없이 삭제한다.
- 처리 오류, BUSY, STALE일 때 메시지를 삭제하지 않는다. SQS의 기존 redrive 정책(최대 수신 5회)이 DLQ 이동을 담당한다.
- 잘못된 Worker 인증(401/403)은 프로세스를 종료하여 설정 오류로 계속 메시지를 수신하지 않게 한다.
- 로그에는 작업 식별자·결과 상태·예외 클래스만 남기고 건강 입력·결과·비밀키를 기록하지 않는다.

## 현재 범위와 제한

- 현재 분석 함수는 짧은 로컬 계산이다. 외부 AI 호출 등으로 120초 이상 걸리는 분석을 도입하기 전에는 DB 선점 및 SQS visibility 연장(heartbeat)이 필요하다. 현재는 늦은 결과를 거부하고 재시도한다.
- DLQ 이동 자체가 DB의 `FAILED`를 갱신하지는 않는다. 작업이 PENDING/PROCESSING에 남을 수 있으므로 DLQ 알림·실패 상태 동기화·관리자 재처리 기능은 후속 작업이다.
- Worker 코칭 메시지는 DB에 저장하지만 FCM 푸시는 발송하지 않는다. DB 커밋 전에 외부 푸시가 발송되는 문제를 피하도록 별도 알림 Outbox로 연결할 예정이다. 기존 동기 API의 푸시는 유지된다.
- 같은 날짜의 기존 동기 API는 호출 시 일별 결과를 갱신한다. Worker 요청 간 완료 순서 보호와는 별개다.
- 작업별 결과 JSON은 내부 보관용이며 기존 앱에서는 일별 분석 이력 API로 결과를 조회한다.

## 설정

백엔드와 Worker에 동일한 **새 전용 비밀값** `ANALYSIS_WORKER_SECRET`을 설정한다(최소 32자). 기존 분석 HTTP API의 비밀값과 분리한다. 설정이 없거나 짧으면 내부 API는 401로 차단된다. 모바일 JWT로는 접근할 수 없다. 운영에서는 SSM/Secrets Manager에서 주입하고 저장소에 기록하지 않는다.

Worker 환경변수:

| 이름 | 값 |
|---|---|
| `ANALYSIS_WORKER_BACKEND_URL` | 백엔드 HTTPS 주소. 로컬 시험만 localhost/127.0.0.1 HTTP 허용 |
| `ANALYSIS_WORKER_SECRET` | 백엔드와 같은 전용 비밀값 |
| `ANALYSIS_OUTBOX_REGION` | `ap-northeast-2` |
| `ANALYSIS_OUTBOX_QUEUE_URL` | 분석 요청 큐 URL |

Worker ECS Task Role에는 해당 요청 큐의 `sqs:ReceiveMessage`, `sqs:DeleteMessage`만 필요하다. API 서버의 SendMessage 역할과 분리한다. 정적 AWS 키를 코드에 넣지 않는다.

## 로컬 검증 및 배포 순서

```powershell
python -m unittest discover -s analysis-server -p test_worker.py -v
.\gradlew.bat test --tests '*AnalysisWorkerIntegrationTest' --tests '*AnalysisWorkerSecurityTest'
```

`AnalysisWorkerPostgresTest`는 `OUTBOX_PG_TEST=true`, `OUTBOX_PG_PORT=<폐기 가능한 로컬 PostgreSQL 포트>`에서만 실행된다. DB 이름/사용자는 `outbox_test`, 암호는 테스트 전용 `outbox_local_test_only`다. create-drop 테스트이므로 운영 DB에 실행하지 않는다.

운영 적용은 다음 순서로 별도 진행한다.

1. `docs/sql/analysis-worker-upgrade.sql` 검토·적용 (새 DB도 기존 Outbox SQL 적용 후 추가 적용).
2. 백엔드 전용 비밀값 설정 및 새 이미지 배포.
3. Worker 전용 Task Role·네트워크·비밀값 설정.
4. `docker build -f analysis-server/Dockerfile.worker -t healthassistant-analysis-worker analysis-server`로 Worker 이미지 생성 후 ECS에 별도 서비스로 배포. HTTP 포트나 ALB는 필요하지 않다.
5. 테스트 계정의 새 분석 요청 한 건으로 `DONE`, 결과·코칭 1건, SQS 삭제 확인. 이후 중복 메시지를 이용해 저장 중복이 없는지 검증.

ECS에는 HTTPS 백엔드와 SQS로 나갈 수 있는 네트워크 경로가 필요하다. 실행 중 태스크 수만큼 비용이 발생하므로 운영 리소스 생성·실행은 로컬 검증과 분리한다.

참고: [SQS visibility timeout 및 중복 전달](https://docs.aws.amazon.com/AWSSimpleQueueService/latest/SQSDeveloperGuide/sqs-visibility-timeout.html)
